package cn.a10miaomiao.bilimiao.compose.pages.music

import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.flow.StateFlow

data class MusicCatalog(
    val library: MusicLibrary = MusicLibrary(),
    val tracks: List<MusicTrack> = emptyList(),
    val ready: Boolean = false,
) {
    fun shelf(id: String) = library.tracksFor(id, tracks)
    fun lastSession() = library.savedQueue?.restore(tracks, library.excluded)
}

data class MusicPlayback(
    val queue: List<MusicTrack> = emptyList(),
    val currentId: String? = null,
    val playing: Boolean = false,
    val loading: Boolean = false,
    val durationMs: Long = 0L,
    val pausedPositionMs: Long = 0L,
    val timerMinutes: Int = 0,
    val error: String? = null,
) {
    val track get() = queue.find { it.id == currentId }
}

interface MusicController {
    val catalog: StateFlow<MusicCatalog>
    val playback: StateFlow<MusicPlayback>
    val exporting: StateFlow<String?>

    fun edit(change: MusicLibrary.() -> MusicLibrary)
    fun play(tracks: List<MusicTrack>, id: String, mode: PlayMode = catalog.value.library.mode)
    fun continueListening()
    fun toggle()
    fun next()
    fun previous()
    fun seek(positionMs: Long)
    fun positionMs(): Long
    fun pendingListeningMs(id: String): Long
    fun mode(mode: PlayMode)
    fun jump(id: String)
    fun enqueue(tracks: List<MusicTrack>, playNext: Boolean = false)
    fun moveInQueue(from: Int, to: Int)
    fun removeFromQueue(ids: Set<String>)
    fun stop()
    fun sleepTimer(minutes: Int)
}

class MusicHost(
    val controller: MusicController,
    val selectCover: (String) -> Unit,
    val export: (MusicTrack) -> Unit,
    val openNotificationSettings: (() -> Unit)? = null,
    val migration: MigrationHost? = null,
)

val LocalMusicHost = staticCompositionLocalOf<MusicHost?> { null }
