package cn.a10miaomiao.bilimiao.compose.pages.music

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import cn.a10miaomiao.bilimiao.compose.common.download.entry.BiliDownloadEntryAndPathInfo
import cn.a10miaomiao.bilimiao.compose.common.download.entry.BiliDownloadEntryInfo
import kotlinx.serialization.json.Json

class MusicLibraryTest {
    private fun track(id: String, i: Long = 1) = MusicTrack(
        id, id, "视频", "", i * 10_000, i, "local/$id", "local/$id/audio.m4s", id, "BV$id", null, null,
    )

    private val tracks = listOf(track("a"), track("b", 2), track("c", 3), track("d", 4))

    private fun MusicLibrary.ids(shelf: String, source: List<MusicTrack> = tracks) =
        tracksFor(shelf, source).map { it.id }

    @Test
    fun resumeRemembersShuffleAndPositionButNeverUsesStalePaths() {
        val queue = SavedMusicQueue(listOf("b", "d", "a", "c"), "d", 12_345, tracks.map { it.id })
        val library = MusicLibrary(savedQueue = queue, mode = PlayMode.Shuffle)
        val decoded = Json.decodeFromString<MusicLibrary>(Json.encodeToString(library))
        val data = MusicCatalog(decoded, tracks.map { it.copy(mediaPath = "new/${it.id}") }, true)
        val session = requireNotNull(data.lastSession())
        assertEquals(listOf("b", "d", "a", "c"), session.queue.map { it.id })
        assertEquals(listOf("a", "b", "c", "d"), session.original.map { it.id })
        assertEquals("new/d", session.current.mediaPath)
        assertEquals(12_345L, session.positionMs)
        assertNull(Json.decodeFromString<MusicLibrary>("{}").savedQueue)
    }

    @Test
    fun resumeSkipsExcludedMissingOrUnavailableFilesAndResetsInvalidProgress() {
        val queue = SavedMusicQueue(listOf("d", "b", "a", "c", "c"), "b", 25_000)
        assertEquals(0L, queue.restore(tracks, emptySet())?.positionMs)
        val source = tracks.map { if (it.id == "a") it.copy(mediaPath = "") else it }
        val session = requireNotNull(queue.restore(source, setOf("b")))
        assertEquals(listOf("d", "c"), session.queue.map { it.id })
        assertEquals("c", session.current.id)
        assertEquals(0L, session.positionMs)
        assertEquals("d", queue.restore(listOf(track("d")), emptySet())?.current?.id)
        assertNull(queue.restore(listOf(track("a")), setOf("a")))
    }

    @Test
    fun batchPositionKeepsRelativeOrderAndHonorsHiddenSlots() {
        val ids = listOf("a", "b", "c", "d")
        val selection = setOf("d", "b")
        assertEquals(listOf("b", "d", "a", "c"), ids.moveSelection(selection, 0))
        assertEquals(listOf("a", "b", "d", "c"), ids.moveSelection(selection, 1))
        assertEquals(listOf("a", "c", "b", "d"), ids.moveSelection(selection, 99))
        val lib = MusicLibrary(order = ids, excluded = setOf("b"))
        val moved = lib.ids(ALL_MUSIC).moveSelection(setOf("d"), 0)
        assertEquals(listOf("d", "b", "a", "c"), lib.reorder(ALL_MUSIC, moved, ids).order)
    }

    @Test
    fun exclusionIsReversibleAndHidesFromEveryMusicShelf() {
        val lib = MusicLibrary().addGroup("夜空", listOf("a", "b", "c"))
            .recordPlay("b").assign(EXCLUDED_MUSIC, listOf("b"), true)
        val group = lib.groups.single().id
        assertEquals(listOf("b"), lib.ids(EXCLUDED_MUSIC))
        for (shelf in listOf(ALL_MUSIC, RANKING_MUSIC, RECENT_MUSIC, UNGROUPED_MUSIC, group)) {
            assertFalse("b" in lib.ids(shelf))
        }
        val restored = lib.reorder(group, listOf("c", "a")).assign(EXCLUDED_MUSIC, listOf("b"), false)
        assertEquals(listOf("c", "b", "a"), restored.ids(group))
        assertEquals(listOf("b"), restored.ids(RANKING_MUSIC))
        assertEquals(listOf("b"), restored.ids(RECENT_MUSIC))
        assertEquals(listOf("d"), restored.ids(UNGROUPED_MUSIC))
    }

    @Test
    fun partialReorderKeepsHiddenAndOfflineItemsInPlace() {
        val lib = MusicLibrary().addGroup("已整理", listOf("b")).assign(EXCLUDED_MUSIC, listOf("c"), true)
        val ids = tracks.map { it.id }
        val reordered = lib.reorder(UNGROUPED_MUSIC, listOf("d", "a"), ids)
        assertEquals(listOf("d", "b", "c", "a"), reordered.order)
        val offline = reordered.reorder(ALL_MUSIC, listOf("a", "d"))
        assertEquals(listOf("a", "b", "c", "d"), offline.order)
        val newDownloads = listOf(track("new")) + tracks
        assertEquals(listOf("new", "a", "b", "d"), offline.ids(ALL_MUSIC, newDownloads))
        assertEquals(listOf("a", "d"), offline.ids(ALL_MUSIC, listOf(track("d"), track("a"))))
    }

    @Test
    fun stackingAndMergingUseStableIdsAndKeepOtherMemberships() {
        val lib = MusicLibrary().addGroup("  甲  ", listOf("b", "c", "b"))
            .addGroup("乙", listOf("a", "b")).addGroup("丙", listOf("c"))
        val (first, second, third) = lib.groups
        assertEquals("甲", first.name)
        assertEquals(listOf("b", "c"), first.ids)
        assertEquals(lib, lib.addGroup(" "))
        assertEquals(lib, lib.mergeGroups(first.id, first.id))
        assertEquals(lib, lib.mergeGroups(first.id, "missing"))
        val merged = lib.renameGroup(second.id, "新名字").mergeGroups(first.id, second.id)
        assertEquals(listOf(second.id, third.id), merged.groups.map { it.id })
        assertEquals("新名字", merged.nameOf(second.id))
        assertEquals(listOf("a", "b", "c"), merged.ids(second.id))
        assertEquals(listOf("c"), merged.ids(third.id))
        val removed = merged.assign(second.id, listOf("c"), false).removeGroup(third.id)
        assertEquals(listOf("c", "d"), removed.ids(UNGROUPED_MUSIC))
        assertEquals(tracks.map { it.id }, removed.ids(ALL_MUSIC))
    }

    @Test
    fun queueMovementAndShuffleNeverDuplicateOrLoseTheCurrentTrack() {
        val ordered = tracks.move(0, 3)
        assertEquals(listOf("b", "c", "d", "a"), ordered.map { it.id })
        assertEquals(tracks, ordered.move(3, 0))
        assertEquals(tracks, tracks.move(0, 4))
        repeat(30) {
            val shuffled = tracks.shuffledFrom("c", Random(it))
            assertEquals("c", shuffled.first().id)
            assertEquals(tracks.size, shuffled.size)
            assertEquals(tracks.toSet(), shuffled.toSet())
        }
        assertTrue(emptyList<MusicTrack>().shuffledFrom("missing").isEmpty())
        assertEquals(listOf(track("a")), listOf(track("a")).shuffledFrom("a"))
        assertEquals(PlayMode.Sequence, PlayMode.Shuffle.next())
        assertEquals(PlayMode.entries.toSet(), PlayMode.entries.map { it.next() }.toSet())
    }

    @Test
    fun rankingsUseListeningTimeAndCountIndependentlyOfRecentHistory() {
        val library = MusicLibrary()
            .recordPlay("a").addListeningTime("a", 10_000)
            .recordPlay("b").addListeningTime("b", 6_000)
            .recordPlay("b").addListeningTime("b", 1_000)
            .recordPlay("c").addListeningTime("c", 7_000)
            .recordPlay("missing")
            .copy(recent = emptyList())
        val restored = Json.decodeFromString<MusicLibrary>(Json.encodeToString(library))
        assertEquals(ListeningStats(2, 7_000), restored.listening["b"])
        assertEquals(listOf("b", "a", "c"), restored.ids(RANKING_MUSIC))
        val byTime = restored.tracksFor(RANKING_MUSIC, tracks, MusicRanking.Duration)
        assertEquals(listOf("a", "b", "c"), byTime.map { it.id })
        assertEquals(restored, restored.reorder(RANKING_MUSIC, listOf("c", "a", "b")))
        assertEquals(restored, restored.assign(RANKING_MUSIC, listOf("d"), true))
        assertEquals(restored, restored.addListeningTime("c", -1))
    }

    @Test
    fun legacyLikesBecomeAnOrdinaryGroupWithoutInventingPlays() {
        val old = """{"liked":["c","a"],"covers":{"liked":"cover.jpg"},"recent":["a"]}"""
        val library = Json.decodeFromString<MusicLibrary>(old).migrateLikes()
        val group = library.groups.single()
        assertEquals(listOf("c", "a"), library.ids(group.id))
        assertEquals("cover.jpg", library.covers[group.id])
        assertTrue(library.ids(RANKING_MUSIC).isEmpty())
        assertEquals(listOf("a"), library.ids(RECENT_MUSIC))
        val removed = library.removeGroup(group.id)
        assertTrue(Json.decodeFromString<MusicLibrary>(Json.encodeToString(removed)).migrateLikes().groups.isEmpty())
    }

    @Test
    fun sortAndHistoryAreDeterministic() {
        assertEquals(tracks.reversed(), tracks.sortedFor(TrackSort.Newest))
        assertEquals(tracks.reversed(), tracks.sortedFor(TrackSort.Longest))
        assertEquals(tracks, tracks.reversed().sortedFor(TrackSort.Oldest))
        assertEquals(tracks, tracks.reversed().sortedFor(TrackSort.Title))
        assertEquals(tracks.reversed(), tracks.sortedFor(TrackSort.Reverse))
        val recent = (0..220).fold(MusicLibrary()) { lib, n -> lib.recordPlay(n.toString()) }.recordPlay("58")
        assertEquals(200, recent.recent.distinct().size)
        assertEquals("58", recent.recent.first())
        assertFalse("20" in recent.recent)
        assertEquals(221, recent.listening.size)
        assertEquals(2L, recent.listening["58"]?.count)
        assertEquals("00:00", musicTime(-1))
        assertEquals("01:01", musicTime(61_999))
        assertEquals("1:01:01", musicTime(3_661_000))
    }

    @Test
    fun librarySurvivesSerializationAndCoverRemoval() {
        val lib = MusicLibrary(mode = PlayMode.Shuffle, imageOnly = true).addGroup("夜晚", listOf("c", "b"))
            .customTitle("a", " 自定义 ").assign(EXCLUDED_MUSIC, listOf("b"), true)
            .recordPlay("a")
        val group = lib.groups.first().id
        val full = lib.copy(covers = mapOf(group to "group.jpg", WALLPAPER to "wall.jpg"))
        val decoded = Json.decodeFromString<MusicLibrary>(Json.encodeToString(full))
        assertEquals(full, decoded)
        assertEquals("自定义", decoded.names["a"])
        assertNull(decoded.customTitle("a", " ").names["a"])
        assertEquals(mapOf(WALLPAPER to "wall.jpg"), decoded.removeGroup(group).covers)
        assertEquals(MusicLibrary(), Json.decodeFromString<MusicLibrary>("{}"))
    }

    @Test
    fun downloadsUsePerPartIdsAndNeverRequireExtraction() {
        val entry = BiliDownloadEntryInfo(
            media_type = 2, has_dash_audio = true, is_completed = true, total_bytes = 50, downloaded_bytes = 50,
            title = "合集", cover = "", prefered_video_quality = 64, guessed_total_bytes = 50,
            total_time_milli = 3000, danmaku_count = 0, avid = 999,
            page_data = BiliDownloadEntryInfo.PageInfo(22, 1, part = "一", has_alias = false, tid = 1),
        )
        fun convert(value: BiliDownloadEntryInfo, path: String = "64/audio.m4s") =
            BiliDownloadEntryAndPathInfo("/download/999", "/download/999/1", value).musicTrack(path)
        assertNull(convert(entry.copy(is_completed = false)))
        val first = requireNotNull(convert(entry))
        val second = requireNotNull(convert(entry.copy(page_data = entry.page_data?.copy(cid = 33, page = 2))))
        assertNotEquals(first.id, second.id)
        assertEquals("一", first.title)
        assertEquals("合集", first.subtitle)
        assertTrue(first.playable)
        assertEquals(first.id, convert(entry, "80/audio.m4s")?.id)
        assertFalse(requireNotNull(convert(entry, "")).playable)
        assertEquals("合集", convert(entry.copy(page_data = null))?.title)
    }
}
