package com.a10miaomiao.bilimiao.music

import java.io.File
import java.io.IOException
import java.io.InputStream
import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.os.SystemClock
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.text.format.Formatter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import cn.a10miaomiao.bilimiao.compose.pages.music.ImportStatus
import cn.a10miaomiao.bilimiao.compose.pages.music.OriginalApp
import cn.a10miaomiao.bilimiao.download.DownloadService

/** 一次查询获取同一目录下的文件信息，不持久化系统选择器授予的 URI 权限。 */
private class DocumentTree(
    private val resolver: ContentResolver,
    private val tree: Uri,
    private val id: String = DocumentsContract.getTreeDocumentId(tree),
    override val name: String = "",
    override val directory: Boolean = true,
    override val size: Long? = null,
) : DownloadDocument {
    override fun children(): List<DownloadDocument> {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, id)
        val columns = arrayOf(
            Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE, Document.COLUMN_SIZE,
        )
        val cursor = resolver.query(children, columns, null, null, null) ?: throw IOException("无法读取目录")
        return cursor.use {
            buildList {
                while (it.moveToNext()) {
                    val childId = it.getString(0) ?: continue
                    val label = it.getString(1) ?: continue
                    val bytes = if (it.isNull(3)) null else it.getLong(3).takeIf { value -> value >= 0 }
                    add(
                        DocumentTree(
                            resolver, tree, childId, label, it.getString(2) == Document.MIME_TYPE_DIR, bytes,
                        )
                    )
                }
            }
        }
    }

    override fun open(): InputStream {
        val uri = DocumentsContract.buildDocumentUriUsingTree(tree, id)
        return resolver.openInputStream(uri) ?: throw IOException("无法读取文件")
    }
}

/** 迁移与音乐库同寿命，离开页面或切换横竖屏不会重复提交任务。 */
internal class AndroidMigration(
    private val context: Context,
    private val scope: CoroutineScope,
) {
    private val state = MutableStateFlow(ImportStatus())
    val status = state.asStateFlow()
    private val app = MutableStateFlow(OriginalApp.NotFound)
    val original = app.asStateFlow()
    private var task: Job? = null
    private var pending: ImportPlan? = null

    fun refreshOriginal() {
        scope.launch(Dispatchers.IO) { app.value = context.originalApp() }
    }

    fun inspect(uri: Uri) = runTask("正在检查下载文件…") { service ->
        pending = null
        val root = File(service.getDownloadPath())
        val plan = DownloadImport(root).inspect(DocumentTree(context.contentResolver, uri))
        val count = plan.entries.size
        val size = Formatter.formatFileSize(context, plan.bytes)
        val skipped = "已有 " + plan.existing + " 条，不完整或无法识别 " + plan.invalid + " 条。"
        when {
            count == 0 && plan.existing + plan.invalid == 0 ->
                ImportStatus("未找到原版下载，请选含视频编号子目录的 download 文件夹。")
            count == 0 -> ImportStatus("没有可新增的下载。$skipped")
            root.usableSpace < plan.bytes -> ImportStatus("需要约 $size 空间，请释放空间后再试。")
            else -> {
                pending = plan
                ImportStatus("可导入 $count 条，约 $size。$skipped", readyToCopy = true)
            }
        }
    }

    fun start() {
        val plan = pending ?: return
        val count = plan.entries.size
        runTask("开始导入…", refreshAfter = true) { service ->
            pending = null
            var last = 0L
            val result = DownloadImport(File(service.getDownloadPath())).copy(plan) { n, bytes ->
                val now = SystemClock.elapsedRealtime()
                if (now - last >= 150) {
                    last = now
                    val progress = if (plan.bytes > 0) (bytes.toFloat() / plan.bytes).coerceIn(0f, 1f) else null
                    state.value = ImportStatus("正在复制 $n / $count", busy = true, progress = progress)
                }
            }
            val message = "新增 " + result.added + " 条，跳过已有 " + result.existing + " 条。"
            val failed = if (result.failed == 0) "" else "另有 " + result.failed + " 条不完整或复制失败。"
            ImportStatus(message + failed)
        }
    }

    fun cancel() {
        if (task?.isActive == true) {
            task?.cancel()
        } else {
            pending = null
            state.value = ImportStatus()
        }
    }

    fun rescan() = runTask("正在重新扫描…") { service ->
        service.readDownloadList()
        val count = service.downloadList.count { it.entry.is_completed }
        ImportStatus(if (count == 0) "没有找到已完成的下载，请先导入原版文件。" else "已找到 $count 条完整下载。")
    }

    private fun runTask(
        text: String,
        refreshAfter: Boolean = false,
        action: suspend (DownloadService) -> ImportStatus,
    ) {
        if (task?.isCompleted == false) return
        task = scope.launch {
            state.value = ImportStatus(text, busy = true)
            try {
                val service = withTimeoutOrNull(15_000) {
                    DownloadService.getService(context).also { it.downloadListVersion.first { version -> version > 0 } }
                }
                state.value = when {
                    service == null -> ImportStatus("下载服务尚未就绪，请稍后再试。")
                    service.curDownload.value != null -> ImportStatus("请等当前下载结束后再导入。")
                    else -> withContext(Dispatchers.IO) {
                        try {
                            action(service)
                        } finally {
                            if (refreshAfter) withContext(NonCancellable) { service.readDownloadList() }
                        }
                    }
                }
            } catch (e: CancellationException) {
                pending = null
                state.value = ImportStatus("已停止，已完成的下载已保留。")
                throw e
            } catch (_: SecurityException) {
                state.value = ImportStatus("文件夹读取权限已失效，请重新选择。")
            } catch (_: Exception) {
                state.value = ImportStatus("操作未完成，请检查文件夹和剩余空间后重试。")
            }
        }
    }
}
