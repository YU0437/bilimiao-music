package cn.a10miaomiao.bilimiao.compose.pages.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cn.a10miaomiao.bilimiao.compose.base.ComposePage
import cn.a10miaomiao.bilimiao.compose.common.diViewModel
import cn.a10miaomiao.bilimiao.compose.common.mypage.PageConfig
import cn.a10miaomiao.bilimiao.compose.common.platform.AppInfo
import cn.a10miaomiao.bilimiao.compose.common.platform.FileStorage
import cn.a10miaomiao.bilimiao.compose.pages.music.MusicHome
import cn.a10miaomiao.bilimiao.compose.platform.LocalPlatformContext
import com.a10miaomiao.bilimiao.comm.datastore.SettingPreferences
import com.a10miaomiao.bilimiao.comm.datastore.editPreferences
import com.a10miaomiao.bilimiao.comm.datastore.mapPreferences
import com.a10miaomiao.bilimiao.comm.entity.miao.MiaoAdInfo
import com.a10miaomiao.bilimiao.comm.entity.miao.MiaoSettingInfo
import com.a10miaomiao.bilimiao.comm.network.MiaoHttp
import com.a10miaomiao.bilimiao.comm.network.MiaoHttp.Companion.json
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.kodein.di.DI
import org.kodein.di.DIAware
import org.kodein.di.instance
import kotlin.time.Clock

@Serializable
object HomePage : ComposePage {

    @Composable
    override fun Content() {
        val viewModel: HomePageViewModel = diViewModel { HomePageViewModel(it) }
        HomePageContent(viewModel)
    }

}

private class HomePageViewModel(
    override val di: DI,
) : ViewModel(), DIAware {

    private val appInfo by instance<AppInfo>()
    private val fileStorage by instance<FileStorage>()

    val updateDialogState = UpdateDialogState()

    init {
        checkForUpdates()
    }

    private suspend fun getMiaoInitData(version: String): MiaoAdInfo {
        val now = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault())
        val curDate = version + now.year + (now.month.number - 1) + now.day
        val lastDate = fileStorage.readText("miao_init_request_date")
        if (curDate == lastDate) {
            val jsonStr = fileStorage.readText("miaoInit.json")
            if (jsonStr != null) {
                return Json.decodeFromString<MiaoAdInfo>(jsonStr)
            }
        }
        val url = "https://bilimiao.10miaomiao.cn/miao/init?v=$version&aid=${appInfo.appId}"
        val res = MiaoHttp.request(url).awaitCall().json<MiaoAdInfo>()
        val cacheJsonStr = Json.encodeToString(res)
        fileStorage.writeText("miao_init_request_date", curDate)
        fileStorage.writeText("miaoInit.json", cacheJsonStr)
        return res
    }

    private fun checkForUpdates() = viewModelScope.launch(Dispatchers.IO) {
        try {
            val longVersionCode = appInfo.versionCode
            val res = getMiaoInitData(longVersionCode.toString())
            if (res.code == 0) {
                saveSettingList(res.data.settingList)
                withContext(Dispatchers.Main) {
                    val (autoCheckUpdate, ignoreUpdateVersionCode) = SettingPreferences.mapPreferences {
                        Pair(
                            it[SettingPreferences.IsAutoCheckVersion] ?: true,
                            it[SettingPreferences.IgnoreUpdateVersionCode] ?: 0L
                        )
                    }
                    val version = res.data.version
                    if (appInfo.supportsUpstreamUpdates && autoCheckUpdate
                        && version.versionCode > longVersionCode
                        && version.versionCode != ignoreUpdateVersionCode
                    ) {
                        showUpdateDialog(version, longVersionCode)
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun showUpdateDialog(version: MiaoAdInfo.VersionBean, curVersionCode: Long) {
        updateDialogState.show(version, curVersionCode)
    }

    fun setIgnoreUpdateVersion(versionCode: Long) {
        viewModelScope.launch {
            SettingPreferences.editPreferences {
                it[SettingPreferences.IgnoreUpdateVersionCode] = versionCode
            }
        }
    }

    fun saveSettingList(settingList: List<MiaoSettingInfo>) {
        try {
            val jsonStr = Json.encodeToString(settingList)
            fileStorage.writeText("settingList.json", jsonStr)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

}

class UpdateDialogState {
    var isVisible by mutableStateOf(false)
        private set
    var version by mutableStateOf<MiaoAdInfo.VersionBean?>(null)
        private set
    var curVersionCode by mutableStateOf(0L)
        private set
    var isForceUpdate by mutableStateOf(false)
        private set

    fun show(version: MiaoAdInfo.VersionBean, curVersionCode: Long) {
        this.version = version
        this.curVersionCode = curVersionCode
        this.isForceUpdate = curVersionCode < version.miniVersionCode
        this.isVisible = true
    }

    fun dismiss() {
        isVisible = false
    }
}


@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HomePageContent(
    viewModel: HomePageViewModel
) {
    PageConfig(title = "音乐库")
    val platformContext = LocalPlatformContext.current
    MusicHome()

    // Update dialog（对齐 bbmiao：内容可滚动 + 「不再提醒此版本」）
    val updateState = viewModel.updateDialogState
    if (updateState.isVisible && updateState.version != null) {
        val version = updateState.version!!
        AlertDialog(
            onDismissRequest = {
                // 强制更新时不允许通过点击外部/返回键关闭，对齐 bbmiao 的 setCancelable(false)
                if (!updateState.isForceUpdate) {
                    updateState.dismiss()
                }
            },
            title = {
                Text(text = "有新版本：" + version.versionName)
            },
            text = {
                // 对齐 bbmiao 的 setMessage：更新内容可能很长，限制最大高度后允许滚动查看，
                // 避免把底部按钮挤出屏幕；内容为空时不渲染空白块
                if (version.content.isNotBlank()) {
                    val scrollState = rememberScrollState()
                    Text(
                        text = version.content,
                        modifier = Modifier
                            .heightIn(max = 320.dp)
                            .verticalScroll(scrollState),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        platformContext.openUrl(version.url)
                        // 强制更新时不关闭对话框，必须由用户完成更新
                        if (!updateState.isForceUpdate) {
                            updateState.dismiss()
                        }
                    }
                ) {
                    Text(text = "去更新")
                }
            },
            dismissButton = if (updateState.isForceUpdate) null else {
                {
                    // Material3 AlertDialog 没有 neutral 槽位，用 FlowRow 承载
                    // 「不再提醒此版本」+「取消」：窄屏/大字体时自动换行而不溢出。
                    // dismissButton 位于 confirmButton 左侧，视觉顺序为
                    // 「不再提醒此版本、取消、去更新」，与 bbmiao 一致
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TextButton(
                            onClick = {
                                // 对齐 bbmiao：记录被忽略的版本号，后续不再提示该版本
                                viewModel.setIgnoreUpdateVersion(version.versionCode)
                                updateState.dismiss()
                            }
                        ) {
                            Text(text = "不再提醒此版本")
                        }
                        TextButton(
                            onClick = { updateState.dismiss() }
                        ) {
                            Text(text = "取消")
                        }
                    }
                }
            },
        )
    }
}
