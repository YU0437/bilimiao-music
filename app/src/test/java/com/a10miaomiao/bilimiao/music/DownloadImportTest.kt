package com.a10miaomiao.bilimiao.music

import java.io.File
import java.io.InputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import cn.a10miaomiao.bilimiao.compose.common.download.entry.BiliDownloadEntryInfo
import com.a10miaomiao.bilimiao.comm.miao.MiaoJson

class DownloadImportTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val backup by lazy { folder.newFolder("backup") }
    private val target by lazy { folder.newFolder("local") }
    private val importer by lazy { DownloadImport(target) }

    private class Document(
        val file: File,
        val lengthOverride: (File) -> Long? = { it.length() },
    ) : DownloadDocument {
        override val name get() = file.name
        override val directory get() = file.isDirectory
        override val size = lengthOverride(file)
        override fun children() = file.listFiles().orEmpty().map { Document(it, lengthOverride) }
        override fun open(): InputStream = file.inputStream()
    }

    private val entry = BiliDownloadEntryInfo(
        media_type = 2, has_dash_audio = true, is_completed = true, total_bytes = 8, downloaded_bytes = 8,
        title = "测试", cover = "", video_quality = 64, prefered_video_quality = 64, guessed_total_bytes = 8,
        total_time_milli = 5000, danmaku_count = 0, avid = 500L,
        page_data = BiliDownloadEntryInfo.PageInfo(cid = 4L, page = 1, has_alias = false, tid = 1),
    )

    private fun create(path: String = "500/c_4", data: BiliDownloadEntryInfo = entry): File {
        val dir = backup.resolve(path)
        val video = dir.resolve("64")
        video.mkdirs()
        dir.resolve("entry.json").writeText(MiaoJson.toJson(data))
        dir.resolve("danmaku.xml").writeText("<i/>")
        video.resolve("index.json").writeText("{}")
        video.resolve("video.m4s").writeText("1234")
        video.resolve("audio.m4s").writeText("5678")
        return dir
    }

    @Test
    fun copiesOnlyDownloadFilesAndDoesNotOverwriteExistingItems() = runBlocking {
        val part = create()
        part.resolve("extra.txt").writeText("忽略")
        val plan = importer.inspect(Document(backup))
        assertEquals(1, plan.entries.size)
        assertFalse(target.resolve("500").exists())
        var progress = 0L
        val result = importer.copy(plan) { _, n -> progress = n }
        assertEquals(plan.bytes, progress)
        assertEquals(CopyResult(1, 0, 0), result)
        val copied = target.resolve("500/c_4")
        assertEquals("5678", copied.resolve("64/audio.m4s").readText())
        assertEquals("<i/>", copied.resolve("danmaku.xml").readText())
        assertFalse(copied.resolve("extra.txt").exists())
        assertEquals(part.resolve("entry.json").readText(), copied.resolve("entry.json").readText())
        copied.resolve("64/audio.m4s").writeText("新增内容")
        assertEquals(1, importer.inspect(Document(backup)).existing)
        assertEquals(1, importer.copy(plan) { _, _ -> }.existing)
        assertEquals("新增内容", copied.resolve("64/audio.m4s").readText())
        assertEquals("5678", part.resolve("64/audio.m4s").readText())
    }

    @Test
    fun recognizesAlbumAndSinglePartAndFallsBackToActualMp4() = runBlocking {
        val part = create()
        part.resolve("64/video.m4s").delete()
        part.resolve("64/audio.m4s").delete()
        part.resolve("64/0.mp4").writeText("旧版视频")
        assertEquals(1, importer.inspect(Document(part.parentFile!!)).entries.size)
        val plan = importer.inspect(Document(part))
        assertEquals(1, importer.copy(plan) { _, _ -> }.added)
        assertEquals("旧版视频", target.resolve("500/c_4/64/0.mp4").readText())
    }

    @Test
    fun ignoresInvalidEntriesAndRejectsRelativePaths() = runBlocking {
        create("500/c_5", entry.copy(is_completed = false))
        create("500/c_6", entry.copy(type_tag = "../64"))
        create("500/c_7").resolve("64/audio.m4s").delete()
        create("500/c_8").resolve("entry.json").writeText("broken")
        create("500/c_9").resolve("entry.json").writeText("x".repeat(1024 * 1024 + 1))
        create("500/c_10").resolve("64/video.m4s").writeBytes(byteArrayOf())
        create("500/c_11").resolve("64/index.json").delete()
        create()
        val plan = importer.inspect(Document(backup))
        assertEquals(7, plan.invalid)
        assertEquals(1, plan.entries.size)
        assertTrue(target.listFiles().isNullOrEmpty())
    }

    @Test
    fun handlesEpisodesAndDeduplicatesByStableIds() = runBlocking {
        val episode = entry.copy(
            avid = null, page_data = null, season_id = "77", source = BiliDownloadEntryInfo.SourceInfo(98, 987),
            ep = BiliDownloadEntryInfo.EpInfo(98, 1, 987, "", 101, "1", "首集", "", 1, 1280, 720, 0),
        )
        create("s_77/101", episode)
        create("s_77/102", episode)
        create("s_77/103", episode.copy(season_id = "../../77"))
        val plan = importer.inspect(Document(backup))
        assertEquals(CopyResult(1, 1, 1), importer.copy(plan) { _, _ -> })
        assertTrue(target.resolve("s_77/101/64/video.m4s").isFile)
    }

    @Test
    fun cancellationAndTruncatedProviderFilesLeaveNoPartialEntry() = runBlocking {
        create()
        val plan = importer.inspect(Document(backup))
        try {
            importer.copy(plan) { _, _ -> throw CancellationException() }
            throw AssertionError("未响应取消")
        } catch (_: CancellationException) {
            assertTrue(target.listFiles().isNullOrEmpty())
        }
        val damaged = importer.inspect(Document(backup) { if (it.name == "audio.m4s") 512 else it.length() })
        assertEquals(CopyResult(0, 0, 1), importer.copy(damaged) { _, _ -> })
        assertTrue(target.listFiles().isNullOrEmpty())
        assertEquals(1, importer.copy(plan) { _, _ -> }.added)
    }
}
