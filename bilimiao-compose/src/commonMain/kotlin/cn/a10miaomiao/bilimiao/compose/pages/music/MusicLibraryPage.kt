package cn.a10miaomiao.bilimiao.compose.pages.music

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material.icons.outlined.Reorder
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.a10miaomiao.bilimiao.compose.LocalStartViewState
import cn.a10miaomiao.bilimiao.compose.base.ComposePage
import cn.a10miaomiao.bilimiao.compose.common.BackHandler
import cn.a10miaomiao.bilimiao.compose.common.localContentInsets
import cn.a10miaomiao.bilimiao.compose.common.localPageNavigation
import cn.a10miaomiao.bilimiao.compose.common.mypage.PageConfig
import cn.a10miaomiao.bilimiao.compose.common.toPaddingValues
import cn.a10miaomiao.bilimiao.compose.pages.download.DownloadListPage
import com.a10miaomiao.bilimiao.comm.toast.GlobalToaster
import kotlinx.coroutines.delay
import kotlinx.serialization.Serializable

@Serializable
class MusicLibraryPage(val shelf: String = ALL_MUSIC, val manage: Boolean = false) : ComposePage {
    @Composable
    override fun Content() {
        PageConfig(title = "我的音乐")
        val host = LocalMusicHost.current ?: return
        val data by host.controller.catalog.collectAsState()
        val nav = localPageNavigation()
        val insets = localContentInsets()
        var openShelf by rememberSaveable { mutableStateOf(shelf) }
        var manager by rememberSaveable { mutableStateOf(manage) }
        LaunchedEffect(data.ready, data.library.groups, openShelf) {
            // 当前分组被删除或合并后，返回音乐库仍有可用的列表。
            if (data.ready && openShelf !in BUILT_IN_SHELVES && data.library.groups.none { it.id == openShelf }) {
                openShelf = ALL_MUSIC
            }
        }
        val back = {
            if (manager != manage) manager = manage else nav.popBackStack()
            Unit
        }
        BackHandler(manager != manage, back)
        MusicSurface(data.library.covers[WALLPAPER]) {
            BoxWithConstraints(
                Modifier.padding(insets.toPaddingValues()).imePadding().align(Alignment.TopCenter)
                    .widthIn(max = 840.dp).fillMaxSize().padding(horizontal = 12.dp),
            ) {
                val compact = maxHeight < 435.dp
                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                    AnimatedContent(manager, Modifier.weight(1f).fillMaxWidth()) { showManager ->
                        if (showManager) {
                            GroupManager(host, data, back) { id ->
                                openShelf = id
                                manager = false
                            }
                        } else {
                            MusicCollection(
                                host, data, openShelf, back, compact,
                                choose = { openShelf = it },
                                manageGroups = { manager = true },
                            )
                        }
                    }
                    if (!compact) MusicDock(host.controller, Modifier.padding(vertical = 9.dp))
                }
            }
        }
    }
}

@Composable
private fun MusicCollection(
    host: MusicHost,
    data: MusicCatalog,
    shelf: String,
    back: () -> Unit,
    compact: Boolean,
    choose: (String) -> Unit,
    manageGroups: () -> Unit,
) {
    val controller = host.controller
    val playback by controller.playback.collectAsState()
    val library = data.library
    val nav = localPageNavigation()
    val start = LocalStartViewState.current
    var search by rememberSaveable { mutableStateOf(false) }
    var keyword by rememberSaveable { mutableStateOf("") }
    var selecting by rememberSaveable(shelf) { mutableStateOf(false) }
    var selected by remember(shelf) { mutableStateOf(emptySet<String>()) }
    var dialog by remember { mutableStateOf("") }
    var actions by remember { mutableStateOf<MusicTrack?>(null) }
    var stack by remember { mutableStateOf(emptyList<String>()) }
    var positioning by remember(shelf) { mutableStateOf(emptySet<String>()) }
    val ranked = shelf == RANKING_MUSIC
    var ranking by rememberSaveable { mutableStateOf(MusicRanking.Count) }
    val display = if (ranked) liveListening(library, controller, playback) else library
    val tracks = remember(display, data.tracks, shelf, ranking) {
        display.tracksFor(shelf, data.tracks, ranking)
    }
    val ranks = remember(tracks, ranked) {
        if (ranked) tracks.mapIndexed { index, track -> track.id to index + 1 }.toMap() else emptyMap()
    }
    val filtered = remember(tracks, keyword) {
        val query = keyword.trim()
        if (query.isEmpty()) tracks else tracks.filter {
            it.title.contains(query, true) || it.subtitle.contains(query, true) || it.videoId.contains(query, true)
        }
    }
    val playable = remember(filtered) { filtered.filter { it.playable } }
    val shelfScroll = rememberLazyListState()
    val drops = remember(shelfScroll, shelf) { ShelfDrops(shelfScroll) }
    val isCustom = library.groups.any { it.id == shelf }
    val excluded = shelf == EXCLUDED_MUSIC
    val canOrder = !excluded && !ranked && shelf != RECENT_MUSIC && keyword.isBlank()
    val sortable = canOrder && !selecting
    val state = rememberLazyListState()
    val selectedIds = remember(tracks, selected) { tracks.map { it.id }.filter { it in selected } }

    fun finishSelection() {
        selecting = false
        selected = emptySet()
    }

    fun close() {
        when {
            selecting -> finishSelection()
            search -> {
                keyword = ""
                search = false
            }
            else -> back()
        }
    }

    BackHandler(selecting || search) { close() }
    LaunchedEffect(shelf, keyword, ranking) { state.scrollToItem(0) }
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().height(if (compact) 48.dp else 60.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MusicButton(Icons.AutoMirrored.Rounded.ArrowBack, "返回", onClick = ::close)
            Text(
                if (selecting) "已选 ${selectedIds.size} 首" else library.nameOf(shelf),
                Modifier.weight(1f).padding(start = 4.dp),
                fontSize = 21.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (selecting) {
                TextButton(onClick = {
                    val visible = filtered.map { it.id }.toSet()
                    selected = if (selected.containsAll(visible)) selected - visible else selected + visible
                }) { Text(if (filtered.all { it.id in selected }) "取消全选" else "全选") }
            } else {
                if (compact && playback.currentId != null) {
                    MusicButton(Icons.Rounded.Equalizer, "正在播放", tint = musicColors.accent) {
                        nav.navigate(MusicPlayerPage)
                    }
                }
                MusicButton(Icons.Rounded.Search, "在分组内搜索") {
                    search = !search
                    if (!search) keyword = ""
                }
                MusicButton(Icons.Rounded.MoreHoriz, "音乐库选项") { dialog = "options" }
            }
        }
        AnimatedVisibility(search) {
            OutlinedTextField(
                value = keyword, onValueChange = { keyword = it },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 5.dp),
                singleLine = true,
                shape = CircleShape,
                placeholder = { Text("搜索曲名、视频或 BV 号") },
                trailingIcon = {
                    MusicButton(Icons.Rounded.Close, "关闭搜索") {
                        keyword = ""
                        search = false
                    }
                },
            )
        }
        if (!selecting && !(compact && search)) {
            ShelfBar(library, shelf, drops) {
                keyword = ""
                choose(it)
            }
        }
        if (ranked && !selecting) RankingTabs(ranking) { ranking = it }
        when {
            selecting -> SelectionActions(
                canRemove = isCustom,
                canMove = canOrder && selectedIds.size < tracks.size,
                excluded = excluded,
                selected = selectedIds,
                onAssign = { dialog = "assign" },
                onMove = { positioning = selectedIds.toSet() },
                onQueue = {
                    controller.enqueue(tracks.filter { it.id in selected })
                    finishSelection()
                },
                onExclude = {
                    controller.edit { assign(EXCLUDED_MUSIC, selectedIds, !excluded) }
                    finishSelection()
                },
                onRemove = {
                    controller.edit { assign(shelf, selectedIds, false) }
                    finishSelection()
                },
            )
            filtered.isNotEmpty() && !(compact && search) -> Row(
                Modifier.fillMaxWidth().padding(vertical = 6.dp, horizontal = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (excluded) {
                    Text(
                        "仅从听歌队列排除，视频仍保留", Modifier.weight(1f),
                        color = musicColors.muted, fontSize = 13.sp,
                    )
                } else if (playable.isNotEmpty()) {
                    MusicPill("播放 ${playable.size} 首", Icons.Rounded.PlayArrow, primary = true) {
                        val first = if (library.mode == PlayMode.Shuffle) playable.random() else playable.first()
                        controller.play(playable, first.id)
                    }
                    MusicButton(Icons.Rounded.Shuffle, "随机播放") {
                        controller.play(playable, playable.random().id, PlayMode.Shuffle)
                    }
                }
                if (!excluded) Spacer(Modifier.weight(1f))
                if (sortable) MusicButton(Icons.AutoMirrored.Rounded.Sort, "排序") { dialog = "sort" }
                MusicButton(Icons.Outlined.Checklist, "批量选择") { selecting = true }
            }
        }
        if (filtered.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Column(
                    Modifier.verticalScroll(rememberScrollState()).padding(vertical = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    MusicCover(library.covers[shelf], shelf, Modifier.size(108.dp), 18.dp)
                    val empty = when {
                        !data.ready -> "正在读取本地下载…"
                        keyword.isNotBlank() -> "没有找到匹配的曲目"
                        excluded -> "没有排除的视频"
                        isCustom -> "这个分组还是空的"
                        ranked -> "开始听歌后，这里会显示收听次数和时长"
                        shelf == RECENT_MUSIC -> "还没有播放记录"
                        shelf == UNGROUPED_MUSIC -> "所有歌曲都已分组"
                        else -> "下载视频后，音轨会自动出现在这里"
                    }
                    Text(empty, color = musicColors.muted, fontSize = 15.sp)
                    if (data.ready && keyword.isBlank()) {
                        if (shelf == ALL_MUSIC) {
                            MusicPill("搜索 B 站视频", Icons.Rounded.Search, primary = true) {
                                start.openSearchDialog("", 0, true)
                            }
                            MusicPill("下载列表", Icons.Outlined.FileDownload) { nav.navigate(DownloadListPage()) }
                            if (data.tracks.isEmpty() && host.migration != null) {
                                MusicPill("从原版迁移", Icons.Outlined.FileUpload) { nav.navigate(MusicMigrationPage) }
                            }
                        } else if (isCustom && data.shelf(ALL_MUSIC).isNotEmpty()) {
                            MusicPill("添加歌曲", Icons.Outlined.Add, primary = true) { dialog = "add" }
                        } else {
                            MusicPill("浏览全部音乐", Icons.Outlined.FolderOpen) { choose(ALL_MUSIC) }
                        }
                    }
                }
            }
        } else {
            MusicRows(
                items = filtered,
                key = { it.id },
                modifier = Modifier.weight(1f),
                state = state,
                onMove = if (!sortable) null else { from, to ->
                    val ids = tracks.move(from, to).map { it.id }
                    controller.edit { reorder(shelf, ids, data.tracks.map { it.id }) }
                },
                onStack = if (excluded || selecting) null else { from, to ->
                    stack = listOf(to, from)
                    dialog = "stack"
                },
                drops = drops,
                onDrop = { id, target ->
                    if (target != shelf && library.groups.any { it.id == target }) {
                        controller.edit { assign(target, listOf(id), true) }
                        GlobalToaster.show("已加入「${library.nameOf(target)}」")
                    }
                },
            ) { track, handle ->
                TrackRow(
                    track, handle,
                    current = track.id == playback.currentId,
                    selected = selecting && track.id in selected,
                    rank = ranks[track.id],
                    stats = if (ranked) display.listening[track.id] else null,
                    ranking = ranking,
                    onMore = { actions = track },
                ) {
                    when {
                        selecting -> selected = if (track.id in selected) selected - track.id else selected + track.id
                        excluded || !track.playable -> actions = track
                        track.id == playback.currentId -> nav.navigate(MusicPlayerPage)
                        else -> controller.play(playable, track.id)
                    }
                }
            }
        }
    }
    val dismiss = { dialog = "" }
    when (dialog) {
        "options" -> MusicSheet("音乐库", dismiss) {
            if (isCustom) SheetAction(Icons.Outlined.Add, "添加歌曲") { dialog = "add" }
            SheetAction(Icons.Outlined.FolderOpen, "管理分组", detail = "拖动手柄排序，长按曲目叠放建组") {
                dismiss()
                manageGroups()
            }
            SheetAction(Icons.Outlined.Image, "更换封面与背景") { dialog = "art" }
            SheetAction(Icons.Outlined.Block, "已排除 · ${data.shelf(EXCLUDED_MUSIC).size}") {
                dismiss()
                choose(EXCLUDED_MUSIC)
            }
            if (shelf == RECENT_MUSIC && tracks.isNotEmpty()) {
                SheetAction(Icons.Outlined.DeleteOutline, "清空最近播放") {
                    controller.edit { copy(recent = emptyList()) }
                    dismiss()
                }
            }
            SheetAction(Icons.Outlined.FileDownload, "下载任务与视频") {
                dismiss()
                nav.navigate(DownloadListPage())
            }
        }
        "art" -> ArtworkSheet(host, library, shelf, dismiss)
        "assign" -> GroupPicker(controller, selectedIds) {
            dismiss()
            finishSelection()
        }
        "add" -> AddSongs(data, shelf, controller, dismiss)
        "stack" -> NameDialog("将 2 首歌叠放为分组", dismiss = dismiss) {
            controller.edit { addGroup(it, stack) }
            dismiss()
            controller.catalog.value.library.groups.lastOrNull()?.let { choose(it.id) }
        }
        "sort" -> MusicSheet("调整顺序", dismiss) {
            TrackSort.entries.forEach { sort ->
                SheetAction(Icons.AutoMirrored.Rounded.Sort, sort.label) {
                    val sorted = tracks.sortedFor(sort).map { it.id }
                    controller.edit { reorder(shelf, sorted, data.tracks.map { it.id }) }
                    dismiss()
                }
            }
        }
    }
    actions?.let { track ->
        TrackMenu(
            track, host, { actions = null }, shelf,
            onPosition = if (sortable && tracks.size > 1) {
                { positioning = setOf(track.id) }
            } else null,
        )
    }
    if (positioning.isNotEmpty()) {
        val maxPosition = tracks.size - tracks.count { it.id in positioning } + 1
        PositionDialog(maxPosition, dismiss = { positioning = emptySet() }) { to ->
            val ids = tracks.map { it.id }.moveSelection(positioning, to)
            controller.edit { reorder(shelf, ids, data.tracks.map { it.id }) }
            positioning = emptySet()
            finishSelection()
            state.requestScrollToItem(to)
        }
    }
}

/** 只在榜单可见时刷新未落盘的收听时间。 */
@Composable
private fun liveListening(
    library: MusicLibrary,
    controller: MusicController,
    playback: MusicPlayback,
): MusicLibrary {
    val id = playback.currentId ?: return library
    if (!playback.playing) return library
    var pending by remember(id, library.listening) { mutableLongStateOf(controller.pendingListeningMs(id)) }
    LaunchedEffect(id, library.listening) {
        while (true) {
            delay(1_000L)
            pending = controller.pendingListeningMs(id)
        }
    }
    return remember(library, id, pending) { library.addListeningTime(id, pending) }
}

@Composable
private fun RankingTabs(selected: MusicRanking, choose: (MusicRanking) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 5.dp).selectableGroup()
            .clip(CircleShape).background(musicColors.glass).padding(3.dp),
    ) {
        MusicRanking.entries.forEach { ranking ->
            val active = selected == ranking
            Box(
                Modifier.weight(1f).height(40.dp).clip(CircleShape)
                    .then(if (active) Modifier.background(musicColors.plate) else Modifier)
                    .selectable(active, role = Role.Tab) { choose(ranking) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    ranking.label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                    color = if (active) musicColors.accent else musicColors.muted,
                )
            }
        }
    }
}

@Composable
private fun ShelfBar(library: MusicLibrary, shelf: String, drops: ShelfDrops, choose: (String) -> Unit) {
    val list = remember(library.groups) {
        listOf(ALL_MUSIC, RANKING_MUSIC) + library.groups.map { it.id } +
            listOf(RECENT_MUSIC, UNGROUPED_MUSIC, EXCLUDED_MUSIC)
    }
    val scroll = drops.scroll
    LaunchedEffect(shelf, list) {
        val index = list.indexOf(shelf)
        if (index >= 0 && scroll.layoutInfo.visibleItemsInfo.none {
                it.index == index && it.offset >= 0 && it.offset + it.size <= scroll.layoutInfo.viewportEndOffset
            }
        ) scroll.animateScrollToItem(index)
    }
    LazyRow(
        modifier = Modifier.fillMaxWidth().onGloballyPositioned { drops.bar = it.boundsInRoot() },
        state = scroll,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        items(list, key = { it }) { id ->
            DisposableEffect(id, shelf, drops) { onDispose { drops.bounds.remove(id) } }
            val active = id == shelf || drops.hovered == id
            val target = if (id != shelf && id !in BUILT_IN_SHELVES) {
                Modifier.shelfTarget(id, drops)
            } else Modifier
            Box(
                target.height(45.dp).padding(vertical = 3.dp).clip(CircleShape)
                    .background(if (active) musicColors.ink else musicColors.glass)
                    .clickable { choose(id) }.padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    library.nameOf(id), color = if (active) musicColors.base else musicColors.muted,
                    fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 168.dp),
                )
            }
        }
    }
}

@Composable
private fun SelectionActions(
    canRemove: Boolean,
    canMove: Boolean,
    excluded: Boolean,
    selected: List<String>,
    onAssign: () -> Unit,
    onMove: () -> Unit,
    onQueue: () -> Unit,
    onExclude: () -> Unit,
    onRemove: () -> Unit,
) {
    Row(
        Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val enabled = selected.isNotEmpty()
        if (excluded) {
            MusicPill("恢复到音乐库", Icons.Outlined.Restore, enabled = enabled, onClick = onExclude)
        } else {
            MusicPill("分组", Icons.Outlined.FolderOpen, primary = true, enabled = enabled, onClick = onAssign)
            if (canMove) MusicPill("移动", Icons.Outlined.Reorder, enabled = enabled, onClick = onMove)
            if (canRemove) MusicPill("移出", Icons.Outlined.RemoveCircleOutline, enabled = enabled, onClick = onRemove)
            MusicPill("入队", Icons.AutoMirrored.Rounded.PlaylistAdd, enabled = enabled, onClick = onQueue)
            MusicPill("排除", Icons.Outlined.Block, enabled = enabled, onClick = onExclude)
        }
    }
}

@Composable
private fun AddSongs(data: MusicCatalog, shelf: String, controller: MusicController, dismiss: () -> Unit) {
    val source = remember(data, shelf) {
        val existing = data.shelf(shelf).mapTo(hashSetOf()) { it.id }
        data.shelf(ALL_MUSIC).filterNot { it.id in existing }
    }
    var selected by remember { mutableStateOf(emptySet<String>()) }
    MusicSheet("添加歌曲", dismiss, scroll = false) {
        if (source.isEmpty()) {
            Text("没有可添加的歌曲", Modifier.padding(16.dp), color = musicColors.muted)
        } else {
            MusicRows(source, { it.id }, Modifier.weight(1f, fill = false)) { track, _ ->
                val checked = track.id in selected
                val toggle = { selected = if (checked) selected - track.id else selected + track.id }
                Row(
                    Modifier.fillMaxWidth().clickable(onClick = toggle).padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    MusicCover(track.cover, track.id, Modifier.size(43.dp))
                    Text(track.title, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (checked) Icon(Icons.Rounded.Check, "已选", tint = musicColors.accent)
                }
            }
            MusicPill(
                "加入分组 · ${selected.size}", Icons.Outlined.Add,
                Modifier.fillMaxWidth(), primary = true, enabled = selected.isNotEmpty(),
            ) {
                controller.edit { assign(shelf, selected.toList(), true) }
                dismiss()
            }
        }
    }
}
