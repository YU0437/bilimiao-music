package cn.a10miaomiao.bilimiao.compose.pages.music

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import cn.a10miaomiao.bilimiao.compose.LocalStartViewState
import cn.a10miaomiao.bilimiao.compose.common.ContentInsets
import cn.a10miaomiao.bilimiao.compose.common.LocalContentInsets
import cn.a10miaomiao.bilimiao.compose.common.constant.PageTabIds
import cn.a10miaomiao.bilimiao.compose.common.emitter.EmitterAction
import cn.a10miaomiao.bilimiao.compose.common.localContentInsets
import cn.a10miaomiao.bilimiao.compose.common.localEmitter
import cn.a10miaomiao.bilimiao.compose.common.localPageNavigation
import cn.a10miaomiao.bilimiao.compose.common.toPaddingValues
import cn.a10miaomiao.bilimiao.compose.pages.download.DownloadListPage
import cn.a10miaomiao.bilimiao.compose.pages.dynamic.DynamicPage
import cn.a10miaomiao.bilimiao.compose.pages.home.content.HomePopularContent
import cn.a10miaomiao.bilimiao.compose.pages.home.content.HomeRecommendContent
import com.a10miaomiao.bilimiao.comm.datastore.SettingConstants
import com.a10miaomiao.bilimiao.comm.store.AppStore
import kotlinx.coroutines.launch
import org.kodein.di.compose.rememberInstance
import kotlin.math.abs

@Composable
internal fun MusicHome() {
    val nav = localPageNavigation()
    val start = LocalStartViewState.current
    val emitter = localEmitter()
    val scope = rememberCoroutineScope()
    val appStore by rememberInstance<AppStore>()
    val app by appStore.stateFlow.collectAsState()
    val settings = app.home
    val host = LocalMusicHost.current
    val data = host?.controller?.catalog?.collectAsState()?.value ?: MusicCatalog()
    val tabs = remember(settings) {
        buildList {
            add(PageTabIds.HomeMusic to "音乐库")
            if (settings.showRecommend) add(PageTabIds.HomeRecommend to "推荐")
            if (settings.showPopular) add(PageTabIds.HomePopular to "热门")
            add("dynamic" to "动态")
        }
    }
    var selected by rememberSaveable(settings.entryView) {
        mutableStateOf(
            when (settings.entryView) {
                SettingConstants.HOME_ENTRY_VIEW_RECOMMEND -> PageTabIds.HomeRecommend
                SettingConstants.HOME_ENTRY_VIEW_POPULAR -> PageTabIds.HomePopular
                else -> PageTabIds.HomeMusic
            }
        )
    }
    val current = tabs.find { it.first == selected }?.first ?: PageTabIds.HomeMusic
    val insets = localContentInsets()
    val saved = rememberSaveableStateHolder()
    val search = { start.openSearchDialog("", 0, true) }
    var artworkKey by rememberSaveable { mutableStateOf<String?>(null) }
    MusicSurface(if (current == PageTabIds.HomeMusic) data.library.covers[WALLPAPER] else null) {
        BoxWithConstraints(Modifier.fillMaxSize().padding(insets.toPaddingValues())) {
            val short = maxHeight < 520.dp
            val wide = maxWidth > 580.dp
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(
                    Modifier.widthIn(max = 900.dp).fillMaxWidth().padding(horizontal = 14.dp)
                        .height(if (short) 50.dp else 66.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    MusicButton(Icons.Rounded.Menu, "打开侧边栏", onClick = start::openDrawer)
                    if (!short || wide) {
                        Text("bilimiao", fontWeight = FontWeight.Bold, fontSize = 23.sp, letterSpacing = (-.8).sp)
                    }
                    if (wide || short) {
                        HomeTabs(Modifier.weight(1f), tabs, current) { tab ->
                            if (tab == "dynamic") nav.navigate(DynamicPage()) else selected = tab
                        }
                    }
                    MusicButton(Icons.Rounded.Search, "搜索 B 站", onClick = search)
                }
                if (!short && !wide) {
                    HomeTabs(Modifier.fillMaxWidth().padding(horizontal = 25.dp), tabs, current) { tab ->
                        when (tab) {
                            "dynamic" -> nav.navigate(DynamicPage())
                            current -> scope.launch { emitter.emit(EmitterAction.DoubleClickTab(tab = tab)) }
                            else -> selected = tab
                        }
                    }
                    Spacer(Modifier.height(9.dp))
                }
                CompositionLocalProvider(LocalContentInsets provides ContentInsets()) {
                    AnimatedContent(
                        targetState = current,
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        transitionSpec = {
                            (fadeIn(tween(230)) + slideInVertically { it / 24 }) togetherWith fadeOut(tween(130))
                        },
                    ) { tab ->
                        saved.SaveableStateProvider(tab) {
                            when (tab) {
                                PageTabIds.HomeRecommend -> HomeRecommendContent()
                                PageTabIds.HomePopular -> HomePopularContent()
                                else -> AlbumShelf(data, host, search, onArt = { artworkKey = it })
                            }
                        }
                    }
                }
            }
        }
        artworkKey?.let { key ->
            if (host != null) ArtworkSheet(host, data.library, key) { artworkKey = null }
        }
    }
}

@Composable
private fun HomeTabs(
    modifier: Modifier,
    tabs: List<Pair<String, String>>,
    current: String,
    select: (String) -> Unit,
) {
    Box(modifier, contentAlignment = Alignment.Center) {
        MusicTabs(
            labels = tabs.map { it.second },
            selected = tabs.indexOfFirst { it.first == current },
            modifier = Modifier.widthIn(max = (tabs.size * 82).dp).fillMaxWidth(),
        ) { select(tabs[it].first) }
    }
}

@Composable
internal fun AlbumShelf(data: MusicCatalog, host: MusicHost?, search: () -> Unit, onArt: (String) -> Unit) {
    val nav = localPageNavigation()
    val scope = rememberCoroutineScope()
    val library = data.library
    val shelves = remember(library.groups, host) {
        if (host == null) listOf(ALL_MUSIC)
        else listOf(RANKING_MUSIC, ALL_MUSIC) + library.groups.map { it.id } + RECENT_MUSIC
    }
    // 分组异步恢复时 Pager 可能在重组前重新计算键，页数和键必须读取同一个快照。
    val currentShelves by rememberUpdatedState(shelves)
    val pager = rememberPagerState(initialPage = shelves.indexOf(ALL_MUSIC)) { currentShelves.size }
    val downloads = { nav.navigate(DownloadListPage()) }
    val groups = { nav.navigate(MusicLibraryPage(manage = true)) }
    val selected = shelves.getOrNull(pager.currentPage) ?: ALL_MUSIC
    val playing = host?.controller?.playback?.collectAsState()?.value?.currentId != null
    val resume = remember(playing, data) { if (playing) null else data.lastSession() }
    fun playShelf(tracks: List<MusicTrack>) {
        if (host == null) return
        val playable = tracks.filter { it.playable }
        if (playable.isEmpty()) return
        val first = if (library.mode == PlayMode.Shuffle) playable.random() else playable.first()
        host.controller.play(playable, first.id)
    }

    fun summary(shelf: String, tracks: List<MusicTrack>) = when {
        host == null -> "查看本地视频"
        !data.ready -> "正在读取下载"
        shelf == RANKING_MUSIC -> "次数排行  ·  时长排行"
        tracks.isEmpty() -> "0 首"
        else -> "${tracks.size} 首  ·  ${musicTime(tracks.sumOf { it.durationMs })}"
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val compact = maxHeight < 430.dp
        val landscape = maxWidth > 550.dp && maxHeight < 460.dp
        val panel: @Composable () -> Unit = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(if (compact) 9.dp else 18.dp),
            ) {
                if (host != null) {
                    Row(
                        Modifier.widthIn(max = 338.dp).fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
                    ) {
                        MusicPill("下载列表", Icons.Outlined.FileDownload, Modifier.weight(1f), onClick = downloads)
                        if (data.ready && data.tracks.isEmpty() && library.groups.isEmpty() && host.migration != null) {
                            MusicPill("从原版迁移", Icons.Outlined.FileUpload, Modifier.weight(1f)) {
                                nav.navigate(MusicMigrationPage)
                            }
                        } else {
                            MusicPill("管理分组", Icons.Outlined.FolderOpen, Modifier.weight(1f), onClick = groups)
                        }
                        MusicButton(Icons.Rounded.Tune, "自定义封面与背景", size = 21.dp, fill = musicColors.glass) {
                            onArt(selected)
                        }
                    }
                }
                if (host != null && playing) {
                    MusicDock(host.controller)
                } else if (host != null && resume != null) {
                    ResumeDock(host.controller, resume)
                } else {
                    MusicPill(
                        "搜索 B 站视频",
                        Icons.Rounded.Search,
                        Modifier.widthIn(max = 340.dp).fillMaxWidth().height(54.dp),
                        primary = true,
                        onClick = search,
                    )
                }
            }
        }
        val carousel: @Composable (Modifier) -> Unit = { modifier ->
            BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
                val fontScale = LocalDensity.current.fontScale
                val imageOnly = library.imageOnly || maxHeight < 339.dp || maxWidth < 291.dp || fontScale > 1.5f
                val showDots = shelves.size > 1 && maxHeight > 190.dp
                val caption = if (imageOnly) 0.dp else (78f + 46f * (fontScale - 1f).coerceAtLeast(0f)).dp
                val showInfo = imageOnly && maxHeight >= 274.dp
                val labelSpace = when {
                    showInfo -> (10f + 52f * fontScale).dp
                    imageOnly -> (25f * fontScale).dp
                    else -> 0.dp
                }
                val extra = if (showDots && !compact) 36.dp else if (showDots) 25.dp else 14.dp
                val width = min(min(maxWidth * .706f, maxHeight - caption - labelSpace - extra), 376.dp)
                    .coerceAtLeast(min(76.dp, maxWidth))
                val padding = (maxWidth - width) / 2
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    HorizontalPager(
                        state = pager,
                        pageSize = PageSize.Fixed(width),
                        contentPadding = PaddingValues(horizontal = padding),
                        pageSpacing = if (compact) 8.dp else 13.dp,
                        key = { index -> currentShelves.getOrNull(index) ?: index },
                        modifier = Modifier.fillMaxWidth().height(width + caption + 14.dp)
                            .then(if (showInfo) Modifier.coverOrbit(width) else Modifier),
                    ) { page ->
                        val shelf = currentShelves.getOrNull(page) ?: return@HorizontalPager
                        val tracks = remember(data, shelf) { data.shelf(shelf) }
                        val open = {
                            if (page != pager.currentPage) scope.launch { pager.animateScrollToPage(page) }
                            else if (host != null) nav.navigate(MusicLibraryPage(shelf))
                            else downloads()
                            Unit
                        }
                        AlbumCard(
                            title = if (host == null) "我的下载" else library.nameOf(shelf),
                            subtitle = summary(shelf, tracks),
                            cover = library.covers[shelf]
                                ?: if (shelf == ALL_MUSIC) null else tracks.firstOrNull()?.cover,
                            shelf = shelf,
                            imageOnly = imageOnly,
                            canPlay = tracks.any { it.playable },
                            modifier = Modifier.graphicsLayer {
                                val distance = (page - pager.currentPage) - pager.currentPageOffsetFraction
                                val progress = abs(distance).coerceIn(0f, 1f)
                                scaleX = 1f - .115f * progress
                                scaleY = scaleX
                                translationX = -size.width * .065f * distance.coerceIn(-1f, 1f)
                                translationY = size.height * .033f * progress
                                rotationY = -distance.coerceIn(-1f, 1f) * 9f
                                cameraDistance = 20f * density
                                alpha = 1f - .44f * progress
                            },
                            onOpen = open,
                            onArt = { if (host != null) onArt(shelf) },
                        ) {
                            if (host == null || tracks.none { it.playable } || page != pager.currentPage) open()
                            else playShelf(tracks)
                        }
                    }
                    if (imageOnly) {
                        val selection = remember(selected, data) { data.shelf(selected) }
                        val title = if (host == null) "我的下载" else library.nameOf(selected)
                        val quickPlay = showInfo && selection.any { it.playable }
                        Box(
                            Modifier.widthIn(max = 440.dp).fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = if (showInfo) 4.dp else 0.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(
                                Modifier.padding(horizontal = if (quickPlay) 48.dp else 0.dp)
                                    .clip(RoundedCornerShape(10.dp)).clickable {
                                        if (host != null) nav.navigate(MusicLibraryPage(selected)) else downloads()
                                    },
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    title, fontSize = if (showInfo) 19.sp else 16.sp,
                                    lineHeight = if (showInfo) 27.sp else 22.sp,
                                    fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                                if (showInfo) {
                                    Text(
                                        summary(selected, selection), color = musicColors.muted, fontSize = 13.sp,
                                        lineHeight = 21.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            if (quickPlay) {
                                MusicButton(
                                    Icons.Rounded.PlayArrow, "播放$title",
                                    Modifier.align(Alignment.CenterEnd), fill = musicColors.glass,
                                ) { playShelf(selection) }
                            }
                        }
                    }
                    if (showDots) {
                        Row(
                            Modifier.padding(top = if (compact) 6.dp else 17.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            val start = (pager.currentPage - 3).coerceIn(0, (shelves.size - 7).coerceAtLeast(0))
                            for (i in start until minOf(shelves.size, start + 7)) {
                                val active = i == pager.currentPage
                                val dot by animateDpAsState(if (active) 19.dp else 5.dp)
                                Box(Modifier.size(dot, 5.dp).background(
                                    musicColors.ink.copy(alpha = if (active) .86f else .21f), CircleShape,
                                ))
                            }
                        }
                    }
                }
            }
        }
        if (landscape) {
            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                carousel(Modifier.weight(1f))
                Box(Modifier.width(332.dp).padding(horizontal = 10.dp), contentAlignment = Alignment.Center) { panel() }
            }
        } else {
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                carousel(Modifier.weight(1f).fillMaxWidth())
                Box(
                    Modifier.widthIn(max = 442.dp).fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = if (compact) 6.dp else 24.dp),
                    contentAlignment = Alignment.Center,
                ) { panel() }
            }
        }
    }
}

@Composable
private fun Modifier.coverOrbit(width: Dp): Modifier {
    val stroke = musicColors.ink.copy(alpha = .08f)
    return drawWithCache {
        val radius = width.toPx() * .54f
        val hairline = .8.dp.toPx()
        onDrawBehind {
            drawLine(stroke, Offset(0f, center.y), Offset(size.width, center.y), hairline)
            drawCircle(stroke, radius, style = Stroke(hairline))
        }
    }
}

@Composable
private fun ResumeDock(controller: MusicController, session: RestoredMusicQueue) {
    val track = session.current
    Row(
        Modifier.widthIn(max = 440.dp).fillMaxWidth().height(68.dp)
            .shadow(9.dp, CircleShape).clip(CircleShape).background(musicColors.dock)
            .border(1.dp, musicColors.line, CircleShape).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MusicButton(
            Icons.Rounded.PlayArrow, "继续收听", tint = musicColors.base, fill = musicColors.ink,
            size = 28.dp, onClick = controller::continueListening,
        )
        Column(
            Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable(onClick = controller::continueListening)
                .padding(horizontal = 12.dp, vertical = 5.dp),
        ) {
            Text(
                track.title, fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(
                "继续收听 · ${musicTime(session.positionMs)}", color = musicColors.muted,
                fontSize = 12.sp, lineHeight = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        MusicButton(Icons.Rounded.Close, "清除续听记录", tint = musicColors.muted, size = 19.dp, onClick = controller::stop)
    }
}

@Composable
private fun AlbumCard(
    title: String,
    subtitle: String,
    cover: String?,
    shelf: String,
    imageOnly: Boolean,
    canPlay: Boolean,
    modifier: Modifier,
    onOpen: () -> Unit,
    onArt: () -> Unit,
    onPlay: () -> Unit,
) {
    val shape = RoundedCornerShape(19.dp)
    val (scaled, interactions) = modifier.pressScale()
    Column(
        modifier = scaled.fillMaxWidth()
            .shadow(9.dp, shape)
            .clip(shape)
            .background(musicColors.plate)
            .border(1.dp, musicColors.line, shape)
            .combinedClickable(
                interactionSource = interactions,
                indication = null,
                onLongClickLabel = "设置封面",
                onLongClick = onArt,
                onClickLabel = "打开$title",
                onClick = onOpen,
            )
            .padding(if (imageOnly) 0.dp else 13.dp),
    ) {
        MusicCover(cover, shelf, Modifier.fillMaxWidth().aspectRatio(1f), if (imageOnly) 19.dp else 11.dp)
        if (!imageOnly) {
            Row(
                Modifier.fillMaxWidth().padding(start = 4.dp, top = 15.dp, bottom = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f).padding(end = 6.dp)) {
                    Text(
                        title, fontWeight = FontWeight.Bold, fontSize = 19.sp, lineHeight = 25.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Text(subtitle, color = musicColors.muted, fontSize = 13.sp, lineHeight = 21.sp, maxLines = 1)
                }
                MusicButton(
                    if (canPlay) Icons.Rounded.PlayArrow else Icons.AutoMirrored.Rounded.ArrowForward,
                    if (canPlay) "播放$title" else "查看$title",
                    fill = musicColors.glass, onClick = onPlay,
                )
            }
        }
    }
}
