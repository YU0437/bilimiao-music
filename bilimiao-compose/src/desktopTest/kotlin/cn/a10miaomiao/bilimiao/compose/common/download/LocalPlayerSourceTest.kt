package cn.a10miaomiao.bilimiao.compose.common.download

import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

/** 对照真实目录结构测试本地播放地址，不创建解码器，也不访问网络。 */
class LocalPlayerSourceTest {
    private fun withDownload(test: suspend (File, LocalPlayerSource) -> Unit) {
        val root = createTempDirectory("bilimiao-local-").toFile()
        try {
            val quality = root.resolve("64").apply { mkdir() }
            root.resolve("entry.json").writeText(
                """
                {
                  "media_type":2, "has_dash_audio":true, "is_completed":true, "total_bytes":18,
                  "downloaded_bytes":18, "title":"本地视频", "cover":"", "video_quality":64,
                  "prefered_video_quality":64, "guessed_total_bytes":18, "total_time_milli":185000000,
                  "danmaku_count":0, "avid":10
                }
                """.trimIndent()
            )
            val source = LocalPlayerSource(root.path, "1", "本地视频", "")
            runBlocking { test(quality, source) }
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun mergedVideoUsesActualIndexEvenIfTheOldEntrySaysDash() = withDownload { dir, source ->
        val index = """
            {
              "available_period_milli":0, "description":"测试", "format":"mp4", "intact":true,
              "is_downloaded":true, "is_resolved":true, "marlin_token":"", "need_login":false, "need_vip":false,
              "parse_timestamp_milli":0, "player_codec_config_list":[], "player_error":0, "quality":64,
              "segment_list":[{"duration":185000,"md5":"","url":"","meta_url":"","order":1,"bytes":18,"backup_urls":[]}],
              "time_length":185000, "video_codec_id":7, "video_project":true
            }
        """.trimIndent()
        dir.resolve("index.json").writeText(index)
        assertEquals(-1, source.getPlayerUrl(0, 0).quality)
        dir.resolve("0.mp4").writeBytes(ByteArray(18))
        val media = source.getPlayerUrl(0, 0)
        assertTrue(media.url.endsWith("/64/0.mp4"))
        assertEquals(185_000L, media.duration)
        assertEquals(index, dir.resolve("index.json").readText())
    }

    @Test
    fun dashOnlyMergesExistingLocalTracks() = withDownload { dir, source ->
        dir.resolve("index.json").writeText(
            """
            {
              "video":[{"id":64,"base_url":"","bandwidth":1,"codecid":7,"size":9,"md5":"","no_rexcode":false}],
              "audio":[]
            }
            """.trimIndent()
        )
        dir.resolve("audio.m4s").writeBytes(ByteArray(9))
        assertEquals(-1, source.getPlayerUrl(0, 0).quality)
        dir.resolve("video.m4s").writeBytes(ByteArray(9))
        val lines = source.getPlayerUrl(0, 0).url.lines()
        assertEquals("[local-merging]", lines[0])
        assertTrue(lines[1].endsWith("/64/video.m4s"))
        assertTrue(lines[2].endsWith("/64/audio.m4s"))
    }
}
