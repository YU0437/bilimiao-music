package com.a10miaomiao.bilimiao.service

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.Player
import androidx.media3.common.SimpleBasePlayer
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.a10miaomiao.bilimiao.MainActivity
import com.a10miaomiao.bilimiao.comm.datastore.SettingPreferences
import com.a10miaomiao.bilimiao.comm.datastore.appDataStore
import com.a10miaomiao.bilimiao.comm.delegate.player.PlayerDelegateImpl
import com.a10miaomiao.bilimiao.comm.delegate.player.MediaSessionBridge
import com.a10miaomiao.bilimiao.comm.utils.miaoLogger
import com.a10miaomiao.bilimiao.music.AndroidMusic
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.util.concurrent.CopyOnWriteArraySet

class PlaybackService : MediaSessionService(), MediaSession.Callback, MediaSessionBridge.Connector {

    companion object {
        private val current = MutableStateFlow<PlaybackService?>(null)
        val active = current.asStateFlow()
        val instance get() = current.value
    }

    private var exoPlayer: ExoPlayer? = null

    // 空会话没有解码器、渲染器和播放线程。只在首次实际播放时创建对应的后端。
    @OptIn(UnstableApi::class)
    private class IdlePlayer : SimpleBasePlayer(Looper.getMainLooper()) {
        private val idle = State.Builder().build()
        override fun getState(): State = idle
    }

    private val placeholder: Player by lazy { IdlePlayer() }
    private var mediaSession: MediaSession? = null

    private val serviceJob = SupervisorJob()
    private val serviceScope = CoroutineScope(Dispatchers.Main + serviceJob)

    private var showNotification = true
    private var playerDelegate: PlayerDelegateImpl? = null
    private var music: AndroidMusic? = null
    private var forwardingPlayer: MyForwardingPlayer? = null
    private var sourceStateJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        initializeSessionAndPlayer()
        // 与播放器建立桥接：播放器已存在则立即接管，否则等其创建时回调
        MediaSessionBridge.registerConnector(this)
        current.value = this
        serviceScope.launch {
            initPlayerSetting()
        }
    }

    private suspend fun initPlayerSetting() {
        appDataStore.data.map {
            it[SettingPreferences.PlayerNotification] ?: true
        }.distinctUntilChanged().collect {
            showNotification = it
            if (music == null) restoreVideoSession()
        }
    }

    // 两种播放共用一个 MediaSession。音乐模式直接使用 Media3 的队列、耳机和锁屏控制。
    fun useMusic(owner: AndroidMusic, audio: ExoPlayer) {
        if (playerDelegate?.isOpened() == true) playerDelegate?.closePlayer()
        if (music === owner) return
        music = owner
        forwardingPlayer = null
        mediaSession?.player = audio
        if (exoPlayer != null) {
            // 给视频退出动画留出时间，期间若重新进入视频则不释放。
            serviceScope.launch {
                delay(650)
                val delegate = playerDelegate ?: return@launch
                if (music === owner && !delegate.isOpened()) {
                    exoPlayer = null
                    delegate.releaseIdlePlayer()
                }
            }
        }
    }

    fun useVideo(owner: AndroidMusic) {
        if (music !== owner) return
        music = null
        restoreVideoSession()
    }

    private fun restoreVideoSession() {
        val video = exoPlayer
        if (showNotification && video != null) {
            val wrapped = MyForwardingPlayer(video)
            forwardingPlayer = wrapped
            mediaSession?.player = wrapped
        } else {
            forwardingPlayer = null
            mediaSession?.player = placeholder
        }
    }

    private fun initializeSessionAndPlayer() {
        val intent = Intent(this, MainActivity::class.java)
        val pIntent: PendingIntent = PendingIntent.getActivity(
            this,
            1,
            intent,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            } else {
                PendingIntent.FLAG_UPDATE_CURRENT
            }
        )
        mediaSession = MediaSession.Builder(this, placeholder)
            .setCallback(this)
            .setSessionActivity(pIntent)
            .build()
    }

    /**
     * 接管播放器（[MediaSessionBridge.Connector] 回调）
     *
     * 播放器实例由 PlayerDelegateImpl 创建并持有，服务只把它交给 MediaSession，
     * 由 media3 在播放时自动生成通知栏播放器控制器。重复接管同一实例是幂等的。
     */
    override fun attachPlayer(player: ExoPlayer) {
        exoPlayer = player
        if (music == null) restoreVideoSession()
    }

    fun detachPlayerDelegate(delegate: PlayerDelegateImpl) {
        if (playerDelegate !== delegate) return
        sourceStateJob?.cancel()
        sourceStateJob = null
        playerDelegate = null
    }

    fun setPlayerDelegate(delegate: PlayerDelegateImpl) {
        if (playerDelegate === delegate) {
            forwardingPlayer?.notifyAvailableCommandsChanged()
            return
        }
        playerDelegate = delegate
        sourceStateJob?.cancel()
        sourceStateJob = serviceScope.launch {
            delegate.sourceState.collect {
                forwardingPlayer?.notifyAvailableCommandsChanged()
            }
        }
        forwardingPlayer?.notifyAvailableCommandsChanged()
    }

    // 用户从最近任务划走应用时，正在播放的音频继续运行。
    override fun onTaskRemoved(rootIntent: Intent?) {
        val activePlayer = mediaSession?.player ?: return
        if (!activePlayer.playWhenReady || activePlayer.mediaItemCount == 0 ||
            activePlayer.playbackState == Player.STATE_ENDED
        ) stopSelf()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onDestroy() {
        sourceStateJob?.cancel()
        sourceStateJob = null
        serviceJob.cancel()
        forwardingPlayer = null
        MediaSessionBridge.unregisterConnector(this)
        // 先释放 MediaSession（解除对播放器的引用），再释放服务自建的占位播放器；
        // 外部播放器由 PlayerDelegateImpl 持有，服务不负责释放
        mediaSession?.release()
        mediaSession = null
        placeholder.release()
        exoPlayer = null
        current.compareAndSet(this, null)
        music?.leaveMusic()
        music = null
        playerDelegate = null
        super.onDestroy()
        miaoLogger() debug "PlaybackService.onDestroy"
    }

    @OptIn(UnstableApi::class)
    inner class MyForwardingPlayer(player: Player) : ForwardingPlayer(player) {
        private val listeners = CopyOnWriteArraySet<Player.Listener>()

        override fun addListener(listener: Player.Listener) {
            listeners.add(listener)
            super.addListener(listener)
        }

        override fun removeListener(listener: Player.Listener) {
            listeners.remove(listener)
            super.removeListener(listener)
        }

        override fun getAvailableCommands(): Player.Commands {
            val builder = super.getAvailableCommands().buildUpon()
            val canPrevious = playerDelegate?.hasPrevious() == true
            val canNext = playerDelegate?.hasNext() == true
            if (canPrevious) {
                builder.add(Player.COMMAND_SEEK_TO_PREVIOUS)
                builder.add(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
            } else {
                builder.remove(Player.COMMAND_SEEK_TO_PREVIOUS)
                builder.remove(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
            }
            if (canNext) {
                builder.add(Player.COMMAND_SEEK_TO_NEXT)
                builder.add(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
            } else {
                builder.remove(Player.COMMAND_SEEK_TO_NEXT)
                builder.remove(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
            }
            return builder.build()
        }

        override fun isCommandAvailable(command: Int): Boolean {
            return availableCommands.contains(command)
        }

        override fun hasPreviousMediaItem(): Boolean {
            return playerDelegate?.hasPrevious() == true
        }

        override fun hasNextMediaItem(): Boolean {
            return playerDelegate?.hasNext() == true
        }

        override fun seekToPrevious() {
            playerDelegate?.playPrevious()
        }

        override fun seekToPreviousMediaItem() {
            playerDelegate?.playPrevious()
        }

        override fun seekToNext() {
            playerDelegate?.playNext()
        }

        override fun seekToNextMediaItem() {
            playerDelegate?.playNext()
        }

        override fun stop() {
            super.stop()
            playerDelegate?.closePlayer()
        }

        fun notifyAvailableCommandsChanged() {
            val commands = availableCommands
            listeners.forEach { listener ->
                listener.onAvailableCommandsChanged(commands)
            }
        }
    }

}
