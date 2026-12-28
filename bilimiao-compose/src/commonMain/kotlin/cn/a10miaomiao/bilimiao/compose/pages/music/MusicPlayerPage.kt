package cn.a10miaomiao.bilimiao.compose.pages.music

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Leaderboard
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.a10miaomiao.bilimiao.compose.base.ComposePage
import cn.a10miaomiao.bilimiao.compose.common.localContentInsets
import cn.a10miaomiao.bilimiao.compose.common.localPageNavigation
import cn.a10miaomiao.bilimiao.compose.common.mypage.PageConfig
import cn.a10miaomiao.bilimiao.compose.common.toPaddingValues
import com.a10miaomiao.bilimiao.comm.toast.GlobalToaster
import kotlinx.coroutines.delay
import kotlinx.serialization.Serializable
import kotlin.math.abs

@Serializable
object MusicPlayerPage : ComposePage {
    @Composable
    override fun Content() {
        PageConfig(title = "正在播放")
        val host = LocalMusicHost.current ?: return
        val controller = host.controller
        val data by controller.catalog.collectAsState()
        val playback by controller.playback.collectAsState()
        val nav = localPageNavigation()
        val track = playback.track
        var dialog by rememberSaveable { mutableStateOf("") }
        val close = { nav.popBackStack(); Unit }
        LaunchedEffect(track == null) {
            if (track == null) close()
        }
        if (track == null) return
        val insets = localContentInsets()
        MusicSurface(data.library.covers[WALLPAPER]) {
            BoxWithConstraints(Modifier.fillMaxSize().padding(insets.toPaddingValues())) {
                val horizontal = maxWidth > 550.dp && maxWidth > maxHeight
                val compact = maxHeight < 585.dp
                val showCover = maxHeight > 395.dp
                Column(
                    Modifier.align(Alignment.Center).widthIn(max = 940.dp).fillMaxSize().padding(horizontal = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Row(
                        Modifier.fillMaxWidth().height(if (compact) 48.dp else 66.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MusicButton(Icons.Rounded.KeyboardArrowDown, "收起播放器", size = 30.dp, onClick = close)
                        Text("正在播放", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        MusicButton(Icons.Rounded.MoreHoriz, "歌曲选项") { dialog = "more" }
                    }
                    val controls: @Composable () -> Unit = {
                        Transport(controller, data.library, playback, track, compact) { dialog = it }
                    }
                    if (horizontal) {
                        Row(
                            Modifier.fillMaxWidth().weight(1f).padding(bottom = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            PlayingCover(track, controller, playback.playing, Modifier.weight(1f).padding(12.dp), close)
                            Column(Modifier.weight(1.15f).verticalScroll(rememberScrollState())) { controls() }
                        }
                    } else {
                        if (showCover) {
                            PlayingCover(
                                track, controller, playback.playing,
                                Modifier.weight(1f).widthIn(max = 452.dp).padding(if (compact) 5.dp else 16.dp),
                                close,
                            )
                        }
                        Column(
                            Modifier.widthIn(max = 472.dp).weight(1f, fill = false)
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 10.dp, vertical = if (compact) 4.dp else 18.dp)
                        ) { controls() }
                    }
                }
            }
            val dismiss = { dialog = "" }
            when (dialog) {
                "more" -> TrackMenu(track, host, dismiss, onVideo = dismiss)
                "queue" -> QueueSheet(controller, playback, dismiss)
                "mode" -> MusicSheet("播放模式", dismiss) {
                    PlayMode.entries.forEach { mode ->
                        SheetAction(
                            mode.icon, mode.label,
                            end = { if (data.library.mode == mode) Icon(Icons.Rounded.Check, "已选择") },
                        ) {
                            controller.mode(mode)
                            dismiss()
                        }
                    }
                }
                "timer" -> MusicSheet("定时暂停", dismiss) {
                    listOf(10, 15, 30, 45, 60, 90, 0).forEach { minutes ->
                        SheetAction(
                            Icons.Outlined.Bedtime, if (minutes == 0) "关闭定时" else "$minutes 分钟后",
                            end = { if (playback.timerMinutes == minutes) Icon(Icons.Rounded.Check, "已选择") },
                        ) {
                            controller.sleepTimer(minutes)
                            dismiss()
                        }
                    }
                }
            }
        }
    }
}

private val PlayMode.icon: ImageVector
    get() = when (this) {
        PlayMode.Sequence -> Icons.Outlined.PlayCircleOutline
        PlayMode.Loop -> Icons.Rounded.Repeat
        PlayMode.Repeat -> Icons.Rounded.RepeatOne
        PlayMode.Shuffle -> Icons.Rounded.Shuffle
    }

@Composable
private fun PlayingCover(
    track: MusicTrack,
    controller: MusicController,
    playing: Boolean,
    modifier: Modifier,
    close: () -> Unit,
) {
    val scale by animateFloatAsState(if (playing) 1f else .91f, spring(.8f, 270f))
    var displacement by remember { mutableFloatStateOf(0f) }
    var pull by remember { mutableFloatStateOf(0f) }
    val latestClose by rememberUpdatedState(close)
    val offset by animateFloatAsState(displacement, spring(.8f, 550f))
    val down by animateFloatAsState(pull, spring(.82f, 580f))
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        AnimatedContent(
            targetState = track,
            transitionSpec = {
                val queue = controller.playback.value.queue
                val from = queue.indexOfFirst { it.id == initialState.id }
                val to = queue.indexOfFirst { it.id == targetState.id }
                val direction = when {
                    from == to || from < 0 || to < 0 -> 0
                    from == 0 && to == queue.lastIndex && queue.size > 2 -> -1
                    to == 0 && from == queue.lastIndex && queue.size > 2 -> 1
                    to < from -> -1
                    else -> 1
                }
                (slideInHorizontally(tween(290)) { direction * it / 4 } + fadeIn(tween(240))) togetherWith
                    (slideOutHorizontally(tween(240)) { -direction * it / 4 } + fadeOut(tween(210)))
            },
            modifier = Modifier.aspectRatio(1f).graphicsLayer {
                scaleX = scale - (down / size.height.coerceAtLeast(1f)).coerceAtMost(1f) * .22f
                scaleY = scaleX
                translationY = down * .48f
                translationX = offset * .38f
                rotationZ = offset / size.width.coerceAtLeast(1f) * 8f
            }.shadow(18.dp, RoundedCornerShape(21.dp))
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onVerticalDrag = { change, amount ->
                            change.consume()
                            pull = (pull + amount).coerceAtLeast(0f)
                        },
                        onDragCancel = { pull = 0f },
                        onDragEnd = {
                            if (pull > 72.dp.toPx()) latestClose()
                            pull = 0f
                        },
                    )
                }
                .pointerInput(controller) {
                    detectHorizontalDragGestures(
                        onHorizontalDrag = { change, amount ->
                            change.consume()
                            displacement += amount
                        },
                        onDragCancel = { displacement = 0f },
                        onDragEnd = {
                            if (abs(displacement) > size.width * .18f) {
                                if (displacement < 0) controller.next() else controller.previous()
                            }
                            displacement = 0f
                        },
                    )
                },
        ) { current ->
            MusicCover(current.cover, current.id, Modifier.fillMaxSize(), 21.dp)
        }
    }
}

@Composable
private fun Transport(
    controller: MusicController,
    library: MusicLibrary,
    playback: MusicPlayback,
    track: MusicTrack,
    compact: Boolean,
    open: (String) -> Unit,
) {
    val nav = localPageNavigation()
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    track.title,
                    fontWeight = FontWeight.Bold, fontSize = if (compact) 19.sp else 23.sp,
                    lineHeight = 29.sp, maxLines = if (compact) 1 else 2, overflow = TextOverflow.Ellipsis,
                )
                Text(
                    playback.error ?: track.subtitle,
                    color = if (playback.error == null) musicColors.muted else musicColors.danger,
                    maxLines = 1, fontSize = 14.sp, overflow = TextOverflow.Ellipsis,
                )
            }
            MusicButton(Icons.Outlined.Leaderboard, "排行榜") {
                nav.navigate(MusicLibraryPage(RANKING_MUSIC))
            }
        }
        Spacer(Modifier.height(if (compact) 2.dp else 14.dp))
        MusicProgress(controller, playback)
        Spacer(Modifier.height(if (compact) 5.dp else 22.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MusicButton(library.mode.icon, library.mode.label) { open("mode") }
            MusicButton(Icons.Rounded.SkipPrevious, "上一首", size = 34.dp, onClick = controller::previous)
            MusicButton(
                if (playback.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                if (playback.playing) "暂停" else "播放",
                Modifier.size(if (compact) 62.dp else 76.dp),
                tint = musicColors.base, fill = musicColors.ink, size = 39.dp, onClick = controller::toggle,
            )
            MusicButton(Icons.Rounded.SkipNext, "下一首", size = 34.dp, onClick = controller::next)
            MusicButton(Icons.AutoMirrored.Rounded.QueueMusic, "播放队列") { open("queue") }
        }
        Spacer(Modifier.height(if (compact) 4.dp else 22.dp))
        Row(
            Modifier.clip(CircleShape).clickable { open("timer") }.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(Icons.Outlined.Timer, null, Modifier.size(17.dp), tint = musicColors.muted)
            Text(
                if (playback.timerMinutes > 0) "已定时 · ${playback.timerMinutes} 分钟" else "定时暂停",
                color = musicColors.muted, fontSize = 13.sp,
            )
        }
    }
}

/** 进度只在可见控件内读取。窗口停帧时 withFrameNanos 挂起，服务没有进度轮询。 */
@Composable
private fun MusicProgress(controller: MusicController, playback: MusicPlayback, small: Boolean = false) {
    val duration = playback.durationMs
    var position by remember(playback.currentId) { mutableLongStateOf(controller.positionMs()) }
    var drag by remember(playback.currentId) { mutableStateOf<Float?>(null) }
    LaunchedEffect(controller, playback.currentId, playback.playing, playback.pausedPositionMs, duration) {
        do {
            withFrameNanos { position = controller.positionMs() }
            if (playback.playing) delay(if (small) 1000 else 430)
        } while (playback.playing)
    }
    val fraction = drag ?: (position.toFloat() / duration.coerceAtLeast(1L)).coerceIn(0f, 1f)
    fun seek(f: Float) {
        position = (duration * f.coerceIn(0f, 1f)).toLong()
        controller.seek(position)
        drag = null
    }
    val tint = musicColors.ink
    val interactive = if (small || duration <= 0) Modifier else Modifier
        .semantics {
            contentDescription = "播放进度"
            progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f)
            setProgress { seek(it); true }
        }
        .pointerInput(playback.currentId, duration) {
            detectTapGestures { seek(it.x / size.width) }
        }
        .pointerInput(playback.currentId, duration) {
            detectHorizontalDragGestures(
                onDragCancel = { drag = null },
                onDragEnd = { drag?.let(::seek) },
            ) { change, _ ->
                change.consume()
                drag = (change.position.x / size.width).coerceIn(0f, 1f)
            }
        }
    Canvas(Modifier.fillMaxWidth().height(if (small) 10.dp else 33.dp).then(interactive)) {
        val w = if (small) 3.dp.toPx() else 4.dp.toPx()
        val from = Offset(w, center.y)
        val to = Offset((size.width - w).coerceAtLeast(w), center.y)
        val point = Offset(from.x + (to.x - from.x) * fraction, center.y)
        drawLine(tint.copy(.16f), from, to, w, StrokeCap.Round)
        drawLine(tint, from, point, w, StrokeCap.Round)
        if (!small) drawCircle(tint, if (drag == null) 5.dp.toPx() else 8.dp.toPx(), point)
    }
    if (!small) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                musicTime((duration * fraction).toLong()), fontSize = 12.sp,
                fontFamily = FontFamily.Monospace, color = musicColors.muted,
            )
            Text(musicTime(duration), fontSize = 12.sp, fontFamily = FontFamily.Monospace, color = musicColors.muted)
        }
    }
}

@Composable
internal fun MusicDock(controller: MusicController, modifier: Modifier = Modifier, closeDrawer: () -> Unit = {}) {
    val nav = localPageNavigation()
    val playback by controller.playback.collectAsState()
    val track = playback.track ?: return
    val data by controller.catalog.collectAsState()
    var queue by remember { mutableStateOf(false) }
    Row(
        modifier.widthIn(max = 440.dp).fillMaxWidth().height(68.dp)
            .shadow(9.dp, CircleShape).clip(CircleShape).background(musicColors.dock)
            .border(1.dp, musicColors.line, CircleShape).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MusicButton(
            if (playback.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            if (playback.playing) "暂停" else "播放",
            tint = musicColors.base, fill = musicColors.ink, size = 28.dp, onClick = controller::toggle,
        )
        Column(
            Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).clickable {
                closeDrawer()
                nav.navigate(MusicPlayerPage)
            }.padding(horizontal = 12.dp, vertical = 6.dp),
        ) {
            Text(
                track.title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                color = musicColors.ink, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            MusicProgress(controller, playback, small = true)
        }
        val mode = data.library.mode
        MusicButton(mode.icon, mode.label, Modifier.size(42.dp), size = 21.dp) {
            controller.mode(mode.next())
            GlobalToaster.show(mode.next().label)
        }
        MusicButton(Icons.AutoMirrored.Rounded.QueueMusic, "播放队列", Modifier.size(42.dp)) { queue = true }
    }
    if (queue) QueueSheet(controller, playback) { queue = false }
}

@Composable
private fun QueueSheet(controller: MusicController, playback: MusicPlayback, dismiss: () -> Unit) {
    val state = rememberLazyListState(playback.queue.indexOfFirst { it.id == playback.currentId }.coerceAtLeast(0))
    MusicSheet("播放队列 · ${playback.queue.size}", dismiss, scroll = false) {
        MusicRows(
            items = playback.queue, key = { it.id },
            modifier = Modifier.weight(1f, fill = false).heightIn(max = 458.dp),
            state = state, onMove = controller::moveInQueue,
        ) { item, handle ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { controller.jump(item.id) }
                    .padding(start = 10.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MusicCover(item.cover, item.id, Modifier.size(44.dp), 9.dp)
                Text(
                    item.title, modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                    maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 15.sp,
                    fontWeight = if (item.id == playback.currentId) FontWeight.Bold else FontWeight.Normal,
                    color = if (item.id == playback.currentId) musicColors.accent else musicColors.ink,
                )
                MusicButton(Icons.Rounded.Close, "从队列移除", size = 18.dp) {
                    controller.removeFromQueue(setOf(item.id))
                }
                RowHandle(handle)
            }
        }
        TextButton(
            onClick = { dismiss(); controller.stop() },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("停止播放并清空队列", color = musicColors.danger) }
    }
}
