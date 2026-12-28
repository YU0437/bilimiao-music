package cn.a10miaomiao.bilimiao.compose.pages.music

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Reorder
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun GroupManager(
    host: MusicHost,
    data: MusicCatalog,
    back: () -> Unit,
    choose: (String) -> Unit,
) {
    val controller = host.controller
    val library = data.library
    val groups = library.groups
    var dialog by remember { mutableStateOf("") }
    var first by remember { mutableStateOf("") }
    var second by remember { mutableStateOf("") }
    val available = remember(data) { data.tracks.filterNot { it.id in library.excluded }.associateBy { it.id } }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().height(60.dp), verticalAlignment = Alignment.CenterVertically) {
            MusicButton(Icons.AutoMirrored.Rounded.ArrowBack, "返回", onClick = back)
            Text("管理分组", Modifier.weight(1f).padding(start = 4.dp), fontSize = 21.sp, fontWeight = FontWeight.Bold)
            MusicButton(Icons.Outlined.Add, "新建分组") { dialog = "new" }
        }
        if (groups.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(
                    Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(15.dp),
                ) {
                    MusicCover(null, "groups", Modifier.size(120.dp), 19.dp)
                    Text("还没有分组", fontSize = 21.sp, fontWeight = FontWeight.SemiBold)
                    Text("同一首歌可以加入多个分组", fontSize = 14.sp, color = musicColors.muted)
                    MusicPill("新建分组", Icons.Outlined.Add, primary = true) { dialog = "new" }
                    MusicPill("浏览全部音乐", Icons.Outlined.FolderOpen) { choose(ALL_MUSIC) }
                }
            }
        } else {
            Text(
                "拖动右侧手柄排序，长按分组拖到另一组可合并",
                Modifier.padding(start = 10.dp, bottom = 12.dp), color = musicColors.muted, fontSize = 13.sp,
            )
            MusicRows(
                groups, { it.id }, modifier = Modifier.weight(1f),
                onMove = { from, to -> controller.edit { copy(groups = groups.move(from, to)) } },
                onStack = { source, target ->
                    first = source
                    second = target
                    dialog = "merge"
                },
            ) { group, handle ->
                val tracks = remember(group, available) { group.ids.mapNotNull { available[it] } }
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { choose(group.id) }
                        .padding(start = 10.dp, top = 9.dp, bottom = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MusicCover(library.covers[group.id] ?: tracks.firstOrNull()?.cover, group.id, Modifier.size(56.dp))
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(
                            group.name, fontWeight = FontWeight.Medium, fontSize = 16.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(3.dp))
                        Text("${tracks.size} 首", fontSize = 13.sp, color = musicColors.muted)
                    }
                    MusicButton(Icons.Rounded.MoreHoriz, "分组选项 · ${group.name}") {
                        first = group.id
                        dialog = "actions"
                    }
                    RowHandle(handle)
                }
            }
        }
    }

    val dismiss = { dialog = "" }
    val name = library.nameOf(first)
    when (dialog) {
        "new" -> NameDialog("新建分组", dismiss = dismiss) {
            controller.edit { addGroup(it) }
            dismiss()
            controller.catalog.value.library.groups.lastOrNull()?.let { group -> choose(group.id) }
        }
        "actions" -> MusicSheet(name, dismiss) {
            SheetAction(Icons.Outlined.DriveFileRenameOutline, "重命名") { dialog = "rename" }
            if (groups.size > 1) {
                SheetAction(Icons.Outlined.Reorder, "移到指定位置") { dialog = "position" }
            }
            SheetAction(Icons.Outlined.Image, "自定义封面") { dialog = "cover" }
            SheetAction(Icons.Outlined.DeleteOutline, "删除分组", musicColors.danger) { dialog = "delete" }
        }
        "position" -> PositionDialog(groups.size, dismiss) { to ->
            controller.edit { copy(groups = groups.move(groups.indexOfFirst { it.id == first }, to)) }
            dismiss()
        }
        "rename" -> NameDialog("重命名分组", initial = name, dismiss = dismiss) {
            controller.edit { renameGroup(first, it) }
            dismiss()
        }
        "cover" -> ArtworkSheet(host, library, first, dismiss)
        "delete", "merge" -> {
            val merge = dialog == "merge"
            AlertDialog(
                onDismissRequest = dismiss,
                title = { Text(if (merge) "合并分组" else "删除分组") },
                text = {
                    Text(
                        if (merge) "将「$name」中的歌曲追加到「${library.nameOf(second)}」并去重。原分组将被移除。"
                        else "只删除「$name」的分组记录，下载和其他分组都将保留。"
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        controller.edit { if (merge) mergeGroups(first, second) else removeGroup(first) }
                        dismiss()
                    }) { Text(if (merge) "合并" else "删除") }
                },
                dismissButton = { TextButton(onClick = dismiss) { Text("取消") } },
            )
        }
    }
}
