package com.a10miaomiao.bilimiao.music

import java.io.File
import android.content.Context
import android.net.Uri
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionParameters.AudioOffloadPreferences
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import cn.a10miaomiao.bilimiao.compose.common.download.DownloadManagerAndroid
import cn.a10miaomiao.bilimiao.compose.pages.music.MusicController
import cn.a10miaomiao.bilimiao.compose.pages.music.MusicLibrary
import cn.a10miaomiao.bilimiao.compose.pages.music.MusicPlayback
import cn.a10miaomiao.bilimiao.compose.pages.music.MusicTrack
import cn.a10miaomiao.bilimiao.compose.pages.music.PlayMode
import cn.a10miaomiao.bilimiao.compose.pages.music.SavedMusicQueue
import cn.a10miaomiao.bilimiao.compose.pages.music.move
import cn.a10miaomiao.bilimiao.compose.pages.music.shuffledFrom
import com.a10miaomiao.bilimiao.comm.toast.GlobalToaster
import com.a10miaomiao.bilimiao.service.PlaybackService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** 与 MediaSession 同寿命的本地音频播放器。只持有 Application，不保留 Activity 或视频 Surface。 */
@OptIn(UnstableApi::class)
class AndroidMusic private constructor(private val context: Context) : MusicController, Player.Listener {
    companion object {
        private var instance: AndroidMusic? = null

        @Synchronized
        fun get(context: Context): AndroidMusic = instance ?: AndroidMusic(context.applicationContext)
            .also { instance = it }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val downloads = DownloadManagerAndroid(context)
    internal val migration = if (context.packageName == "$ORIGINAL_PACKAGE.music") {
        AndroidMigration(context, scope)
    } else null
    private val store = MusicStore(context, scope, downloads, ::refreshQueue)
    override val catalog = store.catalog
    private val state = MutableStateFlow(MusicPlayback())
    override val playback = state.asStateFlow()
    private val exportState = MutableStateFlow<String?>(null)
    override val exporting = exportState.asStateFlow()
    private var player: ExoPlayer? = null
    private var pendingPlay: Job? = null
    private var timer: Job? = null
    private var queue = emptyList<MusicTrack>()
    private var originalOrder = emptyList<MusicTrack>()
    private val listening = ListeningTracker(SystemClock::elapsedRealtime, ::edit)
    private var checkpointJob: Job? = null
    private var updating = false

    override fun edit(change: MusicLibrary.() -> MusicLibrary) = store.edit(change)

    override fun pendingListeningMs(id: String) = listening.pendingMs(id)

    private fun createPlayer(): ExoPlayer {
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(10_000, 30_000, 350, 1_000)
            .setTargetBufferBytes(2 * 1024 * 1024)
            .build()
        return ExoPlayer.Builder(context)
            .setAudioAttributes(AudioAttributes.DEFAULT, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .setLoadControl(loadControl)
            .build().apply {
                trackSelectionParameters = trackSelectionParameters.buildUpon()
                    .setAudioOffloadPreferences(
                        AudioOffloadPreferences.Builder()
                            .setAudioOffloadMode(AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_ENABLED)
                            .build()
                    )
                    .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true)
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                    .build()
                addListener(this@AndroidMusic)
            }
    }

    private fun MusicTrack.item(): MediaItem {
        val metadata = MediaMetadata.Builder().setTitle(title).setArtist(subtitle)
        // 仅把本地封面交给通知，切歌时不在后台下载远程视频大图。
        if (cover.startsWith("/")) metadata.setArtworkUri(Uri.fromFile(File(cover)))
        return MediaItem.Builder().setMediaId(id).setUri(Uri.fromFile(File(mediaPath)))
            .setMediaMetadata(metadata.build()).build()
    }

    private fun available(tracks: List<MusicTrack>): List<MusicTrack> {
        val data = catalog.value
        val index = data.tracks.associateBy { it.id }
        return tracks.distinctBy { it.id }.mapNotNull { index[it.id] }
            .filter { it.playable && it.id !in data.library.excluded }
    }

    override fun play(tracks: List<MusicTrack>, id: String, mode: PlayMode) = start(tracks, id, mode)

    override fun continueListening() {
        val data = catalog.value
        val last = data.lastSession() ?: return
        val saved = data.library.savedQueue
        val resume = saved?.counted == true && saved.currentId == last.current.id
        start(last.queue, last.current.id, data.library.mode, last.positionMs, last.original, resume)
    }

    private fun start(
        tracks: List<MusicTrack>,
        id: String,
        mode: PlayMode,
        position: Long = 0L,
        restoredOrder: List<MusicTrack>? = null,
        resume: Boolean = false,
    ) {
        pendingPlay?.cancel()
        pendingPlay = scope.launch {
            val service = withTimeoutOrNull(5000) { PlaybackService.active.filterNotNull().first() }
            if (service == null) {
                GlobalToaster.show("播放服务未连接，请重试")
                return@launch
            }
            val playable = available(tracks)
            if (playable.none { it.id == id }) {
                GlobalToaster.show("找不到可用音轨，请检查下载文件")
                return@launch
            }
            val audio = player ?: createPlayer().also { player = it }
            service.useMusic(this@AndroidMusic, audio)
            listening.reset(if (resume) id else null)
            edit { copy(mode = mode) }
            originalOrder = restoredOrder?.let(::available) ?: playable
            queue = if (mode == PlayMode.Shuffle && restoredOrder == null) playable.shuffledFrom(id) else playable
            updating = true
            try {
                audio.repeatMode = mode.repeatMode()
                audio.setMediaItems(queue.map { it.item() }, queue.indexOfFirst { it.id == id }, position)
                audio.prepare()
                audio.play()
            } finally {
                updating = false
                publish()
                saveProgress()
            }
        }
    }

    private fun PlayMode.repeatMode() = when (this) {
        PlayMode.Sequence -> Player.REPEAT_MODE_OFF
        PlayMode.Repeat -> Player.REPEAT_MODE_ONE
        else -> Player.REPEAT_MODE_ALL
    }

    override fun mode(mode: PlayMode) {
        val old = catalog.value.library.mode
        if (old == mode) return
        edit { copy(mode = mode) }
        val audio = player ?: return
        val id = audio.currentMediaItem?.mediaId ?: return
        audio.repeatMode = mode.repeatMode()
        if (mode == PlayMode.Shuffle) replaceQueue(queue.shuffledFrom(id))
        else if (old == PlayMode.Shuffle) replaceQueue(originalOrder)
    }

    override fun toggle() {
        val audio = player ?: return
        if (audio.isPlaying || (audio.playWhenReady && audio.playbackState == Player.STATE_BUFFERING)) {
            audio.pause()
        } else {
            if (audio.playbackState == Player.STATE_ENDED) audio.seekTo(0, 0)
            if (audio.playbackState == Player.STATE_IDLE) audio.prepare()
            audio.play()
        }
    }

    override fun seek(positionMs: Long) {
        player?.seekTo(positionMs.coerceAtLeast(0))
    }

    override fun positionMs() = player?.currentPosition?.coerceAtLeast(0) ?: 0L

    override fun jump(id: String) {
        val index = queue.indexOfFirst { it.id == id }
        val audio = player ?: return
        if (index < 0) return
        listening.reset()
        audio.seekTo(index, 0)
        if (audio.playbackState == Player.STATE_IDLE) audio.prepare()
        audio.play()
        publish()
    }

    override fun next() {
        val index = player?.currentMediaItemIndex ?: return
        if (queue.isNotEmpty()) jump(queue[(index + 1) % queue.size].id)
    }

    override fun previous() {
        val index = player?.currentMediaItemIndex ?: return
        if (queue.isNotEmpty()) jump(queue[(index + queue.size - 1) % queue.size].id)
    }

    override fun enqueue(tracks: List<MusicTrack>, playNext: Boolean) {
        val selection = available(tracks)
        if (selection.isEmpty()) return
        if (queue.isEmpty()) {
            play(selection, selection.first().id)
            return
        }
        val id = player?.currentMediaItem?.mediaId ?: return
        val additions = selection.filterNot { it.id == id }
        val moved = additions.mapTo(hashSetOf()) { it.id }
        fun insert(list: List<MusicTrack>): List<MusicTrack> {
            val result = list.filterNot { it.id in moved }.toMutableList()
            result.addAll(if (playNext) result.indexOfFirst { it.id == id } + 1 else result.size, additions)
            return result
        }
        originalOrder = insert(originalOrder)
        replaceQueue(insert(queue))
    }

    override fun moveInQueue(from: Int, to: Int) {
        if (from !in queue.indices || to !in queue.indices || from == to) return
        queue = queue.move(from, to)
        if (catalog.value.library.mode != PlayMode.Shuffle) originalOrder = queue
        player?.moveMediaItem(from, to)
        publish()
        saveProgress()
    }

    override fun removeFromQueue(ids: Set<String>) {
        originalOrder = originalOrder.filterNot { it.id in ids }
        replaceQueue(queue.filterNot { it.id in ids })
    }

    private fun refreshQueue(tracks: List<MusicTrack>, excluded: Set<String>) {
        if (queue.isEmpty()) return
        val index = tracks.filter { it.playable && it.id !in excluded }.associateBy { it.id }
        originalOrder = originalOrder.mapNotNull { index[it.id] }
        replaceQueue(queue.mapNotNull { index[it.id] })
    }

    /** 只改当前项目的前后两段，整理队列时不重新 prepare 正在听的歌。 */
    private fun replaceQueue(updated: List<MusicTrack>) {
        val audio = player ?: return
        if (queue == updated) return
        if (updated.isEmpty()) {
            stop()
            return
        }
        val oldIndex = audio.currentMediaItemIndex
        val newIndex = updated.indexOfFirst { it.id == audio.currentMediaItem?.mediaId }
        val previous = queue
        queue = updated
        updating = true
        try {
            if (newIndex >= 0) {
                audio.replaceMediaItems(
                    oldIndex + 1, audio.mediaItemCount, updated.drop(newIndex + 1).map { it.item() },
                )
                audio.replaceMediaItems(0, oldIndex, updated.take(newIndex).map { it.item() })
                if (previous.getOrNull(oldIndex) != updated[newIndex]) {
                    audio.replaceMediaItem(newIndex, updated[newIndex].item())
                }
            } else {
                val remaining = updated.mapTo(hashSetOf()) { it.id }
                val next = previous.drop(oldIndex + 1).firstOrNull { it.id in remaining }
                val start = updated.indexOfFirst { it.id == next?.id }.coerceAtLeast(0)
                audio.setMediaItems(updated.map { it.item() }, start, 0)
                audio.prepare()
            }
        } finally {
            updating = false
            publish()
            saveProgress()
        }
    }

    override fun onEvents(player: Player, events: Player.Events) {
        if (updating || player !== this.player) return
        publish()
        if (events.contains(Player.EVENT_MEDIA_ITEM_TRANSITION) ||
            events.contains(Player.EVENT_POSITION_DISCONTINUITY) ||
            events.contains(Player.EVENT_IS_PLAYING_CHANGED) ||
            events.contains(Player.EVENT_PLAY_WHEN_READY_CHANGED) && !player.playWhenReady ||
            events.contains(Player.EVENT_PLAYBACK_STATE_CHANGED) && player.playbackState == Player.STATE_ENDED
        ) saveProgress()
    }

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        if (updating) return
        // 单曲循环和仅有一首的列表循环可能无缝衔接，曲目标识和播放状态都没变。
        if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT || reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
            listening.reset()
        }
        // 新一轮保留已无缝接上的第一首，只重新打乱余下曲目，不会打断正在播放的音频。
        if (reason != Player.MEDIA_ITEM_TRANSITION_REASON_AUTO ||
            player?.currentMediaItemIndex != 0 || queue.size < 3 || catalog.value.library.mode != PlayMode.Shuffle
        ) return
        val first = mediaItem?.mediaId ?: return
        val snapshot = queue
        scope.launch(Dispatchers.Main) {
            if (queue === snapshot && player?.currentMediaItem?.mediaId == first &&
                catalog.value.library.mode == PlayMode.Shuffle
            ) replaceQueue(queue.shuffledFrom(first))
        }
    }

    /** 在状态变化和长时间连续播放时同步保存收听时长与续听进度。 */
    fun saveProgress() {
        val audio = player ?: return
        listening.checkpoint()
        val id = audio.currentMediaItem?.mediaId ?: return
        val saved = if (audio.playbackState == Player.STATE_ENDED) null else SavedMusicQueue(
            ids = queue.map { it.id },
            currentId = id,
            positionMs = positionMs(),
            originalIds = if (queue == originalOrder) emptyList() else originalOrder.map { it.id },
            counted = listening.counted(id),
        )
        edit { copy(savedQueue = saved) }
    }

    private fun publish() {
        val audio = player ?: return
        val id = audio.currentMediaItem?.mediaId
        state.value = state.value.copy(
            queue = queue,
            currentId = id,
            playing = audio.isPlaying,
            loading = audio.playbackState == Player.STATE_BUFFERING,
            durationMs = audio.duration.takeIf { it > 0 }
                ?: queue.getOrNull(audio.currentMediaItemIndex)?.durationMs ?: 0L,
            pausedPositionMs = if (audio.isPlaying) 0L else positionMs(),
            error = if (audio.playerError != null) "音轨读取失败，点播放重试" else null,
        )
        listening.update(id.takeUnless { audio.playbackState == Player.STATE_ENDED }, audio.isPlaying)
        if (!audio.isPlaying) {
            checkpointJob?.cancel()
            checkpointJob = null
        } else if (checkpointJob == null) {
            checkpointJob = scope.launch {
                while (true) {
                    delay(30_000L)
                    saveProgress()
                }
            }
        }
    }

    override fun onPlayerError(error: PlaybackException) {
        skipBrokenTrack("无法播放这条音轨")
    }

    override fun onTracksChanged(tracks: Tracks) {
        if (tracks.groups.isNotEmpty() && !tracks.isTypeSelected(C.TRACK_TYPE_AUDIO)) {
            skipBrokenTrack("该文件没有可播放的音轨")
        }
    }

    private fun skipBrokenTrack(message: String) {
        if (updating) return
        val id = player?.currentMediaItem?.mediaId ?: return
        // 在当前事件分发完毕后再操作播放器，同一条错误不会导致循环重试。
        scope.launch(Dispatchers.Main) {
            if (player?.currentMediaItem?.mediaId != id) return@launch
            GlobalToaster.show(message)
            if (queue.size > 1) {
                removeFromQueue(setOf(id))
                player?.play()
            } else {
                player?.pause()
                state.update { it.copy(error = message) }
            }
        }
    }

    override fun sleepTimer(minutes: Int) {
        timer?.cancel()
        state.update { it.copy(timerMinutes = minutes) }
        if (minutes <= 0) return
        timer = scope.launch {
            delay(minutes * 60_000L)
            player?.pause()
            state.update { it.copy(timerMinutes = 0) }
        }
    }

    override fun stop() {
        edit { copy(savedQueue = null) }
        releasePlayer()
    }

    fun leaveMusic() {
        saveProgress()
        releasePlayer()
    }

    private fun releasePlayer() {
        pendingPlay?.cancel()
        val audio = player ?: return
        timer?.cancel()
        timer = null
        player = null
        audio.removeListener(this)
        audio.stop()
        PlaybackService.instance?.useVideo(this)
        audio.release()
        queue = emptyList()
        originalOrder = emptyList()
        checkpointJob?.cancel()
        checkpointJob = null
        listening.reset()
        state.value = MusicPlayback()
    }

    fun saveCover(key: String, uri: Uri) {
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { importArtwork(context, uri) } }
                .onSuccess { path -> edit { copy(covers = covers + (key to path)) } }
                .onFailure { GlobalToaster.show("无法读取图片，请重新选择") }
        }
    }

    fun exportAudio(id: String, uri: Uri) {
        val track = catalog.value.tracks.find { it.id == id && it.playable }
        if (track == null) {
            GlobalToaster.show("找不到可导出的音轨，请检查下载文件")
            return
        }
        if (!exportState.compareAndSet(null, id)) return
        GlobalToaster.show("正在提取音频…")
        scope.launch {
            try {
                withContext(Dispatchers.IO) { extractAudio(context, track.mediaPath, uri) }
                GlobalToaster.show("音频已保存到所选位置")
            } catch (e: Exception) {
                GlobalToaster.show("导出失败，请检查音轨格式或可用空间")
            } finally {
                exportState.value = null
            }
        }
    }
}
