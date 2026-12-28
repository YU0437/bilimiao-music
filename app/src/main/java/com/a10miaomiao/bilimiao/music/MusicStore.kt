package com.a10miaomiao.bilimiao.music

import java.io.File
import android.content.Context
import android.util.AtomicFile
import cn.a10miaomiao.bilimiao.compose.common.download.DownloadManagerAndroid
import cn.a10miaomiao.bilimiao.compose.common.download.entry.BiliDownloadEntryAndPathInfo
import cn.a10miaomiao.bilimiao.compose.pages.music.MusicCatalog
import cn.a10miaomiao.bilimiao.compose.pages.music.MusicLibrary
import cn.a10miaomiao.bilimiao.compose.pages.music.MusicTrack
import cn.a10miaomiao.bilimiao.compose.pages.music.musicTrack
import com.a10miaomiao.bilimiao.comm.miao.MiaoJson
import com.a10miaomiao.bilimiao.comm.toast.GlobalToaster
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/** 只在下载清单版本变化时解析路径。播放进度、下载字节数和界面重组都不会扫描文件。 */
internal class MusicStore(
    private val context: Context,
    private val scope: CoroutineScope,
    downloads: DownloadManagerAndroid,
    private val onTracksChanged: (List<MusicTrack>, Set<String>) -> Unit,
) {
    private val state = MutableStateFlow(MusicCatalog())
    val catalog = state.asStateFlow()
    private val file = AtomicFile(File(context.filesDir, "music-library.json"))
    private val writes = Channel<MusicLibrary>(Channel.CONFLATED)
    private var originals = emptyList<MusicTrack>()
    private var loaded = false

    init {
        scope.launch {
            val library = withContext(Dispatchers.IO) {
                runCatching {
                    if (!file.baseFile.exists() && !File("${file.baseFile}.bak").exists()) MusicLibrary()
                    else MiaoJson.fromJson<MusicLibrary>(file.readFully().decodeToString()).migrateLikes()
                }.getOrElse {
                    // 不能解析旧数据时留存一份原件，避免用户第一次编辑把它直接覆盖。
                    runCatching { file.baseFile.copyTo(File(context.filesDir, "music-library.unreadable")) }
                    MusicLibrary()
                }
            }
            state.value = MusicCatalog(library)
            loaded = true
            launch(Dispatchers.IO) {
                var saved = library
                for (next in writes) {
                    runCatching {
                        val bytes = MiaoJson.toJson(next).encodeToByteArray()
                        val stream = file.startWrite()
                        try {
                            stream.write(bytes)
                            file.finishWrite(stream)
                        } catch (e: Exception) {
                            file.failWrite(stream)
                            throw e
                        }
                        // 只清理本应用创建且已从持久化快照移除的图片。
                        val artDir = File(context.filesDir, "music-art")
                        (saved.covers.values - next.covers.values.toSet()).forEach { path ->
                            val old = File(path)
                            if (old.parentFile == artDir) old.delete()
                        }
                        saved = next
                    }.onFailure {
                        withContext(Dispatchers.Main) { GlobalToaster.show("音乐库保存失败，请检查剩余空间") }
                    }
                }
            }
            downloads.downloadListVersion.filter { it > 0 }.collectLatest {
                originals = withContext(Dispatchers.IO) {
                    downloads.downloadList.asSequence()
                        .filter { it.entry.is_completed }
                        .mapNotNull { it.readMusicTrack() }
                        .distinctBy { it.id }
                        .toList()
                }
                publish(state.value.library)
            }
        }
    }

    fun edit(change: MusicLibrary.() -> MusicLibrary) {
        if (!loaded) {
            GlobalToaster.show("正在读取音乐库")
            return
        }
        val old = state.value.library
        val next = old.change()
        if (next == old) return
        // 发布后可能同步切换正在播放的曲目并再次保存。先入队，避免旧进度覆盖新的队列。
        writes.trySend(next)
        if (next.names != old.names || next.covers != old.covers || next.excluded != old.excluded) {
            publish(next)
        } else {
            state.value = state.value.copy(library = next)
        }
    }

    private fun publish(library: MusicLibrary) {
        val tracks = originals.map {
            it.copy(
                title = library.names[it.id] ?: it.title,
                cover = library.covers[it.id] ?: it.cover,
            )
        }
        state.value = MusicCatalog(library, tracks, ready = true)
        onTracksChanged(tracks, library.excluded)
    }
}

/** 旧下载可能用秒的倍率重复换算了单文件的毫秒时长，只在内存中纠正，不改下载文件。 */
internal fun BiliDownloadEntryAndPathInfo.readMusicTrack(): MusicTrack? {
    if (!entry.is_completed) return null
    val source = audioSource()
    val track = musicTrack(source) ?: return null
    if (!File(source).name.startsWith("0.")) return track
    val duration = runCatching {
        val index = File(File(source).parentFile, "index.json")
        if (!index.isFile || index.length() > 2_000_000) return@runCatching null
        val media = MiaoJson.kotlinJson.parseToJsonElement(index.readText()).jsonObject
        media["segment_list"]?.jsonArray?.singleOrNull()?.jsonObject
            ?.get("duration")?.jsonPrimitive?.longOrNull
    }.getOrNull() ?: return track
    return track.copy(durationMs = entry.singleFileDurationMs(duration))
}

/** 优先使用 DASH 独立音轨。老版单文件交给 ExoPlayer，仅选择音频轨。 */
internal fun BiliDownloadEntryAndPathInfo.audioSource(): String {
    val tag = entry.videoDirName
    if (tag.isBlank() || tag in listOf(".", "..") || '/' in tag || '\\' in tag) return ""
    val dir = File(entryDirPath, tag)
    val audio = File(dir, "audio.m4s")
    if (audio.isFile && audio.length() > 0L) return audio.path
    val video = File(dir, "video.m4s")
    if (entry.media_type != 1 && video.isFile && video.length() > 0L) {
        return if (entry.has_dash_audio) "" else video.path
    }
    // 某些视频请求的是 DASH，但实际下发的是普通 MP4，旧版 entry 仍写着 media_type=2。
    return dir.listFiles()?.firstOrNull {
        it.name.startsWith("0.") && it.extension.lowercase() in MEDIA_EXTENSIONS && it.isFile && it.length() > 0L
    }?.path.orEmpty()
}

private val MEDIA_EXTENSIONS = setOf("mp4", "hdmp4", "m4v", "m4a", "flv", "flv720", "webm", "mkv", "m4s", "ts")
