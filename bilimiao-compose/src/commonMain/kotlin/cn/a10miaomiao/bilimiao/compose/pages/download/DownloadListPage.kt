package cn.a10miaomiao.bilimiao.compose.pages.download

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cn.a10miaomiao.bilimiao.compose.base.ComposePage
import cn.a10miaomiao.bilimiao.compose.common.diViewModel
import cn.a10miaomiao.bilimiao.compose.common.download.DownloadManager
import cn.a10miaomiao.bilimiao.compose.common.download.entry.BiliDownloadEntryAndPathInfo
import cn.a10miaomiao.bilimiao.compose.common.download.entry.CurrentDownloadInfo
import cn.a10miaomiao.bilimiao.compose.common.localPageNavigation
import cn.a10miaomiao.bilimiao.compose.common.mypage.PageConfig
import cn.a10miaomiao.bilimiao.compose.common.navigation.PageNavigation
import cn.a10miaomiao.bilimiao.compose.pages.bangumi.BangumiDetailPage
import cn.a10miaomiao.bilimiao.compose.pages.download.components.DownloadListItem
import cn.a10miaomiao.bilimiao.compose.pages.music.LocalMusicHost
import cn.a10miaomiao.bilimiao.compose.pages.music.MusicMigrationPage
import cn.a10miaomiao.bilimiao.compose.pages.music.MusicTabs
import cn.a10miaomiao.bilimiao.compose.pages.video.VideoDetailPage
import com.a10miaomiao.bilimiao.comm.toast.GlobalToaster
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import org.kodein.di.DI
import org.kodein.di.DIAware
import org.kodein.di.instance

@Serializable
class DownloadListPage : ComposePage {

    @Composable
    override fun Content() {
        val viewModel: DownloadListPageViewModel = diViewModel { DownloadListPageViewModel(it) }
        val platformContext = cn.a10miaomiao.bilimiao.compose.platform.LocalPlatformContext.current
        LaunchedEffect(Unit) {
            viewModel.openUrl = { platformContext.openUrl(it) }
            viewModel.copyToClipboard = { platformContext.copyToClipboard(it) }
        }
        DownloadListPageContent(viewModel)
    }

}

internal class DownloadListPageViewModel(
    override val di: DI,
) : ViewModel(), DIAware {

    private val downloadManager by instance<DownloadManager>()
    private val pageNavigation by instance<PageNavigation>()

    var openUrl: (String) -> Unit = {}
    var copyToClipboard: (String) -> Unit = {}

    var downloadListVersion = 0
    val downloadList = MutableStateFlow(emptyList<BiliDownloadEntryAndPathInfo>())
    val curDownload = MutableStateFlow<CurrentDownloadInfo?>(null)
    var downloadPath by mutableStateOf("")
        private set

    init {
        loadDownloadList()
    }

    private fun loadDownloadList() = viewModelScope.launch {
        downloadPath = downloadManager.getDownloadPath()
        downloadList.value = downloadManager.downloadList
        launch {
            downloadManager.downloadListVersion.collect {
                if (it != downloadListVersion) {
                    downloadListVersion = it
                    downloadPath = downloadManager.getDownloadPath()
                    downloadList.value = downloadManager.downloadList
                }
            }
        }
        launch {
            downloadManager.curDownload.collect(curDownload::value::set)
        }
    }

    /**
     * 先按 (type, id) 完整聚合全部合集并排序（避免不相邻分P拆成多张卡片），
     * 再按状态筛选，保证总数、下载中数、已完成数口径一致。
     */
    fun groupDownloadList(
        list: List<BiliDownloadEntryAndPathInfo>,
    ): List<DownloadInfo> {
        val groupMap = LinkedHashMap<Pair<DownloadType, Long>, MutableList<BiliDownloadEntryAndPathInfo>>()
        list.forEach { entryInfo ->
            val item = entryInfo.toDownloadItemInfo()
            val key = item.type to item.id
            groupMap.getOrPut(key) { mutableListOf() }.add(entryInfo)
        }

        return groupMap.values.mapNotNull { entries ->
            if (entries.isEmpty()) return@mapNotNull null
            val firstEntry = entries[0]
            val items = entries
                .map { it.toDownloadItemInfo() }
                .sortedWith(downloadItemComparator)
                .toMutableList()
            val firstItem = items[0]
            val totalBytes = items.sumOf { it.total_bytes }
            val downloadedBytes = items.sumOf { it.downloaded_bytes }
            val isCompleted = items.all { it.is_completed }
            val latestUpdate = items.maxOfOrNull { it.time_update_stamp } ?: 0L
            DownloadInfo(
                dir_path = firstEntry.pageDirPath,
                media_type = firstEntry.entry.media_type,
                has_dash_audio = firstEntry.entry.has_dash_audio,
                is_completed = isCompleted,
                total_bytes = totalBytes,
                downloaded_bytes = downloadedBytes,
                title = firstEntry.entry.title,
                cover = firstEntry.entry.cover,
                cid = firstItem.cid,
                id = firstItem.id,
                type = firstItem.type,
                items = items,
                time_update_stamp = latestUpdate,
                bvid = firstEntry.entry.bvid,
            )
        }.sortedByDescending { it.time_update_stamp }
    }

    fun filterGroupedList(
        grouped: List<DownloadInfo>,
        status: Int,
    ): List<DownloadInfo> = when (status) {
        1 -> grouped.filter { !it.is_completed }
        2 -> grouped.filter { it.is_completed }
        else -> grouped
    }

    fun toDetailPage(item: DownloadInfo) {
        pageNavigation.navigate(
            DownloadDetailPage(
                path = item.dir_path
            )
        )
    }

    fun openOriginPage(item: DownloadInfo) {
        when (item.type) {
            DownloadType.BANGUMI -> {
                pageNavigation.navigate(BangumiDetailPage(id = item.id.toString()))
            }
            DownloadType.VIDEO -> {
                val targetId = item.bvid?.takeIf { it.isNotBlank() } ?: item.id.toString()
                pageNavigation.navigate(VideoDetailPage(id = targetId))
            }
        }
    }

    fun deleteGroup(info: DownloadInfo) {
        val currentTask = curDownload.value
        if (currentTask != null && currentTask.parentId == info.id.toString()) {
            downloadManager.cancelDownload(currentTask.taskId)
        }
        info.items.forEach { item ->
            downloadManager.deleteDownload(info.dir_path, item.dir_path)
        }
        GlobalToaster.show("已删除：${info.title}")
        downloadList.value = downloadManager.downloadList
    }

    fun openBiliDownOutGithubWebsite() {
        openUrl("https://github.com/10miaomiao/bili-down-out")
    }

    fun copyDownloadPathToClipboard() {
        copyToClipboard(downloadPath)
        GlobalToaster.show("已复制路径到剪切板")
    }
}

@Composable
internal fun DownloadListPageContent(
    viewModel: DownloadListPageViewModel
) {
    PageConfig(title = "下载列表")
    val nav = localPageNavigation()
    val canMigrate = LocalMusicHost.current?.migration != null
    var status by rememberSaveable { mutableStateOf(0) }
    val downloadList by viewModel.downloadList.collectAsState()
    val curDownload by viewModel.curDownload.collectAsState()
    val groupedList = remember(downloadList) {
        viewModel.groupDownloadList(downloadList)
    }
    val list = remember(groupedList, status) {
        viewModel.filterGroupedList(groupedList, status)
    }
    val downloadingCount = remember(groupedList) { groupedList.count { !it.is_completed } }
    val completedCount = remember(groupedList) { groupedList.count { it.is_completed } }
    val totalSizeText = remember(groupedList) {
        formatFileSize(groupedList.sumOf { it.total_bytes })
    }

    var showHelpDialog by remember { mutableStateOf(false) }
    var pendingDeleteGroup by remember { mutableStateOf<DownloadInfo?>(null) }

    if (showHelpDialog) {
        val downloadPath = viewModel.downloadPath
        AlertDialog(
            onDismissRequest = { showHelpDialog = false },
            title = { Text(text = "下载路径") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(text = "视频下载文件夹为：$downloadPath")
                    Text(text = "目录结构与B站官方客户端保持一致，可与B站官方客户端相互复制缓存文件")
                    Text(text = "如需导出视频文件可使用 BiliDownOut 导出")
                }
            },
            confirmButton = {
                Row {
                    TextButton(
                        onClick = {
                            viewModel.openBiliDownOutGithubWebsite()
                            showHelpDialog = false
                        },
                    ) {
                        Text("下载BiliDownOut")
                    }
                    TextButton(
                        onClick = {
                            viewModel.copyDownloadPathToClipboard()
                            showHelpDialog = false
                        },
                    ) {
                        Text("复制路径")
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showHelpDialog = false },
                ) {
                    Text("取消")
                }
            }
        )
    }

    pendingDeleteGroup?.let { group ->
        AlertDialog(
            onDismissRequest = { pendingDeleteGroup = null },
            title = { Text(text = "删除合集") },
            text = {
                Text(text = "确定要删除「${group.title}」的全部 ${group.items.size} 个本地缓存吗？此操作无法撤销。")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteGroup(group)
                        pendingDeleteGroup = null
                    }
                ) {
                    Text(
                        text = "删除",
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteGroup = null }) {
                    Text("取消")
                }
            }
        )
    }

    DownloadFrame("下载列表", totalSizeText, help = { showHelpDialog = true }) { byPath, showMusic ->
        MusicTabs(
            listOf("全部 ${groupedList.size}", "下载中 $downloadingCount", "已完成 $completedCount"),
            status, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        ) { status = it }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(vertical = 8.dp),
        ) {
            if (list.isEmpty()) {
                item(key = "empty_state") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 80.dp, horizontal = 24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Download,
                                contentDescription = null,
                                modifier = Modifier.size(48.dp),
                                tint = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
                            )
                            Text(
                                text = when (status) {
                                    1 -> "没有正在下载的任务"
                                    2 -> "没有已完成的缓存"
                                    else -> "暂无下载任务"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.outline,
                            )
                            if (canMigrate && groupedList.isEmpty() && status == 0) {
                                TextButton(onClick = { nav.navigate(MusicMigrationPage) }) {
                                    Text("从原版迁移")
                                }
                            }
                        }
                    }
                }
            } else {
                items(
                    items = list,
                    key = { "${it.type.name}_${it.id}_${it.dir_path}" },
                ) { item ->
                    val tracks = remember(item, byPath) { item.items.mapNotNull { byPath[it.dir_path] } }
                    DownloadListItem(
                        onMusicClick = if (tracks.isEmpty()) null else ({ showMusic(tracks) }),
                        curDownload = curDownload,
                        item = item,
                        onClick = {
                            viewModel.toDetailPage(item)
                        },
                        onOpenOriginClick = {
                            viewModel.openOriginPage(item)
                        },
                        onDeleteClick = {
                            pendingDeleteGroup = item
                        },
                    )
                }
            }
        }
    }
}
