package com.a10miaomiao.bilimiao.music

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import cn.a10miaomiao.bilimiao.compose.common.download.entry.BiliDownloadEntryInfo
import com.a10miaomiao.bilimiao.comm.miao.MiaoJson

/** 文件选择器只需授予读取权限。目标目录由条目的数字编号生成，不使用文档提供方返回的路径。 */
internal interface DownloadDocument {
    val name: String
    val directory: Boolean
    val size: Long?
    fun children(): List<DownloadDocument>
    fun open(): InputStream
}

internal data class ImportEntry(
    val destination: File,
    val metadata: ByteArray,
    val files: Map<String, DownloadDocument>,
) {
    val bytes: Long get() = metadata.size + files.values.sumOf { it.size ?: 0L }
}

internal data class ImportPlan(
    val entries: List<ImportEntry>,
    val existing: Int,
    val invalid: Int,
) {
    val bytes = entries.sumOf { it.bytes }
}

internal data class CopyResult(val added: Int, val existing: Int, val failed: Int)

private const val MAX_METADATA_BYTES = 1024 * 1024
private val groupName = Regex("(s_|c_)?[0-9]{1,20}")
private val partName = Regex("(c_)?[0-9]{1,20}")
private val qualityName = Regex("[a-zA-Z0-9_-]{1,64}")
private val mergedFileName = Regex("0[.](mp4|hdmp4|m4v|m4a|flv|flv720|webm|mkv|m4s|ts)")

internal class DownloadImport(private val root: File) {
    /** 可选整个 download、单个合集或分 P。只按原版目录结构查找，避免遍历无关文件。 */
    suspend fun inspect(folder: DownloadDocument): ImportPlan {
        val entries = mutableListOf<ImportEntry>()
        val seen = mutableSetOf<File>()
        val buffer = ByteArray(MAX_METADATA_BYTES + 1)
        var existing = 0
        var invalid = 0
        suspend fun inspectPart(part: List<DownloadDocument>) {
            currentCoroutineContext().ensureActive()
            val item = try {
                inspectEntry(part, buffer)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            when {
                item == null -> invalid++
                item.destination.exists() || !seen.add(item.destination) -> existing++
                else -> entries.add(item)
            }
        }
        val top = folder.children()
        if (top.any { it.name == "entry.json" }) {
            inspectPart(top)
        } else {
            for (group in top.filter { it.directory && groupName.matches(it.name) }) {
                currentCoroutineContext().ensureActive()
                val parts = group.children()
                if (parts.any { it.name == "entry.json" }) {
                    inspectPart(parts)
                } else {
                    for (part in parts.filter { it.directory && partName.matches(it.name) }) {
                        inspectPart(part.children())
                    }
                }
            }
        }
        return ImportPlan(entries, existing, invalid)
    }

    private fun inspectEntry(part: List<DownloadDocument>, buffer: ByteArray): ImportEntry? {
        val metadata = part.singleOrNull { !it.directory && it.name == "entry.json" } ?: return null
        if ((metadata.size ?: 0L) > MAX_METADATA_BYTES) return null
        val bytes = metadata.open().use { stream ->
            var count = 0
            while (count < buffer.size) {
                val n = stream.read(buffer, count, buffer.size - count)
                if (n < 0) break
                if (n == 0) return null
                count += n
            }
            if (count > MAX_METADATA_BYTES || metadata.size?.let { it != count.toLong() } == true) return null
            buffer.copyOf(count)
        }
        val entry = MiaoJson.kotlinJson.decodeFromString<BiliDownloadEntryInfo>(bytes.decodeToString())
        val tag = entry.videoDirName
        if (!entry.is_completed || !qualityName.matches(tag) || tag == "null") return null
        if (entry.page_data == null && entry.source == null && entry.avid == null) return null
        val destination = destination(entry) ?: return null
        val media = part.singleOrNull { it.directory && it.name == tag }?.children()
            ?.filter { !it.directory && it.size != 0L } ?: return null
        val files = mutableMapOf<String, DownloadDocument>()
        files["$tag/index.json"] = media.singleOrNull { it.name == "index.json" } ?: return null
        val merged = media.singleOrNull { mergedFileName.matches(it.name) }
        if (merged != null) {
            files["$tag/" + merged.name] = merged
        } else {
            files["$tag/video.m4s"] = media.singleOrNull { it.name == "video.m4s" } ?: return null
            val audio = media.singleOrNull { it.name == "audio.m4s" }
            if (audio == null && entry.has_dash_audio) return null
            if (audio != null) files["$tag/audio.m4s"] = audio
        }
        part.singleOrNull { !it.directory && it.name == "danmaku.xml" }?.let { files[it.name] = it }
        return ImportEntry(destination, bytes, files)
    }

    private fun destination(entry: BiliDownloadEntryInfo): File? {
        val episode = entry.ep
        return if (episode != null) {
            val season = entry.season_id?.toLongOrNull() ?: return null
            val id = episode.episode_id
            if (season <= 0 || id <= 0) return null
            File(root, "s_$season/$id")
        } else {
            val aid = entry.avid ?: return null
            val cid = entry.page_data?.cid ?: entry.source?.cid ?: return null
            if (aid <= 0 || cid <= 0) return null
            File(root, "$aid/c_$cid")
        }
    }

    /** 每个分 P 独立提交。中途取消时已完成的条目可用，再次导入会跳过。 */
    suspend fun copy(plan: ImportPlan, progress: (Int, Long) -> Unit): CopyResult {
        var added = 0
        var existing = plan.existing
        var failed = plan.invalid
        var written = 0L
        val buffer = ByteArray(256 * 1024)
        for ((i, item) in plan.entries.withIndex()) {
            currentCoroutineContext().ensureActive()
            val destination = item.destination
            if (destination.exists()) {
                existing++
                continue
            }
            val temp = File(root, ".import-" + UUID.randomUUID())
            if (!temp.mkdir()) throw IOException("无法创建临时目录")
            try {
                for ((relative, source) in item.files) {
                    val out = File(temp, relative)
                    out.parentFile?.mkdirs()
                    source.open().use { input ->
                        out.outputStream().use { output ->
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                val n = input.read(buffer)
                                if (n < 0) break
                                if (n == 0) throw IOException("文件读取失败")
                                output.write(buffer, 0, n)
                                written += n
                                progress(i + 1, written)
                            }
                        }
                    }
                    val expected = source.size
                    if (expected != null && out.length() != expected) throw IOException("文件长度不一致")
                    if (out.length() == 0L && relative != "danmaku.xml") throw IOException("下载文件为空")
                }
                File(temp, "entry.json").writeBytes(item.metadata)
                currentCoroutineContext().ensureActive()
                destination.parentFile?.mkdirs()
                when {
                    destination.exists() -> existing++
                    temp.renameTo(destination) -> added++
                    else -> throw IOException("无法保存下载")
                }
                written += item.metadata.size
                progress(i + 1, written)
            } catch (e: CancellationException) {
                throw e
            } catch (_: IOException) {
                failed++
            } finally {
                // 只回收本轮新建、尚未提交的临时目录。
                if (temp.exists()) temp.deleteRecursively()
            }
        }
        return CopyResult(added, existing, failed)
    }
}
