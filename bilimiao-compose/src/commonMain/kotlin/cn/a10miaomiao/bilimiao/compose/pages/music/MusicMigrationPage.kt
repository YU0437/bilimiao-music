package cn.a10miaomiao.bilimiao.compose.pages.music

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.a10miaomiao.bilimiao.compose.base.ComposePage
import cn.a10miaomiao.bilimiao.compose.common.localContentInsets
import cn.a10miaomiao.bilimiao.compose.common.localPageNavigation
import cn.a10miaomiao.bilimiao.compose.common.mypage.PageConfig
import cn.a10miaomiao.bilimiao.compose.common.toPaddingValues
import cn.a10miaomiao.bilimiao.compose.pages.auth.LoginPage
import cn.a10miaomiao.bilimiao.compose.pages.auth.QrCodeLoginPage
import cn.a10miaomiao.bilimiao.compose.pages.download.DownloadListPage
import cn.a10miaomiao.bilimiao.compose.pages.filter.FilterSettingPage
import com.a10miaomiao.bilimiao.comm.store.UserStore
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import org.kodein.di.compose.rememberInstance

enum class OriginalApp { Available, Disabled, NotFound, Unverified }

data class ImportStatus(
    val message: String = "",
    val busy: Boolean = false,
    val readyToCopy: Boolean = false,
    val progress: Float? = null,
)

class MigrationHost(
    val original: OriginalApp,
    val confirmLogin: (String) -> Boolean,
    val status: StateFlow<ImportStatus>,
    val selectFolder: () -> Unit,
    val start: () -> Unit,
    val cancel: () -> Unit,
    val rescan: () -> Unit,
)

@Serializable
object MusicMigrationPage : ComposePage {
    @Composable
    override fun Content() {
        PageConfig(title = "从原版迁移")
        val host = LocalMusicHost.current ?: return
        val migration = host.migration ?: return
        val userStore by rememberInstance<UserStore>()
        val user by userStore.stateFlow.collectAsState()
        val catalog by host.controller.catalog.collectAsState()
        MigrationContent(migration, user.info?.name, catalog.tracks.size)
    }
}

@Composable
internal fun MigrationContent(migration: MigrationHost, account: String?, trackCount: Int) {
    val nav = localPageNavigation()
    val status by migration.status.collectAsState()
    MusicSurface {
        Column(
            Modifier.align(Alignment.TopCenter).padding(localContentInsets().toPaddingValues())
                .widthIn(max = 620.dp).fillMaxSize(),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MusicButton(Icons.AutoMirrored.Rounded.ArrowBack, "返回") { nav.popBackStack() }
                Text("从原版迁移", fontSize = 21.sp, fontWeight = FontWeight.Bold)
            }
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                MigrationCard(
                    if (account == null) Icons.Outlined.AccountCircle else Icons.Outlined.CheckCircle,
                    if (account == null) "登录原来的 B 站账号" else "已登录 · $account",
                ) {
                    if (account == null) {
                        val available = migration.original == OriginalApp.Available
                        MigrationHint(
                            when (migration.original) {
                                OriginalApp.Available -> "可通过原版打开 B 站确认页，或用哔哩哔哩客户端扫码。"
                                OriginalApp.Disabled -> "原版已停用。可先在系统设置中启用原版，也可以直接扫码登录。"
                                OriginalApp.NotFound -> "未发现可用的原版。请使用同一个 B 站账号登录。"
                                OriginalApp.Unverified -> "无法验证原版签名，请用哔哩哔哩客户端扫码或选择其他方式。"
                            } + "登录后可查看云端收藏、历史和稍后再看。"
                        )
                        MusicPill(
                            if (available) "原版授权或扫码登录" else "扫码登录",
                            Icons.Outlined.QrCodeScanner, Modifier.fillMaxWidth(), primary = true,
                        ) { nav.navigate(QrCodeLoginPage()) }
                        TextButton(
                            onClick = { nav.navigate(LoginPage()) },
                            modifier = Modifier.align(Alignment.CenterHorizontally),
                        ) { Text("短信、网页登录或密码登录") }
                    } else {
                        MigrationHint("可在侧边栏查看收藏、历史和稍后再看。本机下载可单独导入。")
                    }
                }
                MigrationCard(Icons.Outlined.FileDownload, "本机下载 · 已收录 $trackCount 首") {
                    MigrationHint("先保留原版。用 USB 连接电脑，运行交付包中的「迁移原版下载」，完成后重新扫描。")
                    if (status.message.isNotEmpty()) {
                        Text(status.message, color = musicColors.accent, fontSize = 14.sp, lineHeight = 21.sp)
                    }
                    when {
                        status.busy -> {
                            val progress = status.progress
                            if (progress == null) LinearProgressIndicator(Modifier.fillMaxWidth())
                            else LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                            TextButton(onClick = migration.cancel) { Text("停止") }
                        }
                        status.readyToCopy -> {
                            MusicPill("开始导入", Icons.Outlined.FileDownload, Modifier.fillMaxWidth(), primary = true) {
                                migration.start()
                            }
                            TextButton(onClick = migration.cancel) { Text("取消") }
                        }
                        else -> {
                            MusicPill("重新扫描", Icons.Outlined.Refresh, Modifier.fillMaxWidth()) { migration.rescan() }
                            MigrationHint("已有可访问的备份？请选择包含原始视频子目录的 download 文件夹。仅复制完整下载，跳过已有内容。")
                            MusicPill("选择下载文件夹", Icons.Outlined.FolderOpen, Modifier.fillMaxWidth()) {
                                migration.selectFolder()
                            }
                            if (trackCount > 0) {
                                TextButton(onClick = { nav.navigate(DownloadListPage()) }) { Text("查看下载列表") }
                            }
                        }
                    }
                }
                MigrationHint("如原版支持导出屏蔽设置，可在此导入备份。其他私有设置与本地搜索记录仍保留在原版中。")
                TextButton(onClick = { nav.navigate(FilterSettingPage()) }) { Text("管理屏蔽备份") }
            }
        }
    }
}

@Composable
private fun MigrationCard(icon: ImageVector, title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().background(musicColors.plate, RoundedCornerShape(24.dp)).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(icon, null, tint = musicColors.accent)
            Text(title, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, lineHeight = 24.sp)
        }
        content()
    }
}

@Composable
private fun MigrationHint(text: String) {
    Text(text, color = musicColors.muted, fontSize = 14.sp, lineHeight = 22.sp)
}
