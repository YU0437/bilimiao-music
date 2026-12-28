package cn.a10miaomiao.bilimiao.compose.pages.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.a10miaomiao.bilimiao.comm.network.BiliApiService
import com.a10miaomiao.bilimiao.comm.network.MiaoHttp.Companion.string
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.kodein.di.DI
import org.kodein.di.DIAware

class SearchInputViewModel(
    override val di: DI,
) : ViewModel(), DIAware {

    val historyListFlow = MutableStateFlow(listOf<SuggestInfo>())
    val suggestListFlow = MutableStateFlow(listOf<SuggestInfo>())
    private val historyLock = Mutex()
    private val searchHistoryManager by lazy { createSearchHistoryManager() }

    init {
        updateHistory {}
    }

    // 串行提交，避免快速连续搜索时旧的查询结果覆盖新历史。
    private fun updateHistory(change: suspend SearchHistoryManager.() -> Unit) = viewModelScope.launch {
        historyLock.withLock {
            try {
                historyListFlow.value = withContext(Dispatchers.IO) {
                    searchHistoryManager.change()
                    searchHistoryManager.queryAllHistory().map { SuggestInfo(it, SuggestType.HISTORY, it) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // 本地存储异常时仍可直接搜索。
            }
        }
    }

    private fun getInitSuggestData(
        keyword: String
    ) = mutableListOf<SuggestInfo>().apply {
        if (isNumeric(keyword)) {
            add(
                SuggestInfo(
                    text = "AV$keyword",
                    type = SuggestType.AV,
                    value = keyword,
                )
            )
            add(
                SuggestInfo(
                    text = "SS$keyword",
                    type = SuggestType.SS,
                    value = keyword,
                )
            )
        }
    }

    /** 调用方的 LaunchedEffect 随输入取消，旧请求无法把已过期的联想写到新结果中。 */
    suspend fun loadSuggestData(keyword: String) {
        val query = keyword.trim()
        val local = if (query.isBlank()) emptyList() else getInitSuggestData(query)
        suggestListFlow.value = local
        if (query.isBlank()) return
        delay(180)
        try {
            val remote = withContext(Dispatchers.IO) {
                val json = BiliApiService.searchApi.suggestList(query).awaitCall().string()
                Json.parseToJsonElement(json).jsonObject["result"]?.jsonObject?.get("tag")?.jsonArray
                    ?.mapNotNull { element ->
                        val value = element.jsonObject["value"]?.jsonPrimitive?.content ?: return@mapNotNull null
                        SuggestInfo(value, SuggestType.TEXT, value)
                    }.orEmpty()
            }
            suggestListFlow.value = (local + remote).distinctBy { it.text }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // 离线时保留 AV、SS 号直达选项。
        }
    }

    fun addSearchHistory(text: String) = updateHistory {
        deleteHistory(text)
        insertHistory(text)
    }

    fun deleteSearchHistory(text: String) = updateHistory { deleteHistory(text) }

    fun deleteAllSearchHistory() = updateHistory { deleteAllHistory() }

    private fun isNumeric(s: String): Boolean {
        return s.all { it.isDigit() }
    }

    enum class SuggestType {
        TEXT, // 普通文本
        AV, // 视频ID，AV号跳转
        SS, // 番剧ID，SS号跳转
        HISTORY, // 历史搜索
    }

    data class SuggestInfo(
        val text: String, // 显示文字
        val type: SuggestType,
        val value: String,
    )
}

