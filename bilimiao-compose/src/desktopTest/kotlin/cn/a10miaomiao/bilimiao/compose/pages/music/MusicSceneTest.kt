package cn.a10miaomiao.bilimiao.compose.pages.music

import java.io.File
import java.lang.reflect.Proxy
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import cn.a10miaomiao.bilimiao.compose.LocalAppDarkTheme
import cn.a10miaomiao.bilimiao.compose.LocalStartViewState
import cn.a10miaomiao.bilimiao.compose.StartViewContent
import cn.a10miaomiao.bilimiao.compose.StartViewState
import cn.a10miaomiao.bilimiao.compose.common.ContentInsets
import cn.a10miaomiao.bilimiao.compose.common.LocalContentInsets
import cn.a10miaomiao.bilimiao.compose.common.LocalEmitter
import cn.a10miaomiao.bilimiao.compose.common.LocalPageNavigation
import cn.a10miaomiao.bilimiao.compose.common.emitter.SharedFlowEmitter
import cn.a10miaomiao.bilimiao.compose.common.navigation.PageNavigator
import com.a10miaomiao.bilimiao.comm.delegate.player.BasePlayerDelegate
import com.a10miaomiao.bilimiao.comm.store.AppStore
import com.a10miaomiao.bilimiao.comm.store.MessageStore
import com.a10miaomiao.bilimiao.comm.store.PlayListStore
import com.a10miaomiao.bilimiao.comm.store.PlayerStore
import com.a10miaomiao.bilimiao.comm.store.UserLibraryStore
import com.a10miaomiao.bilimiao.comm.store.UserStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import org.kodein.di.DI
import org.kodein.di.bindSingleton
import org.kodein.di.compose.withDI

/** 用真实共享界面和虚构的本地条目离屏渲染，不访问 B 站或用户文件。 */
@OptIn(ExperimentalComposeUiApi::class)
class MusicSceneTest {
    private val di = DI {
        bindSingleton { AppStore(di) }
        bindSingleton { MessageStore(di) }
        bindSingleton { UserStore(di) }
        bindSingleton { UserLibraryStore(di) }
        bindSingleton { PlayerStore(di) }
        bindSingleton { PlayListStore(di) }
        bindSingleton<BasePlayerDelegate> { stub() }
    }

    private val tracks = listOf(
        "海面上的月亮", "午后三点的车站", "旅行中的某一天 · 现场录制与幕后花絮",
        "日落之后", "穿过森林", "留声机", "写给冬天", "晴空",
    ).mapIndexed { i, name ->
        MusicTrack("cid/$i", name, "本地下载", "", 206000L + i * 5900, 0, "", "local", "$i", "", null, null)
    }

    private val data = MusicCatalog(
        MusicLibrary(
            groups = listOf(
                MusicGroup("day", "日间漫游", tracks.take(4).map { it.id }),
                MusicGroup("night", "深夜电台", tracks.takeLast(3).map { it.id }),
            ),
            listening = mapOf(
                tracks[0].id to ListeningStats(12, 1_200_000),
                tracks[1].id to ListeningStats(8, 3_720_000),
                tracks[2].id to ListeningStats(4, 632_000),
                tracks[3].id to ListeningStats(2, 225_000),
            ),
        ),
        tracks,
        ready = true,
    )

    private fun host(playing: Boolean, catalogData: MusicCatalog): MusicHost {
        val catalog = MutableStateFlow(catalogData)
        val playback = MutableStateFlow(
            if (playing) MusicPlayback(tracks, tracks[0].id, playing = true, durationMs = 206000)
            else MusicPlayback()
        )
        val controller = stub<MusicController> { method ->
            when (method) {
                "getCatalog" -> catalog
                "getPlayback" -> playback
                "positionMs" -> 89000L
                "pendingListeningMs" -> 3000L
                else -> error("预览期间意外调用 $method")
            }
        }
        return MusicHost(controller, {}, {})
    }

    private inline fun <reified T> stub(noinline query: (String) -> Any? = { error("不应调用 $it") }): T {
        val type = T::class.java
        return Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { obj, method, arguments ->
            when (method.name) {
                "hashCode" -> System.identityHashCode(obj)
                "equals" -> obj === arguments?.firstOrNull()
                "toString" -> type.name
                else -> query(method.name)
            }
        } as T
    }

    private fun labels(node: SemanticsNode): List<String> = buildList {
        node.config.getOrNull(SemanticsProperties.Text)?.forEach { add(it.text) }
        addAll(node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty())
        node.children.forEach { addAll(labels(it)) }
    }

    private fun click(node: SemanticsNode, label: String): Boolean {
        if (node.children.any { click(it, label) }) return true
        val action = node.config.getOrNull(SemanticsActions.OnClick)?.action ?: return false
        return label in labels(node) && action()
    }

    private fun scene(
        name: String,
        width: Int,
        height: Int,
        dark: Boolean,
        expected: List<String>,
        playing: Boolean = true,
        fontScale: Float = 1f,
        catalog: MusicCatalog = data,
        clickLabel: String? = null,
        beforeFrame: (Int) -> Unit = {},
        content: @Composable () -> Unit,
    ) {
        val host = host(playing, catalog)
        val navigation = stub<PageNavigator>()
        val emitter = SharedFlowEmitter()
        // 预览只需要抽屉状态，隔离视频浮窗的后台恢复，避免读取桌面版真实偏好或取消场景的重组。
        val start = StartViewState(scope = CoroutineScope(Job().apply { cancel() }))
        val scene = ImageComposeScene(
            width = width * 2,
            height = height * 2,
            density = Density(2f, fontScale),
        ) {
            withDI(di = di) {
                CompositionLocalProvider(
                    LocalAppDarkTheme provides dark,
                    LocalStartViewState provides start,
                    LocalContentInsets provides ContentInsets(top = 27.dp, bottom = 15.dp),
                    LocalPageNavigation provides navigation,
                    LocalEmitter provides emitter,
                    LocalMusicHost provides host,
                    content = content,
                )
            }
        }
        try {
            // 推进首个布局帧和入场动画，不依赖系统时钟。
            listOf(0L, 16L, 120L, 480L, 720L).forEachIndexed { index, time ->
                beforeFrame(index)
                if (index == 2 && clickLabel != null) {
                    assertTrue(scene.semanticsOwners.any { click(it.unmergedRootSemanticsNode, clickLabel) })
                }
                Snapshot.sendApplyNotifications()
                scene.render(time * 1_000_000).close()
            }
            scene.render(1_000_000_000L).use { image ->
                val output = File("build/music-previews").apply { mkdirs() }
                requireNotNull(image.encodeToData()).use { File(output, "$name.png").writeBytes(it.bytes) }
            }
            val texts = scene.semanticsOwners.flatMap { labels(it.unmergedRootSemanticsNode) }
            assertFalse(texts.any { "时光姬" in it })
            expected.forEach { assertTrue(it in texts, "$name 缺少 $it，实际为 $texts") }
        } finally {
            scene.close()
        }
    }

    @Test
    fun originalMigration() {
        val state = MutableStateFlow(ImportStatus())
        val migration = MigrationHost(OriginalApp.Available, { false }, state, {}, {}, {}, {})
        scene(
            "migration", 360, 800, false,
            listOf("从原版迁移", "登录原来的 B 站账号", "原版授权或扫码登录", "重新扫描", "选择下载文件夹"),
            playing = false,
        ) {
            MusicSurface { MigrationContent(migration, null, 0) }
        }
        state.value = ImportStatus("可导入 3 条，已有 2 条", readyToCopy = true)
        scene(
            "migration-ready", 320, 600, true, listOf("已登录 · 示例账号", "开始导入", "取消"),
            fontScale = 1.3f,
        ) {
            MusicSurface { MigrationContent(migration, "示例账号", 2) }
        }
        state.value = ImportStatus("正在复制 2 / 3", busy = true, progress = .45f)
        scene("migration-progress", 712, 340, false, listOf("正在复制 2 / 3", "停止")) {
            MusicSurface { MigrationContent(migration, "示例账号", 2) }
        }
    }

    @Test
    fun home() {
        val labels = listOf("打开侧边栏", "搜索 B 站", "音乐库", "全部音乐", "管理分组", "下载列表")
        scene("home", 360, 800, false, labels + "搜索 B 站视频", playing = false) { MusicHome() }
        scene("home-dark", 360, 800, true, labels + "播放队列") { MusicHome() }
        scene("home-small", 320, 600, false, labels, fontScale = 1.22f) { MusicHome() }
        scene("home-wide", 800, 360, true, labels) { MusicHome() }
    }

    @Test
    fun groupsLoadedAfterFirstFrame() {
        val withoutGroups = data.copy(library = data.library.copy(groups = emptyList()))
        val reordered = data.copy(library = data.library.copy(groups = data.library.groups.reversed()))
        val frames = listOf(MusicCatalog(), data, reordered, withoutGroups, data)
        val displayed = mutableStateOf(frames.first())
        scene(
            "home-loaded", 360, 800, false, listOf("全部音乐", "8 首  ·  30:13", "日间漫游", "管理分组"),
            playing = false, beforeFrame = { displayed.value = frames[it] },
        ) {
            MusicSurface { AlbumShelf(displayed.value, LocalMusicHost.current, {}, {}) }
        }
    }

    @Test
    fun emptyAndRestoredLibrary() {
        val empty = MusicCatalog(ready = true)
        scene("home-empty", 360, 800, true, listOf("全部音乐", "搜索 B 站视频"), false, catalog = empty) {
            MusicHome()
        }
        scene("library-empty", 320, 600, false, listOf("搜索 B 站视频", "下载列表"), false, catalog = empty) {
            MusicLibraryPage().Content()
        }
        val saved = SavedMusicQueue(tracks.map { it.id }, tracks[2].id, 85_000)
        scene(
            "home-resume", 360, 800, true, listOf("继续收听", "继续收听 · 01:25"), false,
            catalog = data.copy(library = data.library.copy(savedQueue = saved)),
        ) { MusicHome() }
    }

    @Test
    fun compactLayouts() {
        scene("library-wide", 800, 360, true, listOf("批量选择", "拖动排序", "正在播放")) {
            MusicLibraryPage().Content()
        }
        scene("library-small", 320, 600, false, listOf("排序", "播放队列", "批量选择"), fontScale = 1.35f) {
            MusicLibraryPage().Content()
        }
        scene("drawer-wide", 372, 320, true, listOf("登录 B 站", "搜索 B 站", "设置", "正在播放", "全部音乐")) {
            StartViewContent(openSearch = {})
        }
        scene(
            "home-cover", 360, 800, true, listOf("全部音乐", "播放全部音乐", "8 首  ·  30:13"),
            catalog = data.copy(library = data.library.copy(imageOnly = true)),
        ) { MusicHome() }
    }

    @Test
    fun libraryAndGroups() {
        scene("library", 360, 800, false, listOf("全部音乐", "排序", "批量选择", "拖动排序")) {
            MusicLibraryPage().Content()
        }
        scene("groups", 360, 800, true, listOf("管理分组", "新建分组", "深夜电台")) {
            MusicLibraryPage(manage = true).Content()
        }
        scene("drawer", 314, 760, false, listOf("全部音乐", "我的分组", "下载列表")) {
            StartViewContent(openSearch = {})
        }
    }

    @Test
    fun rankings() {
        val labels = listOf("排行榜", "次数排行", "时长排行")
        scene("rankings", 360, 800, false, labels + listOf("12次 · 累计 20:03", "8次 · 累计 1:02:00")) {
            MusicLibraryPage(RANKING_MUSIC).Content()
        }
        scene(
            "rankings-small", 320, 600, true, labels + "累计 1:02:00 · 8次",
            fontScale = 1.3f, clickLabel = "时长排行",
        ) {
            MusicLibraryPage(RANKING_MUSIC).Content()
        }
        scene("rankings-empty", 360, 800, false, labels + "浏览全部音乐", false, catalog = MusicCatalog(ready = true)) {
            MusicLibraryPage(RANKING_MUSIC).Content()
        }
    }

    @Test
    fun player() {
        val labels = listOf("上一首", "暂停", "下一首", "播放队列", "列表循环", "定时暂停")
        scene("player", 360, 800, false, labels) { MusicPlayerPage.Content() }
        scene("player-small", 320, 600, true, labels, fontScale = 1.22f) { MusicPlayerPage.Content() }
        scene("player-wide", 800, 360, true, labels) { MusicPlayerPage.Content() }
    }
}
