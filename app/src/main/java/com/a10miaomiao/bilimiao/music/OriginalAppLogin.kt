package com.a10miaomiao.bilimiao.music

import java.net.URI
import java.net.URLEncoder
import java.security.MessageDigest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import cn.a10miaomiao.bilimiao.compose.pages.music.OriginalApp

internal const val ORIGINAL_PACKAGE = "com.a10miaomiao.bilimiao"

// 只把 B 站本次签发的确认页交给已核验的原版。两边的本地凭据始终由各自的应用保存。
private const val ORIGINAL_CERT = "d30ba38d50a8d2dc9a0ab2c5a6df8409163cc479d300cc64ba0e3857f0ab0ddf"
private val originalDigest = ORIGINAL_CERT.chunked(2).map { it.toInt(16).toByte() }.toByteArray()

@Suppress("DEPRECATION")
internal fun Context.originalApp(): OriginalApp {
    val pm = packageManager
    return try {
        val info = pm.getApplicationInfo(ORIGINAL_PACKAGE, PackageManager.MATCH_DISABLED_COMPONENTS)
        if (!info.enabled) return OriginalApp.Disabled
        val trusted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pm.hasSigningCertificate(ORIGINAL_PACKAGE, originalDigest, PackageManager.CERT_INPUT_SHA256)
        } else {
            pm.getPackageInfo(ORIGINAL_PACKAGE, PackageManager.GET_SIGNATURES).signatures
                ?.singleOrNull()?.let {
                    MessageDigest.getInstance("SHA-256").digest(it.toByteArray()).contentEquals(originalDigest)
                } == true
        }
        if (trusted) OriginalApp.Available else OriginalApp.Unverified
    } catch (_: PackageManager.NameNotFoundException) {
        OriginalApp.NotFound
    } catch (_: SecurityException) {
        OriginalApp.Unverified
    }
}

/** 2.5.1 起 WebPage 改用查询参数，旧版使用路径参数。仅接受官方 HTTPS 登录确认页。 */
internal fun confirmationRoute(url: String, versionCode: Long): String? {
    val uri = runCatching { URI(url) }.getOrNull() ?: return null
    if (uri.scheme != "https" || uri.rawAuthority != "passport.bilibili.com" ||
        !uri.rawPath.startsWith("/h5-app/passport/") || uri.normalize() != uri ||
        uri.rawQuery.isNullOrBlank() || uri.rawFragment != null
    ) return null
    val encoded = URLEncoder.encode(url, "UTF-8").replace("+", "%20")
    return if (versionCode >= 119) "bilimiao://web?url=$encoded" else "bilimiao://web/$encoded"
}

@Suppress("DEPRECATION")
internal fun Context.openOriginalConfirmation(url: String): Boolean {
    if (packageName == ORIGINAL_PACKAGE || originalApp() != OriginalApp.Available) return false
    return runCatching {
        val info = packageManager.getPackageInfo(ORIGINAL_PACKAGE, 0)
        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode else info.versionCode.toLong()
        val route = confirmationRoute(url, code) ?: return false
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(route)).setPackage(ORIGINAL_PACKAGE))
        true
    }.getOrDefault(false)
}
