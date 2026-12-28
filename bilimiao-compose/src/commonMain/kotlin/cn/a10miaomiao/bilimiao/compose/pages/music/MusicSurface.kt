package cn.a10miaomiao.bilimiao.compose.pages.music

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import bilimiao.bilimiao_compose.generated.resources.Res
import bilimiao.bilimiao_compose.generated.resources.music_moon
import cn.a10miaomiao.bilimiao.compose.LocalAppDarkTheme
import coil3.compose.AsyncImage
import com.a10miaomiao.bilimiao.comm.utils.UrlUtil
import org.jetbrains.compose.resources.painterResource
import kotlin.math.abs

@Immutable
internal data class MusicColors(val dark: Boolean) {
    val base = if (dark) Color(0xFF0E1018) else Color(0xFFF6F6FC)
    val ink = if (dark) Color(0xFFF5F5FC) else Color(0xFF191B2A)
    val muted = if (dark) Color(0xFFA5A9BD) else Color(0xFF64677B)
    val accent = if (dark) Color(0xFFC6C5FF) else Color(0xFF5853B0)
    val plate = if (dark) Color(0xFF202230) else Color.White
    val dock = if (dark) Color(0xFF080A11) else Color(0xFFFEFEFF)
    val glass = ink.copy(alpha = if (dark) 0.075f else 0.055f)
    val line = ink.copy(alpha = 0.085f)
    val danger = if (dark) Color(0xFFFFACBD) else Color(0xFFAF314A)
}

internal val LocalMusicColors = staticCompositionLocalOf { MusicColors(false) }
internal val musicColors: MusicColors @Composable get() = LocalMusicColors.current

@Composable
internal fun MusicSurface(
    wallpaper: String? = null,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val dark = LocalAppDarkTheme.current
    val colors = remember(dark) { MusicColors(dark) }
    val scheme = MaterialTheme.colorScheme.copy(
        primary = colors.accent,
        onPrimary = colors.base,
        surface = colors.plate,
        background = colors.base,
        onBackground = colors.ink,
        onSurface = colors.ink,
        onSurfaceVariant = colors.muted,
        surfaceContainerHigh = colors.plate,
        surfaceContainerLow = colors.plate,
        surfaceContainer = colors.plate,
        outline = colors.muted,
        outlineVariant = colors.line,
    )
    MaterialTheme(colorScheme = scheme) {
        CompositionLocalProvider(LocalMusicColors provides colors, LocalContentColor provides colors.ink) {
            Box(
                modifier = modifier.fillMaxSize().drawWithCache {
                    // 两层固定的环境光，避免大尺寸模糊、实时采色或常驻的动画循环。
                    val wash = Brush.radialGradient(
                        listOf(if (dark) Color(0xFF292C4A) else Color(0xFFE0E4FA), colors.base),
                        center = Offset(size.width * .22f, size.height * .36f),
                        radius = size.maxDimension * .61f,
                    )
                    val halo = Brush.radialGradient(
                        listOf(if (dark) Color(0x282F205B) else Color(0x66F3DEEE), Color.Transparent),
                        center = Offset(size.width, size.height * .6f),
                        radius = size.maxDimension * .55f,
                    )
                    onDrawBehind {
                        drawRect(wash)
                        drawRect(halo)
                    }
                }
            ) {
                if (wallpaper != null) {
                    AsyncImage(
                        model = wallpaper,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                        alpha = if (dark) .42f else .35f,
                    )
                }
                content()
            }
        }
    }
}

@Composable
internal fun Modifier.pressScale(): Pair<Modifier, MutableInteractionSource> {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) .93f else 1f, spring(.7f, 520f))
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    } to interaction
}

@Composable
internal fun MusicButton(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    tint: Color = musicColors.ink,
    fill: Color = Color.Transparent,
    size: Dp = 23.dp,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val (scaled, interactions) = modifier.pressScale()
    Box(
        modifier = scaled.size(46.dp).clip(CircleShape).background(fill)
            .clickable(interactions, null, enabled, label, Role.Button, onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, label, Modifier.size(size), tint = if (enabled) tint else tint.copy(alpha = .3f))
    }
}

@Composable
internal fun MusicPill(
    label: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val (scaled, interactions) = modifier.pressScale()
    val tint = (if (primary) musicColors.base else musicColors.ink).copy(alpha = if (enabled) 1f else .42f)
    val largeText = LocalDensity.current.fontScale > 1.25f
    Row(
        modifier = scaled.height(46.dp).clip(CircleShape)
            .background(if (primary) musicColors.ink else musicColors.glass)
            .clickable(interactions, null, enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = if (largeText) 8.dp else 10.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!largeText) Icon(icon, null, Modifier.size(18.dp), tint = tint)
        Text(
            label, color = tint, fontSize = 14.sp, fontWeight = FontWeight.Medium,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 对应 Folia Grid 的双层圆角导航。滑块只做位移，切换时不改变整行尺寸。 */
@Composable
internal fun MusicTabs(
    labels: List<String>,
    selected: Int,
    modifier: Modifier = Modifier,
    onSelect: (Int) -> Unit,
) {
    BoxWithConstraints(modifier.clip(CircleShape).background(musicColors.glass).padding(4.dp)) {
        val tabWidth = maxWidth / labels.size
        val offset by animateDpAsState(tabWidth * selected, spring(.83f, 450f))
        Box(
            Modifier.offset(x = offset).width(tabWidth).height(36.dp)
                .shadow(2.dp, CircleShape).background(Color.White, CircleShape)
        )
        Row(Modifier.fillMaxWidth()) {
            labels.forEachIndexed { i, text ->
                val color by animateColorAsState(if (selected == i) Color(0xFF161725) else musicColors.muted)
                Box(
                    modifier = Modifier.weight(1f).height(36.dp).clip(CircleShape)
                        .clickable(role = Role.Tab) { onSelect(i) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text,
                        color = color,
                        fontWeight = if (selected == i) FontWeight.SemiBold else FontWeight.Medium,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
internal fun MusicCover(
    model: String?,
    seed: String,
    modifier: Modifier = Modifier,
    radius: Dp = 12.dp,
) {
    val shape = RoundedCornerShape(radius)
    Box(modifier.clip(shape).background(musicColors.glass)) {
        val full = Modifier.fillMaxSize()
        if (seed == ALL_MUSIC) {
            Image(painterResource(Res.drawable.music_moon), null, full, contentScale = ContentScale.Crop)
        } else {
            RecordArt(seed, full)
        }
        if (!model.isNullOrBlank()) {
            AsyncImage(
                model = if (model.startsWith("//") || model.startsWith("http:")) UrlUtil.autoHttps(model) else model,
                contentDescription = null,
                modifier = full,
                contentScale = ContentScale.Crop,
            )
        }
        Box(full.border(0.7.dp, Color.White.copy(alpha = .12f), shape))
    }
}

/** 其余封面在没有内容或离线加载失败时显示轻量唱片图案。 */
@Composable
private fun RecordArt(seed: String, modifier: Modifier) {
    val index = when (seed) {
        RANKING_MUSIC -> 0
        RECENT_MUSIC -> 1
        else -> abs(seed.hashCode() % 4)
    }
    val stops = remember(index) {
        when (index) {
            0 -> listOf(Color(0xFFFFDFC6), Color(0xFFEA8DA7), Color(0xFF73417B))
            1 -> listOf(Color(0xFFBCDBFF), Color(0xFF7779D2), Color(0xFF251D58))
            2 -> listOf(Color(0xFFFFC595), Color(0xFFD56458), Color(0xFF431F4B))
            else -> listOf(Color(0xFFFFE3F0), Color(0xFFAEA7EA), Color(0xFF403785))
        }
    }
    Canvas(modifier) {
        drawRect(Brush.linearGradient(stops))
        val d = size.minDimension
        val c = Offset(size.width * if (index % 2 == 0) .34f else .67f, size.height * .58f)
        drawCircle(Brush.sweepGradient(listOf(stops.last(), Color(0xFF151428), stops.last()), c), d * .43f, c)
        if (d > 100f) {
            repeat(12) { drawCircle(Color.White.copy(.095f), d * (.16f + it * .022f), c, style = Stroke(1f)) }
        }
        drawCircle(stops[0], d * .14f, c)
        drawCircle(stops.last(), d * .026f, c)
    }
}
