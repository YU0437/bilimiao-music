package cn.a10miaomiao.bilimiao.compose.pages.search

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.a10miaomiao.bilimiao.compose.LocalStartViewState
import cn.a10miaomiao.bilimiao.compose.base.ComposePage
import cn.a10miaomiao.bilimiao.compose.common.constant.PageTabIds
import cn.a10miaomiao.bilimiao.compose.common.emitter.EmitterAction
import cn.a10miaomiao.bilimiao.compose.common.foundation.combinedTabDoubleClick
import cn.a10miaomiao.bilimiao.compose.common.localContentInsets
import cn.a10miaomiao.bilimiao.compose.common.localEmitter
import cn.a10miaomiao.bilimiao.compose.common.localPageNavigation
import cn.a10miaomiao.bilimiao.compose.common.mypage.LocalPageConfigState
import cn.a10miaomiao.bilimiao.compose.common.mypage.PageConfig
import cn.a10miaomiao.bilimiao.compose.common.toPaddingValues
import cn.a10miaomiao.bilimiao.compose.pages.music.MusicButton
import cn.a10miaomiao.bilimiao.compose.pages.music.MusicSurface
import cn.a10miaomiao.bilimiao.compose.pages.music.MusicTabs
import cn.a10miaomiao.bilimiao.compose.pages.music.musicColors
import cn.a10miaomiao.bilimiao.compose.pages.search.content.SearchAllContent
import cn.a10miaomiao.bilimiao.compose.pages.search.content.SearchByTypeContent
import com.a10miaomiao.bilimiao.comm.mypage.MenuKeys
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable
class SearchResultPage(
    val keyword: String,
) : ComposePage {

    @Composable
    override fun Content() {
        MusicSurface { SearchResultPageContent(keyword) }
    }
}

@Stable
private sealed class SearchResultPageTab(
    val id: String,
    val name: String,
) {

    @Composable
    abstract fun PageContent(keyword: String, isActive: Boolean)

    data object All: SearchResultPageTab(
        id = PageTabIds.SearchAll,
        name = "综合",
    ) {
        @Composable
        override fun PageContent(keyword: String, isActive: Boolean) {
            SearchAllContent(keyword, isActive)
        }
    }

    data object Bangumi : SearchResultPageTab(
        id = PageTabIds.SearchByType[7],
        name = "番剧"
    ) {
        @Composable
        override fun PageContent(keyword: String, isActive: Boolean) {
            SearchByTypeContent(7, keyword, isActive)
        }
    }

    data object Author : SearchResultPageTab(
        id = PageTabIds.SearchByType[2],
        name = "UP主"
    ) {
        @Composable
        override fun PageContent(keyword: String, isActive: Boolean) {
            SearchByTypeContent(2, keyword, isActive)
        }
    }

    data object Movies : SearchResultPageTab(
        id = PageTabIds.SearchByType[8],
        name = "影视"
    ) {
        @Composable
        override fun PageContent(keyword: String, isActive: Boolean) {
            SearchByTypeContent(8, keyword, isActive)
        }
    }


}

private val searchTabs = listOf(
    SearchResultPageTab.All,
    SearchResultPageTab.Bangumi,
    SearchResultPageTab.Author,
    SearchResultPageTab.Movies,
)

@Composable
private fun SearchResultPageContent(keyword: String) {
    PageConfig(title = "搜索")
    val windowInsets = localContentInsets()

    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState(pageCount = { searchTabs.size })
    val emitter = localEmitter()
    val combinedTabClick = combinedTabDoubleClick(
        pagerState = pagerState,
        onDoubleClick = {
            scope.launch {
                emitter.emit(
                    EmitterAction.DoubleClickTab(
                    tab = searchTabs[it].id
                ))
            }
        }
    )

    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.padding(windowInsets.toPaddingValues(bottom = 0.dp)).padding(horizontal = 11.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            ResultHeader(keyword)
            MusicTabs(
                searchTabs.map { it.name }, pagerState.currentPage,
                Modifier.fillMaxWidth().padding(horizontal = 5.dp, vertical = 6.dp),
            ) { combinedTabClick(it) }
        }
        val saveableStateHolder = rememberSaveableStateHolder()
        HorizontalPager(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            state = pagerState,
        ) { index ->
            saveableStateHolder.SaveableStateProvider(index) {
                val isActive = index == pagerState.settledPage
                searchTabs[index].PageContent(keyword, isActive)
            }
        }
    }
}

/** 复用当前分类自己的筛选、排序和搜索条件，保留原菜单的勾选项。 */
@Composable
private fun ResultHeader(keyword: String) {
    val nav = localPageNavigation()
    val start = LocalStartViewState.current
    val config = LocalPageConfigState.current
    val page = config?.collectConfigAsState()?.value
    Row(Modifier.fillMaxWidth().height(58.dp), verticalAlignment = Alignment.CenterVertically) {
        MusicButton(Icons.AutoMirrored.Rounded.ArrowBack, "返回") { nav.popBackStack() }
        Row(
            Modifier.weight(1f).padding(end = 4.dp).height(41.dp)
                .clip(CircleShape).background(musicColors.glass)
                .clickable(onClickLabel = "继续搜索") { start.openSearchDialog(keyword, 0, true) }
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Search, null, Modifier.size(19.dp), tint = musicColors.muted)
            Text(
                keyword, Modifier.padding(start = 8.dp), fontSize = 15.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        if (config != null && page?.search?.keyword == keyword) {
            page.menu?.items?.forEach { item ->
                if (item.key != MenuKeys.sort && item.key != MenuKeys.filter) return@forEach
                val icon = item.iconVector ?: return@forEach
                val child = item.childMenu
                var expanded by remember(item.key, page.id) { mutableStateOf(false) }
                Box {
                    MusicButton(
                        icon, item.title.orEmpty(), Modifier.size(42.dp),
                        tint = if (child?.checkedKey?.rem(10) == 0 || item.title == "筛选") {
                            musicColors.ink
                        } else musicColors.accent,
                    ) {
                        if (child == null) config.onMenuItemClick(item) else expanded = true
                    }
                    if (child != null) DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
                        child.items.forEach { option ->
                            val checked = child.checkedKey == option.key
                            DropdownMenuItem(
                                text = { Text(option.title.orEmpty()) },
                                trailingIcon = { if (checked) Icon(Icons.Rounded.Check, "已选中") },
                                onClick = {
                                    expanded = false
                                    config.onMenuItemClick(option)
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}
