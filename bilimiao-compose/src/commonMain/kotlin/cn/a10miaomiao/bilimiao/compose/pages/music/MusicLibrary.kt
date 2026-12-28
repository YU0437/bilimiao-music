package cn.a10miaomiao.bilimiao.compose.pages.music

import kotlin.random.Random
import kotlin.uuid.Uuid
import cn.a10miaomiao.bilimiao.compose.common.download.entry.BiliDownloadEntryAndPathInfo
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

const val ALL_MUSIC = "all"
const val RANKING_MUSIC = "ranking"
const val RECENT_MUSIC = "recent"
const val EXCLUDED_MUSIC = "excluded"
const val UNGROUPED_MUSIC = "ungrouped"
const val WALLPAPER = "wallpaper"
internal val BUILT_IN_SHELVES = setOf(ALL_MUSIC, RANKING_MUSIC, RECENT_MUSIC, EXCLUDED_MUSIC, UNGROUPED_MUSIC)

/** 只保存稳定标识，不依赖挂载点、清晰度和文件位置。分 P 和剧集是独立的曲目。 */
data class MusicTrack(
    val id: String,
    val title: String,
    val subtitle: String,
    val cover: String,
    val durationMs: Long,
    val addedAt: Long,
    val entryDir: String,
    val mediaPath: String,
    val cid: String,
    val videoId: String,
    val seasonId: String?,
    val episodeId: String?,
) {
    val playable get() = mediaPath.isNotEmpty()
}

fun BiliDownloadEntryAndPathInfo.musicTrack(mediaPath: String): MusicTrack? {
    if (!entry.is_completed) return null
    val page = entry.page_data
    val ep = entry.ep
    val cid = entry.source?.cid ?: page?.cid ?: ep?.danmaku
    val id = when {
        ep != null -> "ep/${ep.episode_id}"
        cid != null -> "cid/$cid"
        entry.avid != null -> "av/${entry.avid}"
        !entry.bvid.isNullOrBlank() -> "bv/${entry.bvid}"
        else -> return null
    }
    val part = ep?.index_title?.ifBlank { ep.index } ?: page?.part
    val title = part?.trim()?.takeUnless { it.isBlank() || it == "P1" } ?: entry.title
    val videoId = entry.bvid?.ifBlank { null } ?: (entry.avid ?: ep?.av_id)?.toString().orEmpty()
    return MusicTrack(
        id = id,
        title = title,
        subtitle = when {
            title != entry.title -> entry.title
            videoId.isNotEmpty() -> if (videoId.startsWith("BV")) videoId else "av$videoId"
            else -> "本地下载"
        },
        cover = ep?.cover?.takeIf { it.isNotBlank() } ?: entry.cover,
        durationMs = entry.total_time_milli.coerceAtLeast(0),
        addedAt = maxOf(entry.time_update_stamp, entry.time_create_stamp),
        entryDir = entryDirPath,
        mediaPath = mediaPath,
        cid = cid?.toString() ?: videoId,
        videoId = videoId,
        seasonId = entry.season_id,
        episodeId = ep?.episode_id?.toString(),
    )
}

@Serializable
enum class PlayMode(val label: String) {
    Sequence("顺序播放"), Loop("列表循环"), Repeat("单曲循环"), Shuffle("随机播放");

    fun next() = entries[(ordinal + 1) % entries.size]
}

@Serializable
data class MusicGroup(
    val id: String = Uuid.random().toString(),
    val name: String,
    val ids: List<String> = emptyList(),
)

/** 恢复时重新匹配本机文件，不保存路径和媒体地址。 */
@Serializable
data class SavedMusicQueue(
    val ids: List<String>,
    val currentId: String,
    val positionMs: Long,
    val originalIds: List<String> = emptyList(),
    val counted: Boolean = false,
) {
    fun restore(tracks: List<MusicTrack>, excluded: Set<String>): RestoredMusicQueue? {
        val available = tracks.asSequence().filter { it.playable && it.id !in excluded }.associateBy { it.id }
        val queue = ids.distinct().mapNotNull(available::get)
        if (queue.isEmpty()) return null
        val current = available[currentId]?.takeIf { it in queue }
        val next = current ?: ids.drop(ids.indexOf(currentId) + 1).firstNotNullOfOrNull(available::get)
            ?: queue.first()
        val position = if (current == null || positionMs < 0 ||
            (current.durationMs > 0 && positionMs >= current.durationMs)
        ) 0L else positionMs
        val original = if (originalIds.isEmpty()) queue else {
            val index = queue.associateBy { it.id }
            (originalIds + ids).distinct().mapNotNull(index::get)
        }
        return RestoredMusicQueue(queue, original, next, position)
    }
}

data class RestoredMusicQueue(
    val queue: List<MusicTrack>,
    val original: List<MusicTrack>,
    val current: MusicTrack,
    val positionMs: Long,
)

enum class TrackSort(val label: String) {
    Newest("最近下载"), Oldest("最早下载"), Title("名称 A–Z"), Longest("时长从长到短"), Reverse("反转顺序")
}

@Serializable
data class ListeningStats(val count: Long = 0, val durationMs: Long = 0)

enum class MusicRanking(val label: String) {
    Count("次数排行"), Duration("时长排行");

    fun compare(stats: Map<String, ListeningStats>): Comparator<String> = when (this) {
        Count -> compareByDescending<String> { stats.getValue(it).count }
            .thenByDescending { stats.getValue(it).durationMs }
        Duration -> compareByDescending<String> { stats.getValue(it).durationMs }
            .thenByDescending { stats.getValue(it).count }
    }.thenBy { it }
}

/**
 * 下载文件始终归原下载器管理。歌单可交叉，排除和暂时离线均保留原来的分组与排序。
 * 所有编辑返回不可变快照，拖动途中不落盘。
 */
@Serializable
data class MusicLibrary(
    val groups: List<MusicGroup> = emptyList(),
    val order: List<String> = emptyList(),
    @SerialName("liked") private val legacyLikes: List<String> = emptyList(),
    val listening: Map<String, ListeningStats> = emptyMap(),
    val excluded: Set<String> = emptySet(),
    val recent: List<String> = emptyList(),
    val covers: Map<String, String> = emptyMap(),
    val names: Map<String, String> = emptyMap(),
    val mode: PlayMode = PlayMode.Loop,
    val imageOnly: Boolean = false,
    val savedQueue: SavedMusicQueue? = null,
) {
    fun nameOf(shelf: String): String = when (shelf) {
        ALL_MUSIC -> "全部音乐"
        RANKING_MUSIC -> "排行榜"
        RECENT_MUSIC -> "最近播放"
        EXCLUDED_MUSIC -> "已排除"
        UNGROUPED_MUSIC -> "未分组"
        else -> groups.find { it.id == shelf }?.name ?: "我的分组"
    }

    fun tracksFor(
        shelf: String,
        tracks: List<MusicTrack>,
        ranking: MusicRanking = MusicRanking.Count,
    ): List<MusicTrack> {
        val byId = tracks.associateBy { it.id }
        if (shelf == EXCLUDED_MUSIC) return tracks.filter { it.id in excluded }
        val ids = when (shelf) {
            ALL_MUSIC, UNGROUPED_MUSIC -> {
                val known = order.toHashSet()
                // 新完成的下载排在前面，已经整理过的曲目保持相对顺序。
                val all = tracks.map { it.id }.filterNot { it in known } + order
                if (shelf == ALL_MUSIC) all else {
                    val grouped = groups.flatMapTo(mutableSetOf()) { it.ids }
                    all.filterNot { it in grouped }
                }
            }
            RECENT_MUSIC -> recent
            RANKING_MUSIC -> listening.keys.sortedWith(ranking.compare(listening))
            else -> groups.find { it.id == shelf }?.ids.orEmpty()
        }
        return ids.distinct().filterNot { it in excluded }.mapNotNull { byId[it] }
    }

    fun addGroup(name: String, ids: List<String> = emptyList()): MusicLibrary {
        if (name.isBlank()) return this
        return copy(groups = groups + MusicGroup(name = name.trim(), ids = ids.distinct()))
    }

    fun renameGroup(groupId: String, name: String): MusicLibrary {
        if (name.isBlank()) return this
        return copy(groups = groups.map { if (it.id == groupId) it.copy(name = name.trim()) else it })
    }

    fun removeGroup(groupId: String) = copy(
        groups = groups.filterNot { it.id == groupId },
        covers = covers - groupId,
    )

    fun mergeGroups(sourceId: String, targetId: String): MusicLibrary {
        if (sourceId == targetId || groups.none { it.id == targetId }) return this
        val source = groups.firstOrNull { it.id == sourceId } ?: return this
        return assign(targetId, source.ids, true).removeGroup(sourceId)
    }

    fun assign(groupId: String, ids: List<String>, add: Boolean): MusicLibrary {
        val selection = ids.toSet()
        fun update(list: List<String>) = if (add) (list + ids).distinct() else list.filterNot { it in selection }
        return when (groupId) {
            EXCLUDED_MUSIC -> copy(excluded = if (add) excluded + selection else excluded - selection)
            else -> copy(groups = groups.map { if (it.id == groupId) it.copy(ids = update(it.ids)) else it })
        }
    }

    /** 复用旧标识，让自选封面和已保存的页面也能指向迁移后的普通歌单。 */
    fun migrateLikes(): MusicLibrary {
        if (legacyLikes.isEmpty()) return this
        val group = MusicGroup("liked", "旧版喜欢", legacyLikes.distinct())
        return copy(groups = groups + group, legacyLikes = emptyList())
    }

    fun recordPlay(id: String): MusicLibrary {
        val stats = listening[id] ?: ListeningStats()
        return copy(
            recent = (listOf(id) + (recent - id)).take(200),
            listening = listening + (id to stats.copy(count = stats.count + 1)),
        )
    }

    fun addListeningTime(id: String, elapsedMs: Long): MusicLibrary {
        val stats = listening[id] ?: return this
        if (elapsedMs <= 0) return this
        return copy(listening = listening + (id to stats.copy(durationMs = stats.durationMs + elapsedMs)))
    }

    /** 重排可见部分，保留被排除、下载盘未挂载等暂时不可见项的相对位置。 */
    fun reorder(shelf: String, ids: List<String>, allIds: List<String> = emptyList()): MusicLibrary {
        val ordered = ids.distinct()
        val visible = ordered.toSet()
        fun replace(previous: List<String>, baseline: List<String> = emptyList()): List<String> {
            val old = previous.distinct()
            val oldSet = old.toSet()
            // 首次只整理「未分组」时，也要留出已经分组和已排除歌曲所在的位置。
            val slots = (baseline + ordered).distinct().filterNot { it in oldSet } + old
            val iter = ordered.iterator()
            return slots.map { if (it in visible) iter.next() else it }
        }
        return when (shelf) {
            ALL_MUSIC, UNGROUPED_MUSIC -> copy(order = replace(order, allIds))
            else -> copy(groups = groups.map { if (it.id == shelf) it.copy(ids = replace(it.ids)) else it })
        }
    }

    fun customTitle(id: String, value: String) = copy(
        names = if (value.isBlank()) names - id else names + (id to value.trim()),
    )
}

fun <T> List<T>.move(from: Int, to: Int): List<T> {
    if (from !in indices || to !in indices || from == to) return this
    return toMutableList().apply { add(to, removeAt(from)) }
}

/** 在最终顺序中指定所选曲目的起始位置，多个选中项维持原来的相对顺序。 */
fun List<String>.moveSelection(selected: Set<String>, to: Int): List<String> {
    val (moving, rest) = partition { it in selected }
    if (moving.isEmpty() || rest.isEmpty()) return this
    return rest.toMutableList().apply { addAll(to.coerceIn(0, size), moving) }
}

fun List<MusicTrack>.sortedFor(sort: TrackSort): List<MusicTrack> = when (sort) {
    TrackSort.Newest -> sortedByDescending { it.addedAt }
    TrackSort.Oldest -> sortedBy { it.addedAt }
    TrackSort.Title -> sortedBy { it.title.lowercase() }
    TrackSort.Longest -> sortedByDescending { it.durationMs }
    TrackSort.Reverse -> reversed()
}

/** 洗牌生成能直接编辑的可见队列，保留当前曲目，下一首不会立即重复。 */
fun List<MusicTrack>.shuffledFrom(id: String, random: Random = Random.Default): List<MusicTrack> {
    val current = find { it.id == id } ?: return shuffled(random)
    return listOf(current) + filterNot { it.id == id }.shuffled(random)
}

fun musicTime(ms: Long): String {
    val total = ms.coerceAtLeast(0) / 1000
    val hours = total / 3600
    val minutes = (total / 60 % 60).toString().padStart(2, '0')
    val seconds = (total % 60).toString().padStart(2, '0')
    return if (hours == 0L) "$minutes:$seconds" else "$hours:$minutes:$seconds"
}
