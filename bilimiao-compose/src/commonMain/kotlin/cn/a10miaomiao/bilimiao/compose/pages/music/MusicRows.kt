package cn.a10miaomiao.bilimiao.compose.pages.music

import kotlin.math.roundToInt
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.a10miaomiao.bilimiao.compose.common.HapticFeedbackType
import cn.a10miaomiao.bilimiao.compose.common.rememberHapticFeedback
import kotlinx.coroutines.delay
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

/** 分组栏使用根坐标，跨越列表边界时也能接住曲目。 */
internal class ShelfDrops(val scroll: LazyListState) {
    val bounds = mutableMapOf<String, Rect>()
    var bar = Rect.Zero
    var hovered by mutableStateOf<String?>(null)
}

internal fun Modifier.shelfTarget(id: String, drops: ShelfDrops) =
    onGloballyPositioned { drops.bounds[id] = it.boundsInRoot() }

private class StackDrag(val source: String, start: Offset) {
    // 手指每帧位移只影响浮标的位置，进入另一行时才改变列表高亮。
    var point by mutableStateOf(start)
    var target by mutableStateOf<String?>(null)
}

private fun edgeScroll(at: Float, size: Float, edge: Float): Float = when {
    at < 0f || at > size -> 0f
    at < edge -> (at - edge) * .29f
    at > size - edge -> (at - size + edge) * .29f
    else -> 0f
}

/**
 * 右侧手柄即时排序，抬手后仅提交一次。长按内容区可叠放，拖到近边缘自动滚动。
 * 两种手势独立，叠放不改变原本的曲目顺序。
 */
@Composable
internal fun <T> MusicRows(
    items: List<T>,
    key: (T) -> String,
    modifier: Modifier = Modifier,
    state: LazyListState = rememberLazyListState(),
    onMove: ((Int, Int) -> Unit)? = null,
    onStack: ((String, String) -> Unit)? = null,
    drops: ShelfDrops? = null,
    onDrop: ((String, String) -> Unit)? = null,
    row: @Composable (T, Modifier?) -> Unit,
) {
    val haptics = rememberHapticFeedback()
    var order by remember(items) { mutableStateOf(items) }
    var dragged by remember { mutableStateOf<String?>(null) }
    val latestMove by rememberUpdatedState(onMove)
    val latestDrop by rememberUpdatedState(onDrop)
    val latestStack by rememberUpdatedState(onStack)
    val reorder = rememberReorderableLazyListState(state) { from, to ->
        order = order.move(from.index, to.index)
        haptics.perform(HapticFeedbackType.SEGMENT_FREQUENT_TICK)
    }
    var stack by remember { mutableStateOf<StackDrag?>(null) }
    var root by remember { mutableStateOf(Offset.Zero) }
    fun itemAt(y: Float): String? {
        val layout = state.layoutInfo
        val coordinate = y + layout.viewportStartOffset
        return layout.visibleItemsInfo.firstOrNull {
            coordinate >= it.offset && coordinate < it.offset + it.size
        }?.key as? String
    }

    fun updateTarget(point: Offset) {
        val gesture = stack ?: return
        val viewport = state.layoutInfo.viewportSize
        val target = if (point.x in 0f..viewport.width.toFloat() && point.y in 0f..viewport.height.toFloat()) {
            itemAt(point.y)?.takeUnless { it == gesture.source }
        } else null
        val shelf = drops?.bounds?.entries?.find { it.value.contains(point + root) }?.key
        if (target != gesture.target || shelf != drops?.hovered) {
            haptics.perform(HapticFeedbackType.SEGMENT_FREQUENT_TICK)
        }
        drops?.hovered = shelf
        gesture.point = point
        gesture.target = target
    }

    val edge = with(LocalDensity.current) { 38.dp.toPx() }
    LaunchedEffect(stack, drops, edge) {
        val gesture = stack ?: return@LaunchedEffect
        while (stack === gesture) {
            val point = gesture.point
            val absolute = point + root
            val moved = if (drops != null && drops.bar.contains(absolute)) {
                val amount = edgeScroll(absolute.x - drops.bar.left, drops.bar.width, edge)
                amount != 0f && drops.scroll.scrollBy(amount) != 0f
            } else {
                val amount = edgeScroll(point.y, state.layoutInfo.viewportSize.height.toFloat(), edge)
                amount != 0f && state.scrollBy(amount) != 0f
            }
            delay(24)
            if (moved && stack === gesture) updateTarget(gesture.point)
        }
    }

    val stacking = if (onStack == null) Modifier else Modifier
        .onGloballyPositioned { root = it.positionInRoot() }
        .pointerInput(state, drops) {
            detectDragGesturesAfterLongPress(
                onDragStart = { at ->
                    itemAt(at.y)?.let {
                        if (dragged == null) {
                            stack = StackDrag(it, at)
                            haptics.perform(HapticFeedbackType.LONG_PRESS)
                        }
                    }
                },
                onDrag = { change, _ ->
                    if (stack != null) {
                        change.consume()
                        updateTarget(change.position)
                    }
                },
                onDragCancel = {
                    stack = null
                    drops?.hovered = null
                },
                onDragEnd = {
                    val result = stack
                    val shelf = drops?.hovered
                    stack = null
                    drops?.hovered = null
                    if (result != null) {
                        if (shelf != null) latestDrop?.invoke(result.source, shelf)
                        else result.target?.let { latestStack?.invoke(result.source, it) }
                        haptics.perform(HapticFeedbackType.GESTURE_END)
                    }
                }
            )
        }

    Box(modifier) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().then(stacking),
            state = state,
            contentPadding = PaddingValues(vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            itemsIndexed(order, key = { _, item -> key(item) }) { index, item ->
                val id = key(item)
                ReorderableItem(reorder, key = id) { moving ->
                    val targeted = stack?.target == id
                    val selected = moving || stack?.source == id
                    val background by animateColorAsState(when {
                        targeted -> musicColors.accent.copy(alpha = .21f)
                        selected -> musicColors.plate
                        else -> Color.Transparent
                    })
                    val scale by animateFloatAsState(if (targeted) .965f else 1f, spring(.8f, 520f))
                    val shape = RoundedCornerShape(16.dp)
                    val handle = if (onMove == null) null else Modifier.draggableHandle(
                        onDragStarted = {
                            dragged = id
                            haptics.perform(HapticFeedbackType.LONG_PRESS)
                        },
                        onDragStopped = {
                            val from = items.indexOfFirst { key(it) == dragged }
                            val to = order.indexOfFirst { key(it) == dragged }
                            if (from >= 0 && to >= 0 && from != to) latestMove?.invoke(from, to)
                            dragged = null
                            haptics.perform(HapticFeedbackType.GESTURE_END)
                        }
                    ).semantics {
                        contentDescription = "拖动排序"
                        customActions = buildList {
                            if (index > 0) add(CustomAccessibilityAction("上移") {
                                latestMove?.invoke(index, index - 1)
                                true
                            })
                            if (index < items.lastIndex) add(CustomAccessibilityAction("下移") {
                                latestMove?.invoke(index, index + 1)
                                true
                            })
                        }
                    }
                    Box(
                        Modifier.fillMaxWidth().graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                        }.background(background, shape)
                            .then(if (targeted) Modifier.border(1.dp, musicColors.accent, shape) else Modifier)
                    ) { row(item, handle) }
                }
            }
        }
        stack?.let { drag ->
            val hint = when {
                drops?.hovered != null -> "松手加入分组"
                drops == null -> if (drag.target != null) "松手合并" else "拖到另一分组"
                drag.target != null -> "松手建组"
                else -> "拖到另一首歌或上方分组"
            }
            DragBadge(drag, hint)
        }
    }
}

@Composable
private fun BoxScope.DragBadge(drag: StackDrag, hint: String) {
    Row(
        Modifier.align(Alignment.TopCenter)
            .offset { IntOffset(0, (drag.point.y - 58.dp.toPx()).roundToInt().coerceAtLeast(0)) }
            .background(musicColors.ink, RoundedCornerShape(20.dp)).padding(horizontal = 15.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(Icons.Rounded.Folder, null, Modifier.size(18.dp), tint = musicColors.base)
        Text(hint, color = musicColors.base, fontSize = 13.sp)
    }
}

@Composable
internal fun RowHandle(handle: Modifier?) {
    if (handle != null) {
        Icon(
            Icons.Rounded.DragHandle, null,
            handle.size(44.dp).padding(11.dp), tint = musicColors.muted.copy(alpha = .7f),
        )
    }
}

@Composable
internal fun TrackRow(
    track: MusicTrack,
    handle: Modifier?,
    current: Boolean,
    selected: Boolean = false,
    rank: Int? = null,
    stats: ListeningStats? = null,
    ranking: MusicRanking = MusicRanking.Count,
    onMore: () -> Unit,
    onClick: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 68.dp).clip(RoundedCornerShape(14.dp))
            .background(if (selected || current) musicColors.glass else Color.Transparent)
            .clickable(onClick = onClick).padding(start = 10.dp, top = 7.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (rank != null) {
            Text(
                rank.toString(), Modifier.padding(end = 10.dp).widthIn(min = 22.dp),
                color = if (rank <= 3) musicColors.accent else musicColors.muted,
                fontWeight = FontWeight.Bold, fontSize = 15.sp, textAlign = TextAlign.Center,
            )
        }
        Box(contentAlignment = Alignment.Center) {
            MusicCover(track.cover, track.id, Modifier.size(49.dp), 10.dp)
            if (selected || current) {
                Box(
                    Modifier.size(49.dp).background(Color.Black.copy(.48f), RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.Equalizer,
                        if (selected) "已选择" else "当前曲目",
                        tint = Color.White,
                    )
                }
            }
        }
        Column(Modifier.weight(1f).padding(start = 12.dp, end = 4.dp)) {
            Text(
                track.title,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = if (current) musicColors.accent else musicColors.ink,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            val detail = when {
                stats == null -> "${musicTime(track.durationMs)}  ·  ${track.subtitle}"
                ranking == MusicRanking.Count -> "${stats.count}次 · 累计 ${musicTime(stats.durationMs)}"
                else -> "累计 ${musicTime(stats.durationMs)} · ${stats.count}次"
            }
            Text(
                if (track.playable) detail else "找不到可用音轨",
                color = musicColors.muted, fontSize = 12.sp, lineHeight = 17.sp,
                maxLines = if (stats == null) 1 else 2, overflow = TextOverflow.Ellipsis,
            )
        }
        MusicButton(Icons.Rounded.MoreHoriz, "更多操作 · ${track.title}", tint = musicColors.muted, onClick = onMore)
        RowHandle(handle)
    }
}
