package cn.a10miaomiao.bilimiao.compose.components.start

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.a10miaomiao.bilimiao.compose.LocalAppDarkTheme
import cn.a10miaomiao.bilimiao.compose.base.PageSearchMethod
import cn.a10miaomiao.bilimiao.compose.common.BackHandler
import cn.a10miaomiao.bilimiao.compose.common.diViewModel
import cn.a10miaomiao.bilimiao.compose.common.isCompactWindow
import cn.a10miaomiao.bilimiao.compose.common.localPageNavigation
import cn.a10miaomiao.bilimiao.compose.pages.bangumi.BangumiDetailPage
import cn.a10miaomiao.bilimiao.compose.pages.music.LocalMusicColors
import cn.a10miaomiao.bilimiao.compose.pages.music.MusicButton
import cn.a10miaomiao.bilimiao.compose.pages.music.MusicColors
import cn.a10miaomiao.bilimiao.compose.pages.music.MusicTabs
import cn.a10miaomiao.bilimiao.compose.pages.music.musicColors
import cn.a10miaomiao.bilimiao.compose.pages.search.SearchInputViewModel
import cn.a10miaomiao.bilimiao.compose.pages.search.SearchInputViewModel.SuggestInfo
import cn.a10miaomiao.bilimiao.compose.pages.search.SearchInputViewModel.SuggestType
import cn.a10miaomiao.bilimiao.compose.pages.search.SearchResultPage
import cn.a10miaomiao.bilimiao.compose.pages.video.VideoDetailPage

@Composable
fun SearchInputInline(
    modifier: Modifier = Modifier,
    initKeyword: String,
    initMode: Int,
    pageSearchMethod: PageSearchMethod?,
    onDismissRequest: () -> Unit,
) {
    val compact = isCompactWindow()
    val viewModel = diViewModel { SearchInputViewModel(it) }
    val nav = localPageNavigation()
    val keyboard = LocalSoftwareKeyboardController.current
    val dark = LocalAppDarkTheme.current
    val palette = remember(dark) { MusicColors(dark) }
    var text by remember(initKeyword) {
        mutableStateOf(TextFieldValue(initKeyword, TextRange(0, initKeyword.length)))
    }
    var mode by remember(initMode, pageSearchMethod) {
        mutableStateOf(if (pageSearchMethod == null) 0 else initMode.coerceIn(0, 1))
    }
    val focus = remember { FocusRequester() }
    val history by viewModel.historyListFlow.collectAsState()
    val suggestions by viewModel.suggestListFlow.collectAsState()
    var confirmClear by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }

    fun close() {
        keyboard?.hide()
        onDismissRequest()
    }

    fun search(input: String) {
        val query = input.trim()
        if (query.isEmpty()) return
        viewModel.addSearchHistory(query)
        close()
        if (mode == 0) nav.navigate(SearchResultPage(query)) else pageSearchMethod?.onSearch(query)
    }

    BackHandler { close() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    LaunchedEffect(text.text) {
        if (text.text.isNotBlank()) editing = false
        viewModel.loadSuggestData(text.text)
    }
    LaunchedEffect(history) { if (history.isEmpty()) editing = false }

    CompositionLocalProvider(LocalMusicColors provides palette) {
        Box(
            modifier.fillMaxSize().safeDrawingPadding().padding(12.dp),
            contentAlignment = if (compact) Alignment.BottomCenter else Alignment.TopCenter,
        ) {
            Surface(
                modifier = Modifier.widthIn(max = 490.dp).fillMaxWidth(),
                shape = RoundedCornerShape(28.dp),
                color = palette.plate,
                contentColor = palette.ink,
                shadowElevation = 15.dp,
            ) {
                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    val input: @Composable () -> Unit = {
                        SearchField(text, focus, onChange = { text = it }, submit = ::search, close = ::close)
                    }
                    if (!compact) input()
                    if (pageSearchMethod != null) {
                        MusicTabs(listOf("全站搜索", pageSearchMethod.name), mode, Modifier.fillMaxWidth()) { mode = it }
                    }
                    val showingHistory = text.text.isBlank()
                    val options = if (showingHistory) history else suggestions
                    if (options.isNotEmpty()) {
                        Column(
                            Modifier.weight(1f, fill = false).heightIn(max = 232.dp)
                                .verticalScroll(rememberScrollState()).padding(horizontal = 4.dp).animateContentSize()
                        ) {
                            if (showingHistory) {
                                Row(
                                    Modifier.fillMaxWidth().padding(start = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("搜索历史", color = palette.muted, fontSize = 14.sp)
                                    Spacer(Modifier.weight(1f))
                                    if (editing) TextButton(onClick = { confirmClear = true }) {
                                        Text("清空", color = palette.danger)
                                    }
                                    TextButton(onClick = { editing = !editing }) {
                                        Text(if (editing) "完成" else "编辑", color = palette.accent)
                                    }
                                }
                            }
                            Suggestions(options, editing) { item ->
                                when {
                                    editing -> viewModel.deleteSearchHistory(item.text)
                                    item.type == SuggestType.AV -> {
                                        close()
                                        nav.navigate(VideoDetailPage(id = item.value))
                                    }
                                    item.type == SuggestType.SS -> {
                                        close()
                                        nav.navigate(BangumiDetailPage(id = item.value))
                                    }
                                    else -> search(item.value)
                                }
                            }
                        }
                    }
                    if (compact) input()
                }
            }
        }
    }
    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("清空搜索历史？") },
            text = { Text("这会删除此设备上的全部搜索记录。") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteAllSearchHistory()
                    confirmClear = false
                    editing = false
                }) { Text("清空") }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("取消") } },
        )
    }
}

@Composable
private fun Suggestions(items: List<SuggestInfo>, editing: Boolean, choose: (SuggestInfo) -> Unit) {
    FlowRow(
        Modifier.fillMaxWidth().padding(vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        items.forEach { item ->
            key(item.type, item.value) {
                Row(
                    modifier = Modifier.clip(CircleShape).background(musicColors.glass)
                        .clickable { choose(item) }.padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        item.text, color = musicColors.ink, fontSize = 13.sp, lineHeight = 18.sp,
                        fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    if (editing) Icon(Icons.Rounded.Close, "删除记录", Modifier.size(15.dp), tint = musicColors.muted)
                }
            }
        }
    }
}

@Composable
private fun SearchField(
    text: TextFieldValue,
    focus: FocusRequester,
    onChange: (TextFieldValue) -> Unit,
    submit: (String) -> Unit,
    close: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().clip(CircleShape).background(musicColors.glass)
            .padding(start = 14.dp, end = 5.dp, top = 5.dp, bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Search, null, Modifier.size(21.dp), tint = musicColors.muted)
        BasicTextField(
            value = text,
            onValueChange = onChange,
            modifier = Modifier.weight(1f).padding(horizontal = 9.dp).focusRequester(focus),
            textStyle = TextStyle(color = musicColors.ink, fontSize = 16.sp),
            cursorBrush = SolidColor(musicColors.accent),
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { submit(text.text) }),
            decorationBox = { field ->
                Box(Modifier.heightIn(min = 42.dp), contentAlignment = Alignment.CenterStart) {
                    if (text.text.isEmpty()) {
                        Text("关键词或视频 ID", color = musicColors.muted, fontSize = 15.sp, maxLines = 1)
                    }
                    field()
                }
            },
        )
        if (text.text.isNotEmpty()) {
            MusicButton(Icons.Rounded.Close, "清空", Modifier.size(38.dp), size = 19.dp) {
                onChange(TextFieldValue())
            }
        }
        val blank = text.text.isBlank()
        MusicButton(
            if (blank) Icons.Rounded.Close else Icons.AutoMirrored.Rounded.ArrowForward,
            if (blank) "关闭搜索" else "搜索",
            Modifier.size(43.dp), tint = musicColors.base, fill = musicColors.ink,
        ) { if (blank) close() else submit(text.text) }
    }
}
