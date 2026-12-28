package cn.a10miaomiao.bilimiao.compose

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.Leaderboard
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Subscriptions
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material.icons.outlined.WatchLater
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.a10miaomiao.bilimiao.compose.base.ComposePage
import cn.a10miaomiao.bilimiao.compose.common.localPageNavigation
import cn.a10miaomiao.bilimiao.compose.common.navigation.BilibiliNavigation
import cn.a10miaomiao.bilimiao.compose.components.start.StartPlayerCard
import cn.a10miaomiao.bilimiao.compose.pages.auth.LoginPage
import cn.a10miaomiao.bilimiao.compose.pages.bangumi.BangumiDetailPage
import cn.a10miaomiao.bilimiao.compose.pages.download.DownloadListPage
import cn.a10miaomiao.bilimiao.compose.pages.dynamic.DynamicPage
import cn.a10miaomiao.bilimiao.compose.pages.lyric.LyricPage
import cn.a10miaomiao.bilimiao.compose.pages.message.MessagePage
import cn.a10miaomiao.bilimiao.compose.pages.mine.HistoryPage
import cn.a10miaomiao.bilimiao.compose.pages.mine.MyBangumiPage
import cn.a10miaomiao.bilimiao.compose.pages.mine.MyFollowPage
import cn.a10miaomiao.bilimiao.compose.pages.mine.WatchLaterPage
import cn.a10miaomiao.bilimiao.compose.pages.music.RANKING_MUSIC
import cn.a10miaomiao.bilimiao.compose.pages.music.LocalMusicHost
import cn.a10miaomiao.bilimiao.compose.pages.music.MusicButton
import cn.a10miaomiao.bilimiao.compose.pages.music.MusicDock
import cn.a10miaomiao.bilimiao.compose.pages.music.MusicLibraryPage
import cn.a10miaomiao.bilimiao.compose.pages.music.MusicMigrationPage
import cn.a10miaomiao.bilimiao.compose.pages.music.MusicPlayerPage
import cn.a10miaomiao.bilimiao.compose.pages.music.MusicSurface
import cn.a10miaomiao.bilimiao.compose.pages.music.musicColors
import cn.a10miaomiao.bilimiao.compose.pages.playlist.PlayListPage
import cn.a10miaomiao.bilimiao.compose.pages.search.SearchResultPage
import cn.a10miaomiao.bilimiao.compose.pages.setting.AutoStopTimerPage
import cn.a10miaomiao.bilimiao.compose.pages.setting.SettingPage
import cn.a10miaomiao.bilimiao.compose.pages.user.UserFavouriteDetailPage
import cn.a10miaomiao.bilimiao.compose.pages.user.UserFavouritePage
import cn.a10miaomiao.bilimiao.compose.pages.user.UserSpacePage
import cn.a10miaomiao.bilimiao.compose.pages.video.VideoDetailPage
import cn.a10miaomiao.bilimiao.compose.pages.web.WebPage
import coil3.compose.AsyncImage
import com.a10miaomiao.bilimiao.comm.delegate.player.BasePlayerDelegate
import com.a10miaomiao.bilimiao.comm.store.MessageStore
import com.a10miaomiao.bilimiao.comm.store.PlayerStore
import com.a10miaomiao.bilimiao.comm.store.UserLibraryStore
import com.a10miaomiao.bilimiao.comm.store.UserStore
import com.a10miaomiao.bilimiao.comm.utils.NumberUtil
import org.kodein.di.compose.rememberInstance

@Composable
fun StartViewContent(
    modifier: Modifier = Modifier,
    openSearch: () -> Unit,
    closeDrawer: () -> Unit = {},
) {
    val userStore by rememberInstance<UserStore>()
    val userState by userStore.stateFlow.collectAsState()
    val messageStore by rememberInstance<MessageStore>()
    val messages by messageStore.stateFlow.collectAsState()
    val library by rememberInstance<UserLibraryStore>()
    val shortcuts by library.stateFlow.collectAsState()
    val playerStore by rememberInstance<PlayerStore>()
    val playerState by playerStore.stateFlow.collectAsState()
    val autoStopTimer by playerStore.autoStopTimerFlow.collectAsState()
    val playerDelegate by rememberInstance<BasePlayerDelegate>()
    val pageNavigation = localPageNavigation()
    val host = LocalMusicHost.current
    val music = host?.controller
    val catalog = music?.catalog?.collectAsState()?.value
    val user = userState.info
    val mid = user?.mid?.toString()
    var showScannerDownloadDialog by remember { mutableStateOf(false) }
    var showScannerResultTips by remember { mutableStateOf("") }
    var expanded by rememberSaveable { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { visible = true }
    val reveal by animateFloatAsState(if (visible) 1f else 0f, tween(240))

    fun open(page: ComposePage, login: Boolean = false) {
        pageNavigation.navigate(if (login && user == null) LoginPage() else page)
        closeDrawer()
    }

    fun scan() {
        val launched = pageNavigation.openScanner { result ->
            if (listOf("https://", "http://", "bilimiao:", "bilibili://").any { result.startsWith(it) }) {
                BilibiliNavigation.navigationTo(pageNavigation, result)
                closeDrawer()
            } else showScannerResultTips = result
        }
        if (!launched) showScannerDownloadDialog = true
    }

    MusicSurface(modifier = modifier.clip(RoundedCornerShape(topEnd = 28.dp, bottomEnd = 28.dp))) {
        val header: @Composable (Boolean) -> Unit = { compact ->
            Row(
                Modifier.fillMaxWidth().padding(vertical = if (compact) 2.dp else 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    Modifier.weight(1f).clip(RoundedCornerShape(16.dp))
                        .clickable { open(if (mid != null) UserSpacePage(id = mid) else LoginPage()) }
                        .padding(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (user == null) {
                        Icon(Icons.Outlined.AccountCircle, null, Modifier.size(44.dp), tint = musicColors.muted)
                    } else {
                        AsyncImage(
                            model = user.face, contentDescription = user.name,
                            modifier = Modifier.size(44.dp).clip(CircleShape), contentScale = ContentScale.Crop,
                        )
                    }
                    Column {
                        Text(
                            user?.name ?: "登录 B 站", fontSize = 18.sp, fontWeight = FontWeight.SemiBold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            if (user == null) "bilimiao" else "硬币 ${user.coin}   B 币 ${user.bcoin}",
                            fontSize = 12.sp, color = musicColors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (compact && music?.playback?.collectAsState()?.value?.currentId != null) {
                    MusicButton(Icons.Rounded.Equalizer, "正在播放", tint = musicColors.accent) {
                        open(MusicPlayerPage)
                    }
                }
                Box {
                    MusicButton(Icons.Outlined.Notifications, "消息") { open(MessagePage(), login = true) }
                    val count = messages.totalCount()
                    if (count > 0) {
                        Text(
                            if (count > 99) "99+" else count.toString(),
                            Modifier.align(Alignment.TopEnd).background(musicColors.ink, CircleShape)
                                .padding(horizontal = 5.dp),
                            color = musicColors.base, fontSize = 10.sp,
                        )
                    }
                }
                MusicButton(Icons.Rounded.Close, "关闭侧边栏", onClick = closeDrawer)
            }
            if (user != null) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    AccountCount("动态", user.dynamic) { open(UserSpacePage(id = user.mid.toString())) }
                    AccountCount("关注", user.following) { open(MyFollowPage()) }
                    AccountCount("粉丝", user.follower) {
                        open(WebPage(url = "https://space.bilibili.com/h5/follow?type=fans"))
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().clip(CircleShape).background(musicColors.glass)
                    .clickable(onClick = openSearch).padding(start = 15.dp, end = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                Icon(Icons.Outlined.Search, null, Modifier.size(20.dp), tint = musicColors.muted)
                Text("搜索 B 站", Modifier.weight(1f), color = musicColors.muted, fontSize = 14.sp)
                MusicButton(Icons.Outlined.QrCodeScanner, "扫码", size = 20.dp, onClick = ::scan)
            }
        }
        BoxWithConstraints(
            Modifier.fillMaxSize().padding(WindowInsets.safeDrawing.asPaddingValues())
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            val compact = maxHeight < 470.dp
            Column(Modifier.fillMaxSize()) {
                if (!compact) header(false)
                // 横屏时让账号随列表滚动，将播放栏收为一个入口，避免挤出导航。
                Box(Modifier.weight(1f).fillMaxWidth().graphicsLayer {
                    alpha = .72f + .28f * reveal
                    translationX = -size.width * .055f * (1f - reveal)
                }) {
                    LazyColumn(Modifier.fillMaxSize()) {
                        if (compact) item { header(true) }
                        if (playerState.title.isNotEmpty()) {
                            item {
                                Spacer(Modifier.height(12.dp))
                                StartPlayerCard(
                                    aid = playerState.aid, title = playerState.title, cover = playerState.cover,
                                    autoStopTimer = autoStopTimer,
                                    onClick = {
                                        when (playerState.type) {
                                            "video" -> open(VideoDetailPage(id = playerState.aid))
                                            "bangumi" -> open(
                                                BangumiDetailPage(id = playerState.sid, epId = playerState.epid)
                                            )
                                            else -> closeDrawer()
                                        }
                                    },
                                    onLyricClick = { open(LyricPage()) },
                                    onPlayListClick = { open(PlayListPage()) },
                                    onAutoStopTimerClick = { open(AutoStopTimerPage()) },
                                    onCloseClick = playerDelegate::closePlayer,
                                )
                            }
                        }
                        item {
                            DrawerSection("本地")
                            if (music != null) {
                                DrawerLink(Icons.Outlined.Headphones, "全部音乐") { open(MusicLibraryPage()) }
                                DrawerLink(Icons.Outlined.Leaderboard, "排行榜") {
                                    open(MusicLibraryPage(RANKING_MUSIC))
                                }
                                DrawerLink(
                                    Icons.Outlined.FolderOpen, "我的分组",
                                    count = catalog?.library?.groups?.size,
                                    expanded = expanded == "groups",
                                    expand = if (catalog?.library?.groups.isNullOrEmpty()) null else {
                                        { expanded = if (expanded == "groups") "" else "groups" }
                                    },
                                ) { open(MusicLibraryPage(manage = true)) }
                                DrawerDetails(expanded == "groups") {
                                    catalog?.library?.groups?.take(6)?.forEach { group ->
                                        SubLink(group.name) { open(MusicLibraryPage(group.id)) }
                                    }
                                    if ((catalog?.library?.groups?.size ?: 0) > 6) {
                                        SubLink("查看全部分组") { open(MusicLibraryPage(manage = true)) }
                                    }
                                }
                            }
                            DrawerLink(Icons.Outlined.FileDownload, "下载列表") { open(DownloadListPage()) }
                            if (host?.migration != null) {
                                DrawerLink(Icons.Outlined.FileUpload, "从原版迁移") { open(MusicMigrationPage) }
                            }
                        }
                        item {
                            DrawerSection("哔哩哔哩")
                            DrawerLink(Icons.Outlined.Subscriptions, "动态") { open(DynamicPage()) }
                            DrawerLink(
                                Icons.Outlined.History, "历史记录", expanded = expanded == "history",
                                expand = if (shortcuts.history.isEmpty()) null else {
                                    { expanded = if (expanded == "history") "" else "history" }
                                },
                            ) { open(HistoryPage()) }
                            DrawerDetails(expanded == "history") {
                                shortcuts.history.forEach { item ->
                                    SubLink(item.title) { open(VideoDetailPage(id = item.aid.toString())) }
                                }
                            }
                            DrawerLink(
                                Icons.Outlined.Bookmarks, "我的收藏", expanded = expanded == "favorites",
                                expand = if (mid == null) null else {
                                    { expanded = if (expanded == "favorites") "" else "favorites" }
                                },
                            ) { open(UserFavouritePage(mid.orEmpty()), login = true) }
                            DrawerDetails(expanded == "favorites" && mid != null) {
                                val fav = shortcuts.favourite
                                if (fav.defaultFavId.isNotEmpty()) {
                                    SubLink(fav.defaultFavTitle) {
                                        open(
                                            UserFavouriteDetailPage(id = fav.defaultFavId, title = fav.defaultFavTitle)
                                        )
                                    }
                                }
                                SubLink("我的订阅") { open(UserFavouritePage(mid.orEmpty(), type = "collected")) }
                            }
                            DrawerLink(
                                Icons.Outlined.WatchLater, "稍后再看", expanded = expanded == "later",
                                expand = if (shortcuts.watchLater.isEmpty()) null else {
                                    { expanded = if (expanded == "later") "" else "later" }
                                },
                            ) { open(WatchLaterPage(), login = true) }
                            DrawerDetails(expanded == "later") {
                                shortcuts.watchLater.forEach { item ->
                                    SubLink(item.title) { open(VideoDetailPage(id = item.aid.toString())) }
                                }
                            }
                            DrawerLink(
                                Icons.Outlined.Tv, "追番与追剧", expanded = expanded == "shows",
                                expand = if (mid == null) null else {
                                    { expanded = if (expanded == "shows") "" else "shows" }
                                },
                            ) { open(MyBangumiPage(), login = true) }
                            DrawerDetails(expanded == "shows") {
                                SubLink("我的追番") { open(MyBangumiPage(type = "bangumi")) }
                                SubLink("我的追剧") { open(MyBangumiPage(type = "cinema")) }
                            }
                            Spacer(Modifier.height(12.dp))
                        }
                    }
                }
                if (!compact && music != null) MusicDock(music, Modifier.padding(bottom = 10.dp), closeDrawer)
                HorizontalDivider(color = musicColors.line)
                DrawerLink(Icons.Outlined.Settings, "设置") { open(SettingPage()) }
            }
        }
    }

    if (showScannerDownloadDialog) {
        AlertDialog(
            onDismissRequest = { showScannerDownloadDialog = false },
            title = { Text(text = "未安装扫码插件") },
            text = {
                Text(text = "请前往Github/Gitee下载并安装bilimiao扫码器插件")
            },
            confirmButton = {
                Row() {
                    TextButton(
                        onClick = {
                            BilibiliNavigation.navigationTo(
                                pageNavigation, "https://github.com/10miaomiao/bilimiao_scanner/releases"
                            )
                            showScannerDownloadDialog = false
                        },
                    ) {
                        Text("前往GitHub下载")
                    }
                    TextButton(
                        onClick = {
                            BilibiliNavigation.navigationTo(
                                pageNavigation, "https://gitee.com/10miaomiao/bilimiao_scanner/releases"
                            )
                            showScannerDownloadDialog = false
                        },
                    ) {
                        Text("前往Gitee下载")
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showScannerDownloadDialog = false
                    },
                ) {
                    Text("取消")
                }
            }
        )
    }
    if (showScannerResultTips.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { showScannerResultTips = "" },
            title = { Text(text = "扫码结果") },
            text = {
                Text(text = showScannerResultTips)
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pageNavigation.navigate(
                            SearchResultPage(
                                keyword = showScannerResultTips,
                            )
                        )
                        showScannerResultTips = ""
                        closeDrawer()
                    },
                ) {
                    Text("前往搜索")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showScannerResultTips = ""
                    },
                ) {
                    Text("取消")
                }
            }
        )
    }

}


@Composable
private fun AccountCount(title: String, number: Int, onClick: () -> Unit) {
    Column(
        Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(NumberUtil.converString(number), fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
        Text(title, fontSize = 12.sp, color = musicColors.muted)
    }
}

@Composable
private fun DrawerSection(title: String) {
    Text(
        title, Modifier.padding(start = 14.dp, top = 19.dp, bottom = 6.dp),
        color = musicColors.muted, fontSize = 12.sp, fontWeight = FontWeight.Medium, letterSpacing = 1.sp,
    )
}

@Composable
private fun DrawerLink(
    icon: ImageVector,
    label: String,
    count: Int? = null,
    expanded: Boolean = false,
    expand: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().height(49.dp).clip(RoundedCornerShape(13.dp)).clickable(onClick = onClick)
            .padding(start = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(15.dp),
    ) {
        Icon(icon, null, Modifier.size(21.dp), tint = musicColors.muted)
        Text(label, Modifier.weight(1f), fontSize = 15.sp, fontWeight = FontWeight.Medium)
        if (count != null && count > 0) Text("$count", color = musicColors.muted, fontSize = 13.sp)
        if (expand != null) {
            val rotation by animateFloatAsState(if (expanded) 180f else 0f)
            MusicButton(
                Icons.Rounded.KeyboardArrowDown, if (expanded) "收起$label" else "展开$label",
                Modifier.graphicsLayer { rotationZ = rotation }, tint = musicColors.muted, onClick = expand,
            )
        } else {
            Icon(
                Icons.AutoMirrored.Outlined.KeyboardArrowRight, null,
                Modifier.size(46.dp).padding(14.dp), tint = musicColors.muted.copy(.55f),
            )
        }
    }
}

@Composable
private fun DrawerDetails(expanded: Boolean, content: @Composable () -> Unit) {
    AnimatedVisibility(visible = expanded) {
        Column { content() }
    }
}

@Composable
private fun SubLink(text: String, onClick: () -> Unit) {
    Text(
        text, Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick)
            .padding(start = 50.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
        color = musicColors.muted, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
    )
}
