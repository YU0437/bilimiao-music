package cn.a10miaomiao.bilimiao.compose.pages.music

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.automirrored.outlined.PlaylistAdd
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArtTrack
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Collections
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material.icons.outlined.Reorder
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.Wallpaper
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.a10miaomiao.bilimiao.compose.common.download.createLocalPlayerSource
import cn.a10miaomiao.bilimiao.compose.common.localPageNavigation
import cn.a10miaomiao.bilimiao.compose.pages.bangumi.BangumiDetailPage
import cn.a10miaomiao.bilimiao.compose.pages.video.VideoDetailPage
import com.a10miaomiao.bilimiao.comm.delegate.player.BasePlayerDelegate
import com.a10miaomiao.bilimiao.comm.toast.GlobalToaster
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.runtime.rememberCoroutineScope
import org.kodein.di.compose.rememberInstance

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MusicSheet(
    title: String,
    dismiss: () -> Unit,
    scroll: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = dismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = musicColors.plate,
        contentColor = musicColors.ink,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        scrimColor = Color.Black.copy(alpha = .46f),
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 15.dp).imePadding()) {
            Text(
                title, Modifier.padding(horizontal = 12.dp).padding(bottom = 14.dp), fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            Column(
                Modifier.fillMaxWidth().weight(1f, fill = false)
                    .then(if (scroll) Modifier.verticalScroll(rememberScrollState()) else Modifier),
                content = content,
            )
            Spacer(Modifier.height(14.dp))
        }
    }
}

@Composable
internal fun SheetAction(
    icon: ImageVector,
    text: String,
    tint: Color = musicColors.ink,
    detail: String? = null,
    end: (@Composable () -> Unit)? = null,
    click: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(14.dp)).clickable(onClick = click)
            .padding(horizontal = 13.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(22.dp), tint = tint)
        Column(Modifier.weight(1f)) {
            Text(text, fontSize = 16.sp, color = tint, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (detail != null) Text(detail, fontSize = 13.sp, color = musicColors.muted)
        }
        end?.invoke()
    }
}

@Composable
internal fun NameDialog(
    title: String,
    initial: String = "",
    allowClear: Boolean = false,
    dismiss: () -> Unit,
    save: (String) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(100) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = { Text(if (allowClear) "留空将恢复原标题" else "分组名称") },
                shape = RoundedCornerShape(14.dp),
            )
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank() || allowClear,
                onClick = { save(name.trim()) },
            ) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text("取消") } },
    )
}

@Composable
internal fun PositionDialog(
    maxPosition: Int,
    dismiss: () -> Unit,
    move: (Int) -> Unit,
) {
    var value by rememberSaveable { mutableStateOf("") }
    val target = value.toIntOrNull()?.takeIf { it in 1..maxPosition }
    fun submit() {
        if (target != null) move(target - 1)
    }
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text("移到指定位置") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = value,
                    onValueChange = { value = it.filter(Char::isDigit).take(8) },
                    singleLine = true,
                    label = { Text("起始序号 · 1 – $maxPosition") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                    isError = value.isNotBlank() && target == null,
                    shape = RoundedCornerShape(14.dp),
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    TextButton(onClick = { move(0) }) { Text("移到最前") }
                    TextButton(onClick = { move(maxPosition - 1) }) { Text("移到最后") }
                }
            }
        },
        confirmButton = { TextButton(onClick = ::submit, enabled = target != null) { Text("移动") } },
        dismissButton = { TextButton(onClick = dismiss) { Text("取消") } },
    )
}

@Composable
internal fun ArtworkSheet(host: MusicHost, library: MusicLibrary, key: String, dismiss: () -> Unit) {
    val controller = host.controller
    MusicSheet("自定义外观", dismiss) {
        SheetAction(Icons.Outlined.Image, "更换「${library.nameOf(key)}」封面") {
            dismiss()
            host.selectCover(key)
        }
        if (key in library.covers) {
            SheetAction(Icons.Outlined.Restore, "恢复自动封面") {
                controller.edit { copy(covers = covers - key) }
                dismiss()
            }
        }
        SheetAction(Icons.Outlined.Wallpaper, "从相册选择背景") {
            dismiss()
            host.selectCover(WALLPAPER)
        }
        if (WALLPAPER in library.covers) {
            SheetAction(Icons.Outlined.Restore, "恢复默认背景") {
                controller.edit { copy(covers = covers - WALLPAPER) }
                dismiss()
            }
        }
        SheetAction(
            Icons.Outlined.Collections,
            "纯封面模式",
            detail = "收起唱片卡片的外框",
            end = { Switch(checked = library.imageOnly, onCheckedChange = null) },
        ) { controller.edit { copy(imageOnly = !imageOnly) } }
    }
}

@Composable
internal fun GroupPicker(controller: MusicController, ids: List<String>, dismiss: () -> Unit) {
    val data by controller.catalog.collectAsState()
    val groups = data.library.groups
    var create by rememberSaveable { mutableStateOf(groups.isEmpty()) }
    if (create) {
        NameDialog("新建分组", dismiss = { if (groups.isEmpty()) dismiss() else create = false }) {
            controller.edit { addGroup(it, ids) }
            GlobalToaster.show("已加入「$it」")
            dismiss()
        }
        return
    }
    var changes by remember { mutableStateOf(emptyMap<String, Boolean>()) }
    MusicSheet("选择分组 · ${ids.size} 首", dismiss, scroll = false) {
        SheetAction(Icons.Outlined.Add, "新建分组", tint = musicColors.accent) { create = true }
        LazyColumn(Modifier.weight(1f, fill = false)) {
            items(groups, key = { it.id }) { group ->
                val matches = remember(group.ids, ids) {
                    val existing = group.ids.toSet()
                    ids.count { it in existing }
                }
                val checked = changes[group.id] ?: (matches == ids.size)
                SheetAction(
                    Icons.Outlined.FolderOpen,
                    group.name,
                    detail = if (matches in 1 until ids.size && group.id !in changes) "已包含 $matches 首" else null,
                    end = { Checkbox(checked, onCheckedChange = null) },
                ) { changes = changes + (group.id to !checked) }
            }
        }
        MusicPill("完成", Icons.Outlined.Check, Modifier.fillMaxWidth(), primary = true) {
            controller.edit { changes.entries.fold(this) { lib, (group, add) -> lib.assign(group, ids, add) } }
            dismiss()
        }
    }
}

@Composable
internal fun TrackMenu(
    track: MusicTrack,
    host: MusicHost,
    dismiss: () -> Unit,
    shelf: String = ALL_MUSIC,
    showPlay: Boolean = false,
    onPosition: (() -> Unit)? = null,
    onVideo: () -> Unit = {},
) {
    val controller = host.controller
    val data by controller.catalog.collectAsState()
    val library = data.library
    val exporting by controller.exporting.collectAsState()
    val nav = localPageNavigation()
    val player by rememberInstance<BasePlayerDelegate>()
    val scope = rememberCoroutineScope()
    var submenu by rememberSaveable { mutableStateOf("") }
    val ids = listOf(track.id)
    val excluded = track.id in library.excluded
    if (submenu == "group") {
        GroupPicker(controller, ids, dismiss)
        return
    }
    if (submenu == "name") {
        NameDialog("编辑曲名", track.title, allowClear = true, dismiss = dismiss) {
            controller.edit { customTitle(track.id, it) }
            dismiss()
        }
        return
    }
    MusicSheet(track.title, dismiss) {
        if (!excluded) {
            if (showPlay && track.playable) {
                SheetAction(Icons.Rounded.PlayArrow, "只听音频") {
                    controller.play(listOf(track), track.id)
                    dismiss()
                }
            }
            SheetAction(Icons.Outlined.FolderOpen, "整理到分组") { submenu = "group" }
            if (onPosition != null) {
                SheetAction(Icons.Outlined.Reorder, "移到指定位置") {
                    dismiss()
                    onPosition()
                }
            }
            if (library.groups.any { it.id == shelf }) {
                SheetAction(Icons.Outlined.RemoveCircleOutline, "移出当前分组") {
                    controller.edit { assign(shelf, ids, false) }
                    dismiss()
                }
            }
            if (track.playable) {
                SheetAction(Icons.Outlined.SkipNext, "下一首播放") {
                    controller.enqueue(listOf(track), true)
                    dismiss()
                }
                SheetAction(Icons.AutoMirrored.Outlined.PlaylistAdd, "加入播放队列") {
                    controller.enqueue(listOf(track))
                    dismiss()
                }
            }
        }
        HorizontalDivider(color = musicColors.line)
        SheetAction(Icons.Outlined.PlayCircleOutline, "播放本地视频") {
            // 弹层移除会取消这里的 scope，先完成文件检查和切换。
            scope.launch {
                val source = withContext(Dispatchers.IO) {
                    runCatching {
                        createLocalPlayerSource(track.entryDir, track.cid, track.title, track.cover)
                    }.getOrNull()
                }
                if (source == null) GlobalToaster.show("无法读取视频文件")
                else {
                    player.openPlayer(source)
                    onVideo()
                }
                dismiss()
            }
        }
        if (track.videoId.isNotBlank() || track.seasonId != null) {
            SheetAction(Icons.AutoMirrored.Outlined.OpenInNew, "打开 B 站原视频") {
                dismiss()
                if (track.seasonId != null) {
                    nav.navigate(BangumiDetailPage(id = track.seasonId, epId = track.episodeId.orEmpty()))
                } else nav.navigate(VideoDetailPage(id = track.videoId))
            }
        }
        if (track.playable) {
            SheetAction(
                Icons.Outlined.FileDownload,
                if (exporting == track.id) "正在导出…" else "提取音频 · M4A",
                detail = "保留原视频，另存音轨",
            ) {
                dismiss()
                host.export(track)
            }
        }
        SheetAction(Icons.Outlined.DriveFileRenameOutline, "编辑曲名") { submenu = "name" }
        SheetAction(Icons.Outlined.ArtTrack, "更换歌曲封面") {
            dismiss()
            host.selectCover(track.id)
        }
        if (track.id in library.covers) {
            SheetAction(Icons.Outlined.Restore, "跟随视频封面") {
                controller.edit { copy(covers = covers - track.id) }
                dismiss()
            }
        }
        SheetAction(
            if (excluded) Icons.Outlined.Restore else Icons.Outlined.Block,
            if (excluded) "恢复到音乐库" else "从音乐库排除",
            tint = if (excluded) musicColors.accent else musicColors.danger,
            detail = if (excluded) null else "仍可在下载列表中看视频",
        ) {
            controller.edit { assign(EXCLUDED_MUSIC, ids, !excluded) }
            dismiss()
        }
    }
}
