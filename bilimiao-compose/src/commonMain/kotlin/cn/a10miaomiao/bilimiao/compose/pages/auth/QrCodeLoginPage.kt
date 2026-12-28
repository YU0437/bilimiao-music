package cn.a10miaomiao.bilimiao.compose.pages.auth

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cn.a10miaomiao.bilimiao.compose.base.ComposePage
import cn.a10miaomiao.bilimiao.compose.common.diViewModel
import cn.a10miaomiao.bilimiao.compose.common.localContentInsets
import cn.a10miaomiao.bilimiao.compose.common.mypage.PageConfig
import cn.a10miaomiao.bilimiao.compose.common.navigation.PageNavigation
import cn.a10miaomiao.bilimiao.compose.pages.music.LocalMusicHost
import cn.a10miaomiao.bilimiao.compose.pages.music.OriginalApp
import com.a10miaomiao.bilimiao.comm.BilimiaoCommCore
import com.a10miaomiao.bilimiao.comm.entity.ResponseData
import com.a10miaomiao.bilimiao.comm.entity.auth.LoginInfo
import com.a10miaomiao.bilimiao.comm.entity.auth.QRLoginInfo
import com.a10miaomiao.bilimiao.comm.entity.user.UserInfo
import com.a10miaomiao.bilimiao.comm.network.ApiHelper
import com.a10miaomiao.bilimiao.comm.network.BiliApiService
import com.a10miaomiao.bilimiao.comm.network.MiaoHttp.Companion.json
import com.a10miaomiao.bilimiao.comm.store.UserStore
import cn.a10miaomiao.bilimiao.compose.common.rememberQrCodePainter
import com.a10miaomiao.bilimiao.comm.toast.GlobalToaster
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import org.kodein.di.DI
import org.kodein.di.DIAware
import org.kodein.di.instance

@Serializable
class QrCodeLoginPage : ComposePage {

    @Composable
    override fun Content() {
        val viewModel: QrCodeLoginPageViewModel = diViewModel { QrCodeLoginPageViewModel(it) }
        QrCodeLoginPageContent(viewModel)
    }

}

private class QrCodeLoginPageViewModel(
    override val di: DI,
) : ViewModel(), DIAware {

    private val pageNavigation by instance<PageNavigation>()
    private val userStore by instance<UserStore>()

    private val loginSessionId = ApiHelper.getUUID()
    private var request: Job? = null

    val loading = MutableStateFlow(false)
    val qrCodeData = MutableStateFlow<String?>(null)
    val error = MutableStateFlow("")
    val isScanned = MutableStateFlow(false)

    fun loadQrImage() {
        // 从原版的确认页返回或旋转屏幕时，保持本次授权有效。
        if (request?.isActive == true) return
        request = viewModelScope.launch(Dispatchers.IO) {
            try {
                loading.value = true
                error.value = ""
                isScanned.value = false
                qrCodeData.value = null
                val response = BiliApiService.authApi.qrCode(loginSessionId)
                    .awaitCall().json<ResponseData<QRLoginInfo>>()
                if (!response.isSuccess) {
                    error.value = response.message.ifBlank { "获取二维码失败" }
                    return@launch
                }
                val qr = response.requireData()
                qrCodeData.value = qr.url
                loading.value = false
                checkQRCode(qr.auth_code)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                error.value = "登录服务暂时不可用，请检查网络后重试"
            } finally {
                loading.value = false
                if (error.value.isNotEmpty()) qrCodeData.value = null
            }
        }
    }

    private suspend fun checkQRCode(authCode: String) {
        while (true) {
            val res = BiliApiService.authApi.checkQrCode(authCode)
                .awaitCall().json<ResponseData<LoginInfo.QrLoginInfo>>()
            currentCoroutineContext().ensureActive()
            when (res.code) {
                86039 -> delay(3000)
                86090 -> {
                    isScanned.value = true
                    delay(2000)
                }
                86038, -3 -> {
                    error.value = "二维码已过期，请刷新"
                    return
                }
                0 -> {
                    val loginInfo = res.requireData().toLoginInfo()
                    BilimiaoCommCore.instance.saveAuthInfo(loginInfo)
                    authInfo()
                    return
                }
                else -> {
                    error.value = res.message.ifBlank { "登录失败，请稍后重试" }
                    return
                }
            }
        }
    }

    private suspend fun authInfo() {
        val res = withContext(Dispatchers.IO) {
            BiliApiService.authApi
                .account()
                .awaitCall()
                .json<ResponseData<UserInfo>>()
        }
        if (res.isSuccess && (res.data?.mid ?: 0L) > 0L) {
            withContext(Dispatchers.Main) {
                userStore.setUserInfo(res.requireData())
                pageNavigation.popBackStack()
            }
        } else {
            error.value = res.message.ifBlank { "账号信息读取失败，请重试" }
        }
    }
}


@Composable
private fun QrCodeLoginPageContent(
    viewModel: QrCodeLoginPageViewModel
) {
    PageConfig(
        title = "二维码登录"
    )
    val windowInsets = localContentInsets()

    val scrollState = rememberScrollState()

    val loading = viewModel.loading.collectAsState().value
    val error = viewModel.error.collectAsState().value
    val qrCodeData = viewModel.qrCodeData.collectAsState().value
    val isScanned = viewModel.isScanned.collectAsState().value
    val migration = LocalMusicHost.current?.migration

    var isFullScreenQrcode by remember {
        mutableStateOf(false)
    }

    LaunchedEffect(viewModel) {
        viewModel.loadQrImage()
    }

    if (
        isFullScreenQrcode
        && !isScanned
        && qrCodeData != null && error.isEmpty()
    ) {
        Image(
            painter = rememberQrCodePainter(qrCodeData),
            contentDescription = "",
            modifier = Modifier
                .fillMaxSize()
                .background(Color.White)
                .padding(20.dp)
                .clickable {
                    isFullScreenQrcode = false
                }
        )
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .verticalScroll(scrollState)
                .padding(horizontal = 10.dp)
        ) {
            Spacer(modifier = Modifier.height(windowInsets.topDp.dp))
            if (migration?.original == OriginalApp.Available && qrCodeData != null && error.isEmpty()) {
                Button(
                    onClick = {
                        if (!migration.confirmLogin(qrCodeData)) {
                            GlobalToaster.show("无法打开原版授权页，请使用哔哩哔哩客户端扫码")
                        }
                    },
                    modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 18.dp),
                ) { Text("去原版确认登录") }
                Text(
                    "请核对 B 站授权页上的账号与设备，确认后返回本应用。",
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
            }
            Text(
                text = "请使用哔哩哔哩客户端扫码登录",
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 28.dp),
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(300.dp)
                    .clickable {
                        isFullScreenQrcode = true
                    },
            ) {
                if (qrCodeData != null) {
                    Image(
                        painter = rememberQrCodePainter(qrCodeData),
                        contentDescription = "",
                        modifier = Modifier
                            .size(240.dp)
                            .align(Alignment.Center)
                            .background(Color.White)
                            .padding(5.dp)
                    )
                    if (isScanned) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.background.copy(alpha = 0.8f))
                        ) {
                            Text(
                                text = "扫描成功\n\n请在扫码端确认登录",
                                textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.onBackground,
                                fontSize = 20.sp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .align(Alignment.Center)
                            )
                        }
                    }
                }
                if (loading) {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .size(48.dp)
                            .align(Alignment.Center),
                        strokeWidth = 3.dp,
                    )
                }
                if (error.isNotBlank()) {
                    Text(
                        text = error,
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.Center),
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.outline,
                    )
                    Button(
                        onClick = {
                            viewModel.loadQrImage()
                        },
                        modifier = Modifier
                            .align(Alignment.BottomCenter),
                    ) {
                        Text(
                            text = "重新加载"
                        )
                    }
                }
            }
        }
    }

}
