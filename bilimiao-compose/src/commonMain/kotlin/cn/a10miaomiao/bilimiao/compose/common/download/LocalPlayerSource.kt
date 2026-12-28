package cn.a10miaomiao.bilimiao.compose.common.download

import cn.a10miaomiao.bilimiao.compose.common.download.entry.BiliDownloadEntryInfo
import cn.a10miaomiao.bilimiao.compose.common.download.entry.BiliDownloadMediaFileInfo
import com.a10miaomiao.bilimiao.comm.delegate.player.BasePlayerSource
import com.a10miaomiao.bilimiao.comm.delegate.player.LocalDanmakuSource
import com.a10miaomiao.bilimiao.comm.delegate.player.entity.PlayerSourceIds
import com.a10miaomiao.bilimiao.comm.delegate.player.entity.PlayerSourceInfo
import com.a10miaomiao.bilimiao.comm.delegate.player.entity.SubtitleSourceInfo
import com.a10miaomiao.bilimiao.comm.miao.MiaoJson
import kotlinx.serialization.json.jsonObject

open class LocalPlayerSource(
    val entryDirPath: String,
    override val id: String,
    override val title: String,
    override val coverUrl: String,
): BasePlayerSource(), LocalDanmakuSource {

    override val ownerId: String
        get() = ""

    override val ownerName: String
        get() = "本地视频"

    private val entry = getEntryFileInfo()

    override suspend fun getPlayerUrl(quality: Int, fnval: Int): PlayerSourceInfo {
        val duration = entry.total_time_milli
        val acceptList = listOf(
            PlayerSourceInfo.AcceptInfo(0, "本地")
        )
        val emptyPlayerSourceInfo = PlayerSourceInfo().also {
            it.url = ""
            it.quality = -1
            it.acceptList = acceptList
            it.duration = duration
        }

        val tag = entry.videoDirName
        if (tag.isBlank() || tag == "." || tag == ".." || '/' in tag || '\\' in tag) return emptyPlayerSourceInfo
        val videoDirPath = "$entryDirPath/$tag"
        if (!localDirExists(videoDirPath)) {
            return emptyPlayerSourceInfo
        }
        val videoIndexJsonPath = "$videoDirPath/index.json"
        if (!localFileExists(videoIndexJsonPath)) {
            return emptyPlayerSourceInfo
        }
        val index = MiaoJson.kotlinJson.parseToJsonElement(localReadText(videoIndexJsonPath)).jsonObject
        if ("segment_list" in index) {
            val mediaInfo = MiaoJson.kotlinJson.decodeFromJsonElement(
                BiliDownloadMediaFileInfo.Type1.serializer(), index,
            )
            if ('/' in mediaInfo.format || '\\' in mediaInfo.format) return emptyPlayerSourceInfo
            val videoFilePath = "$videoDirPath/0.${mediaInfo.format}"
            if (localFileExists(videoFilePath)) {
                val url = localPathToFileUri(videoFilePath)
                return PlayerSourceInfo().also {
                    it.url = url
                    it.quality = 0
                    it.acceptList = acceptList
                    it.duration = entry.singleFileDurationMs(mediaInfo.segment_list.singleOrNull()?.duration)
                }
            } else {
                return emptyPlayerSourceInfo
            }
        } else {
            val mediaInfo = MiaoJson.kotlinJson.decodeFromJsonElement(
                BiliDownloadMediaFileInfo.Type2.serializer(), index,
            )
            val videoFilePath = "$videoDirPath/video.m4s"
            if (mediaInfo.video.isEmpty() || !localFileExists(videoFilePath)) return emptyPlayerSourceInfo
            val audioFilePath = "$videoDirPath/audio.m4s"
            val url = localPathToFileUri(videoFilePath)
            if (localFileExists(audioFilePath)) {
                val audioUrl = localPathToFileUri(audioFilePath)
                val mergingUrl = "[local-merging]\n$url\n$audioUrl"
                return PlayerSourceInfo().also {
                    it.height = mediaInfo.video[0].height
                    it.width = mediaInfo.video[0].width
                    it.url = mergingUrl
                    it.quality = 0
                    it.acceptList = acceptList
                    it.duration = duration
                }
            } else {
                return PlayerSourceInfo().also {
                    it.height = mediaInfo.video[0].height
                    it.width = mediaInfo.video[0].width
                    it.url = url
                    it.quality = 0
                    it.acceptList = acceptList
                    it.duration = duration
                }
            }
        }
    }

    override fun getSourceIds(): PlayerSourceIds {
        return PlayerSourceIds(
            cid = id,
            sid = entry.season_id ?: "",
            epid = entry.ep?.episode_id?.toString() ?: "",
            aid = entry.avid?.toString() ?: "",
        )
    }

    override suspend fun getSubtitles(): List<SubtitleSourceInfo> = emptyList()

    override suspend fun getLocalDanmakuXmlBytes(): ByteArray? {
        val danmakuPath = "$entryDirPath/danmaku.xml"
        if (!localFileExists(danmakuPath)) return null
        return runCatching { localReadBytes(danmakuPath) }.getOrNull()
    }

    private fun getEntryFileInfo(): BiliDownloadEntryInfo {
        val entryJsonPath = "$entryDirPath/entry.json"
        return MiaoJson.fromJson(localReadText(entryJsonPath))
    }
}

expect fun createLocalPlayerSource(
    entryDirPath: String,
    id: String,
    title: String,
    coverUrl: String,
): BasePlayerSource
