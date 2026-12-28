package com.a10miaomiao.bilimiao.music

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import cn.a10miaomiao.bilimiao.compose.pages.music.MigrationHost
import cn.a10miaomiao.bilimiao.compose.pages.music.MusicHost
import com.a10miaomiao.bilimiao.comm.toast.GlobalToaster
import java.io.File
import java.nio.ByteBuffer

@Composable
fun rememberMusicHost(music: AndroidMusic, openNotificationSettings: () -> Unit): MusicHost {
    val context = LocalContext.current
    val migration = music.migration
    val original = migration?.original?.collectAsState()?.value
    val folder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null && uri.scheme == "content") migration?.inspect(uri)
    }
    var coverKey by rememberSaveable { mutableStateOf<String?>(null) }
    var exportKey by rememberSaveable { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        val key = coverKey
        coverKey = null
        if (uri != null && key != null) music.saveCover(key, uri)
    }
    val document = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("audio/mp4")
    ) { uri ->
        val key = exportKey
        exportKey = null
        if (uri != null && key != null) music.exportAudio(key, uri)
    }
    return remember(music, picker, document, openNotificationSettings, folder, original, context) {
        MusicHost(
            controller = music,
            openNotificationSettings = openNotificationSettings,
            migration = if (migration == null || original == null) null else MigrationHost(
                original = original,
                confirmLogin = context::openOriginalConfirmation,
                status = migration.status,
                selectFolder = {
                    runCatching { folder.launch(null) }.onFailure { GlobalToaster.show("找不到系统文件夹选择器") }
                },
                start = migration::start,
                cancel = migration::cancel,
                rescan = migration::rescan,
            ),
            selectCover = { key ->
                coverKey = key
                runCatching { picker.launch("image/*") }.onFailure { GlobalToaster.show("未找到图片选择器") }
            },
            export = { track ->
                if (music.exporting.value != null) {
                    GlobalToaster.show("正在导出音频，请稍候")
                } else {
                    exportKey = track.id
                    val name = track.title.map { if (it in "/\\:*?\"<>|" || it.isISOControl()) '_' else it }
                        .joinToString("").take(65).trim().ifBlank { "bilimiao" }
                    runCatching { document.launch("$name.m4a") }.onFailure { GlobalToaster.show("无法打开文件选择器") }
                }
            },
        )
    }
}

/** 私有目录保存一张尺寸受限的副本，重启后不需要访问相册或长期 URI 权限。 */
internal fun importArtwork(context: Context, uri: Uri): String {
    val resolver = context.contentResolver
    val bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
            val size = info.size
            val scale = maxOf(size.width, size.height) / 1440f
            if (scale > 1) {
                decoder.setTargetSize(
                    (size.width / scale).toInt().coerceAtLeast(1),
                    (size.height / scale).toInt().coerceAtLeast(1),
                )
            }
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
    } else {
        val options = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
            inSampleSize = 1
        }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
        require(options.outWidth > 0 && options.outHeight > 0)
        while (maxOf(options.outWidth, options.outHeight) / options.inSampleSize > 1600) {
            options.inSampleSize *= 2
        }
        options.inJustDecodeBounds = false
        requireNotNull(resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) })
    }
    try {
        val dir = File(context.filesDir, "music-art").apply { mkdirs() }
        val file = File.createTempFile("cover-", ".jpg", dir)
        try {
            file.outputStream().buffered().use { check(bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it)) }
            return file.absolutePath
        } catch (e: Exception) {
            file.delete()
            throw e
        }
    } finally {
        bitmap.recycle()
    }
}

/** 只复制压缩后的音频帧。不解码视频、不重编码，也不改动原始 DASH 和合并文件。 */
internal fun extractAudio(context: Context, source: String, output: Uri) {
    require(source.isNotEmpty() && File(source).isFile)
    val file = File.createTempFile("audio-", ".m4a", context.cacheDir)
    try {
        muxAudio(source, file)
        require(file.length() > 0)
        context.contentResolver.openOutputStream(output, "wt").let { stream ->
            requireNotNull(stream).use { dest -> file.inputStream().use { it.copyTo(dest, 128 * 1024) } }
        }
    } finally {
        file.delete()
    }
}

internal fun muxAudio(source: String, file: File) {
    val extractor = MediaExtractor()
    try {
        extractor.setDataSource(source)
        val inputTrack = (0 until extractor.trackCount).firstOrNull {
            extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
        } ?: error("没有音频轨道")
        extractor.selectTrack(inputTrack)
        val format = extractor.getTrackFormat(inputTrack)
        val muxer = MediaMuxer(file.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        try {
            val outputTrack = muxer.addTrack(format)
            muxer.start()
            val info = MediaCodec.BufferInfo()
            val buffer = ByteBuffer.allocateDirect(1024 * 1024)
            val startUs = extractor.sampleTime
            require(startUs >= 0)
            var written = 0
            while (extractor.sampleTrackIndex >= 0) {
                buffer.clear()
                val size = extractor.readSampleData(buffer, 0)
                if (size < 0) break
                val flags = if (extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) {
                    MediaCodec.BUFFER_FLAG_KEY_FRAME
                } else 0
                info.set(0, size, (extractor.sampleTime - startUs).coerceAtLeast(0), flags)
                muxer.writeSampleData(outputTrack, buffer, info)
                written++
                if (!extractor.advance()) break
            }
            check(written > 0)
            muxer.stop()
        } finally {
            muxer.release()
        }
    } finally {
        extractor.release()
    }
}
