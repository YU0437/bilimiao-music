package com.a10miaomiao.bilimiao.music

import java.io.File
import cn.a10miaomiao.bilimiao.compose.common.download.entry.BiliDownloadEntryAndPathInfo
import cn.a10miaomiao.bilimiao.compose.common.download.entry.BiliDownloadEntryInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class MusicSourceTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val entry = BiliDownloadEntryInfo(
        media_type = 2, has_dash_audio = true, is_completed = true, total_bytes = 12, downloaded_bytes = 12,
        title = "测试视频", cover = "", video_quality = 64, prefered_video_quality = 64, guessed_total_bytes = 12,
        total_time_milli = 15_000, danmaku_count = 0, avid = 100,
    )

    private fun source(info: BiliDownloadEntryInfo = entry) =
        BiliDownloadEntryAndPathInfo(folder.root.path, folder.root.path, info)

    private fun File.create(name: String) = resolve(name).apply { writeBytes(byteArrayOf(1, 2, 3)) }

    @Test
    fun separateAudioHasPriorityAndMissingDashAudioNeverStartsVideo() {
        val dir = folder.newFolder("64")
        val video = dir.create("video.m4s")
        assertFalse(requireNotNull(source().readMusicTrack()).playable)
        assertEquals(video.path, source(entry.copy(has_dash_audio = false)).audioSource())
        val audio = dir.create("audio.m4s")
        assertEquals(audio.path, source().audioSource())
        assertNull(source(entry.copy(is_completed = false)).readMusicTrack())
        audio.writeBytes(byteArrayOf())
        assertEquals("", source().audioSource())
    }

    @Test
    fun legacyMergedFileUsesActualContainerAndCorrectsOldMilliseconds() {
        val dir = folder.newFolder("64")
        val file = dir.create("0.mp4")
        val index = dir.resolve("index.json")
        val json = """{"segment_list":[{"duration":15000}]}"""
        index.writeText(json)
        val old = entry.copy(total_time_milli = 15_000_000)
        val track = requireNotNull(source(old).readMusicTrack())
        assertEquals(file.path, track.mediaPath)
        assertEquals(15_000L, track.durationMs)
        assertEquals(15_000_000L, old.total_time_milli)
        assertEquals(json, index.readText())
        index.writeText("broken")
        assertEquals(15_000L, source(entry.copy(media_type = 1)).readMusicTrack()?.durationMs)
    }

    @Test
    fun ignoresNonMediaFilesAndPathsOutsideQualityDirectory() {
        val dir = folder.newFolder("64")
        dir.create("0.part")
        assertEquals("", source().audioSource())
        folder.root.create("audio.m4s")
        assertEquals("", source(entry.copy(type_tag = ".")).audioSource())
        assertEquals("", source(entry.copy(type_tag = "64/..")).audioSource())
        assertEquals("", source(entry.copy(type_tag = "64\\..")).audioSource())
        assertEquals("", source(entry.copy(type_tag = "..")).audioSource())
    }
}
