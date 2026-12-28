package com.a10miaomiao.bilimiao.music

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import cn.a10miaomiao.bilimiao.compose.pages.music.ListeningStats
import cn.a10miaomiao.bilimiao.compose.pages.music.MusicLibrary

class ListeningTrackerTest {
    private var now = 0L
    private var library = MusicLibrary()
    private val tracker = ListeningTracker({ now }) { change -> library = library.change() }

    @Test
    fun bufferingPauseAndSeekDoNotCountAsPlaysOrListeningTime() {
        tracker.update("a", false)
        now = 5_000
        assertTrue(library.listening.isEmpty())
        tracker.update("a", true)
        now = 8_500
        tracker.update("a", true)
        assertEquals(3_500L, tracker.pendingMs("a"))
        tracker.checkpoint()
        tracker.checkpoint()
        now = 10_000
        tracker.update("a", false)
        now = 80_000
        tracker.update("a", true)
        now += 2_000
        tracker.reset()
        assertEquals(ListeningStats(1, 7_000), library.listening["a"])
    }

    @Test
    fun repeatSwitchAndReleaseCreditEachIntervalOnce() {
        tracker.update("a", true)
        now = 9_000
        tracker.reset()
        tracker.update("a", true)
        now += 2_000
        tracker.update("b", true)
        now += 1_000
        assertEquals(0L, tracker.pendingMs("a"))
        tracker.update(null, false)
        tracker.reset()
        assertEquals(ListeningStats(2, 11_000), library.listening["a"])
        assertEquals(ListeningStats(1, 1_000), library.listening["b"])
        assertEquals(listOf("b", "a"), library.recent)
    }

    @Test
    fun restoringACountedTrackDoesNotStartANewPlay() {
        tracker.update("a", true)
        now = 4_000
        tracker.reset()
        now = 250_000
        tracker.reset(resumeId = "a")
        tracker.update("a", false)
        tracker.update("a", true)
        now += 3_000
        tracker.checkpoint()
        assertEquals(ListeningStats(1, 7_000), library.listening["a"])
    }
}
