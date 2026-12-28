package cn.a10miaomiao.bilimiao.compose.pages.download

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.a10miaomiao.bilimiao.compose.common.localContentInsets
import cn.a10miaomiao.bilimiao.compose.common.localPageNavigation
import cn.a10miaomiao.bilimiao.compose.common.toPaddingValues
import cn.a10miaomiao.bilimiao.compose.pages.music.EXCLUDED_MUSIC
import cn.a10miaomiao.bilimiao.compose.pages.music.GroupPicker
import cn.a10miaomiao.bilimiao.compose.pages.music.LocalMusicHost
import cn.a10miaomiao.bilimiao.compose.pages.music.MusicButton
import cn.a10miaomiao.bilimiao.compose.pages.music.MusicCatalog
import cn.a10miaomiao.bilimiao.compose.pages.music.MusicDock
import cn.a10miaomiao.bilimiao.compose.pages.music.MusicHost
import cn.a10miaomiao.bilimiao.compose.pages.music.MusicLibraryPage
import cn.a10miaomiao.bilimiao.compose.pages.music.MusicSheet
import cn.a10miaomiao.bilimiao.compose.pages.music.MusicSurface
import cn.a10miaomiao.bilimiao.compose.pages.music.MusicTrack
import cn.a10miaomiao.bilimiao.compose.pages.music.SheetAction
import cn.a10miaomiao.bilimiao.compose.pages.music.TrackMenu
import cn.a10miaomiao.bilimiao.compose.pages.music.musicColors

/** 在原下载列表和分 P 详情中复用音乐库的操作，始终只处理已完成的分 P。 */
@Composable
internal fun DownloadFrame(
    title: String,
    size: String = "",
    help: (() -> Unit)? = null,
    content: @Composable (Map<String, MusicTrack>, (List<MusicTrack>) -> Unit) -> Unit,
) {
    val host = LocalMusicHost.current
    val nav = localPageNavigation()
    val catalog = host?.controller?.catalog?.collectAsState()?.value
    val byPath = remember(catalog?.tracks) { catalog?.tracks.orEmpty().associateBy { it.entryDir } }
    var selected by remember { mutableStateOf(emptyList<String>()) }

    MusicSurface {
        Column(
            Modifier.align(Alignment.TopCenter).padding(localContentInsets().toPaddingValues())
                .widthIn(max = 840.dp).fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                Modifier.fillMaxWidth().height(60.dp).padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MusicButton(Icons.AutoMirrored.Rounded.ArrowBack, "返回") { nav.popBackStack() }
                Text(
                    title, Modifier.weight(1f).padding(start = 4.dp), fontSize = 21.sp,
                    fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                if (size.isNotBlank()) {
                    Text(size, Modifier.padding(end = 4.dp), fontSize = 13.sp, color = musicColors.muted)
                }
                if (host != null) {
                    MusicButton(Icons.Rounded.LibraryMusic, "打开音乐库") { nav.navigate(MusicLibraryPage()) }
                }
                if (help != null) MusicButton(Icons.Outlined.HelpOutline, "下载路径和帮助", onClick = help)
            }
            Column(Modifier.fillMaxWidth().weight(1f)) {
                content(byPath) { tracks -> selected = tracks.map { it.entryDir } }
            }
            if (host != null) MusicDock(host.controller, Modifier.padding(horizontal = 12.dp, vertical = 9.dp))
        }
        if (host != null && catalog != null && selected.isNotEmpty()) {
            val tracks = selected.mapNotNull(byPath::get)
            val dismiss = { selected = emptyList<String>() }
            if (tracks.size == 1) {
                TrackMenu(tracks.first(), host, dismiss, showPlay = true)
            } else if (tracks.isNotEmpty()) {
                DownloadGroupMenu(host, catalog, tracks, dismiss)
            }
        }
    }
}

@Composable
private fun DownloadGroupMenu(
    host: MusicHost,
    data: MusicCatalog,
    tracks: List<MusicTrack>,
    dismiss: () -> Unit,
) {
    val controller = host.controller
    val included = tracks.filterNot { it.id in data.library.excluded }
    val playable = included.filter { it.playable }
    val excluded = tracks.filter { it.id in data.library.excluded }
    var grouping by remember { mutableStateOf(false) }
    if (grouping) {
        GroupPicker(controller, included.map { it.id }, dismiss)
        return
    }
    MusicSheet("已下载的 ${tracks.size} 个分集", dismiss) {
        if (playable.isNotEmpty()) {
            SheetAction(Icons.Rounded.PlayArrow, "只听音频 · ${playable.size} 首") {
                controller.play(playable, playable.first().id)
                dismiss()
            }
        }
        if (included.isNotEmpty()) {
            SheetAction(Icons.Outlined.FolderOpen, "批量整理到分组") { grouping = true }
            SheetAction(
                Icons.Outlined.Block, "从音乐库排除 ${included.size} 首",
                tint = musicColors.danger, detail = "保留视频和原分组",
            ) {
                controller.edit { assign(EXCLUDED_MUSIC, included.map { it.id }, true) }
                dismiss()
            }
        }
        if (excluded.isNotEmpty()) {
            SheetAction(Icons.Outlined.Restore, "恢复已排除的 ${excluded.size} 首") {
                controller.edit { assign(EXCLUDED_MUSIC, excluded.map { it.id }, false) }
                dismiss()
            }
        }
    }
}
