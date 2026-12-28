package com.a10miaomiao.bilimiao.music

import cn.a10miaomiao.bilimiao.compose.pages.music.MusicLibrary

/** 只累计真正播放的时间段。暂停、缓冲和拖动进度都不会改变本轮是否已计次。 */
internal class ListeningTracker(
    private val clock: () -> Long,
    private val edit: (MusicLibrary.() -> MusicLibrary) -> Unit,
) {
    private var countedId: String? = null
    private var startedAt: Long? = null

    fun counted(id: String) = countedId == id

    fun pendingMs(id: String): Long {
        val start = startedAt ?: return 0L
        return if (counted(id)) (clock() - start).coerceAtLeast(0) else 0L
    }

    fun checkpoint() {
        val id = countedId ?: return
        val start = startedAt ?: return
        val now = clock()
        startedAt = now
        edit { addListeningTime(id, now - start) }
    }

    fun reset(resumeId: String? = null) {
        checkpoint()
        startedAt = null
        countedId = resumeId
    }

    fun update(id: String?, playing: Boolean) {
        if (id != countedId) reset()
        if (!playing || id == null) {
            checkpoint()
            startedAt = null
            return
        }
        if (startedAt == null) startedAt = clock()
        if (!counted(id)) {
            countedId = id
            edit { recordPlay(id) }
        }
    }
}
