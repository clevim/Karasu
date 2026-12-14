package eu.kanade.tachiyomi.data.backup.models

import eu.kanade.tachiyomi.data.database.models.ChapterImpl
import eu.kanade.tachiyomi.data.database.models.MangaImpl
import eu.kanade.tachiyomi.data.database.models.TrackImpl
import eu.kanade.tachiyomi.data.database.models.readingModeType
import eu.kanade.tachiyomi.data.library.CustomMangaManager
import eu.kanade.tachiyomi.domain.manga.models.Manga
import eu.kanade.tachiyomi.source.model.UpdateStrategy
import eu.kanade.tachiyomi.source.model.memoToString
import eu.kanade.tachiyomi.source.model.toMemo
import kotlinx.serialization.Serializable
import kotlinx.serialization.protobuf.ProtoNumber
import karasu.domain.library.custom.model.CustomMangaInfo

@Suppress("DEPRECATION")
@Serializable
data class BackupManga(
    // in 1.x some of these values have different names
    @ProtoNumber(1) var source: Long,
    // url is called key in 1.x
    @ProtoNumber(2) var url: String,
    @ProtoNumber(3) var title: String = "",
    @ProtoNumber(4) var artist: String? = null,
    @ProtoNumber(5) var author: String? = null,
    @ProtoNumber(6) var description: String? = null,
    @ProtoNumber(7) var genre: List<String> = emptyList(),
    @ProtoNumber(8) var status: Int = 0,
    // thumbnailUrl is called cover in 1.x
    @ProtoNumber(9) var thumbnailUrl: String? = null,
    // @ProtoNumber(10) val customCover: String = "", 1.x value, not used in 0.x
    // @ProtoNumber(11) val lastUpdate: Long = 0, 1.x value, not used in 0.x
    // @ProtoNumber(12) val lastInit: Long = 0, 1.x value, not used in 0.x
    @ProtoNumber(13) var dateAdded: Long = 0,
    @ProtoNumber(14) var viewer: Int = 0, // Replaced by viewer_flags
    // @ProtoNumber(15) val flags: Int = 0, 1.x value, not used in 0.x
    @ProtoNumber(16) var chapters: List<BackupChapter> = emptyList(),
    @ProtoNumber(17) var categories: List<Int> = emptyList(),
    @ProtoNumber(18) var tracking: List<BackupTracking> = emptyList(),
    // Bump by 100 for values that are not saved/implemented in 1.x but are used in 0.x
    @ProtoNumber(100) var favorite: Boolean = true,
    @ProtoNumber(101) var chapterFlags: Int = 0,
    @ProtoNumber(102) var brokenHistory: List<BrokenBackupHistory> = emptyList(),
    @ProtoNumber(103) var viewer_flags: Int? = null,
    @ProtoNumber(104) var history: List<BackupHistory> = emptyList(),
    @ProtoNumber(105) var updateStrategy: UpdateStrategy = UpdateStrategy.ALWAYS_UPDATE,
    @ProtoNumber(108) var excludedScanlators: List<String> = emptyList(),
    /** The user's notes on the entry, under Mihon's number so they carry both ways. */
    @ProtoNumber(110) var notes: String = "",

    // SY specific values
    @ProtoNumber(602) var customStatus: Int = 0,

    // J2K specific values
    @ProtoNumber(800) var customTitle: String? = null,
    @ProtoNumber(801) var customArtist: String? = null,
    @ProtoNumber(802) var customAuthor: String? = null,
    // skipping 803 due to using duplicate value in previous builds
    @ProtoNumber(804) var customDescription: String? = null,
    @ProtoNumber(805) var customGenre: List<String>? = null,
    @ProtoNumber(806) var mergedSources: List<BackupMergedSource> = emptyList(),
    /**
     * The source's own metadata for this row (extensions-lib 1.6 `memo`).
     *
     * Carried through the backup because some sources cannot fetch anything without it: dropping
     * it here meant a restore put back chapters that could not be opened until every series had
     * been refreshed by hand — the very failure the memo column was added to stop.
     */
    @ProtoNumber(807) var memo: String = "{}",
    /**
     * What MangaBaka and the trackers found about the entry, as the JSON `manga_extras` holds.
     * Carried with the entry rather than as a preference keyed by its id, which a restore onto a
     * fresh install gives a new value.
     */
    @ProtoNumber(808) var extras: String? = null,
    @ProtoNumber(809) var pageBookmarks: List<BackupPageBookmark> = emptyList(),
    /** When [notes] last changed, 0 if never. */
    @ProtoNumber(810) var notesUpdatedAt: Long = 0,
    /**
     * The release calendar's learning for the entry. Absent in backups from before it was
     * carried, which restore as they always did: the calendar learns again from the chapters.
     */
    @ProtoNumber(811) var releaseRhythm: BackupReleaseRhythm? = null,
) {
    fun getMangaImpl(): MangaImpl {
        return MangaImpl(
            source = this.source,
            url = this.url,
        ).apply {
            title = this@BackupManga.title
            artist = this@BackupManga.artist
            author = this@BackupManga.author
            description = this@BackupManga.description
            genre = this@BackupManga.genre.joinToString()
            status = this@BackupManga.status
            thumbnail_url = this@BackupManga.thumbnailUrl
            favorite = this@BackupManga.favorite
            date_added = this@BackupManga.dateAdded
            viewer_flags = (
                this@BackupManga.viewer_flags
                    ?: this@BackupManga.viewer
                ).takeIf { it != 0 }
                ?: -1
            chapter_flags = this@BackupManga.chapterFlags
            update_strategy = this@BackupManga.updateStrategy
            memo = this@BackupManga.memo.toMemo()
        }
    }

    fun getChaptersImpl(): List<ChapterImpl> {
        return chapters.map {
            it.toChapterImpl()
        }
    }

    fun getCustomMangaInfo(): CustomMangaInfo? {
        if (customTitle != null ||
            customArtist != null ||
            customAuthor != null ||
            customDescription != null ||
            customGenre != null ||
            customStatus != 0
        ) {
            return CustomMangaInfo(
                mangaId= 0L,
                title = customTitle,
                author = customAuthor,
                artist = customArtist,
                description = customDescription,
                genre = customGenre?.joinToString(),
                status = customStatus,
            )
        }
        return null
    }

    fun getTrackingImpl(): List<TrackImpl> {
        return tracking.map {
            it.getTrackingImpl()
        }
    }

    companion object {
        fun copyFrom(manga: Manga, excludedScanlators: Set<String>, customMangaManager: CustomMangaManager?): BackupManga {
            return BackupManga(
                url = manga.url,
                title = manga.originalTitle,
                artist = manga.originalArtist,
                author = manga.originalAuthor,
                description = manga.originalDescription,
                genre = manga.getOriginalGenres() ?: emptyList(),
                status = manga.originalStatus,
                thumbnailUrl = manga.thumbnail_url,
                favorite = manga.favorite,
                source = manga.source,
                dateAdded = manga.date_added,
                viewer = manga.readingModeType,
                viewer_flags = manga.viewer_flags.takeIf { it != -1 } ?: 0,
                chapterFlags = manga.chapter_flags,
                updateStrategy = manga.update_strategy,
                excludedScanlators = excludedScanlators.toList(),
                memo = manga.memo.memoToString(),
            ).also { backupManga ->
                customMangaManager?.getManga(manga)?.let {
                    backupManga.customTitle = it.title
                    backupManga.customArtist = it.artist
                    backupManga.customAuthor = it.author
                    backupManga.customDescription = it.description
                    backupManga.customGenre = it.getGenres()
                    backupManga.customStatus = it.status
                }
            }
        }
    }
}
