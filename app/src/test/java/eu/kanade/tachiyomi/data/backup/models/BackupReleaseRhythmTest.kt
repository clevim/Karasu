package eu.kanade.tachiyomi.data.backup.models

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.protobuf.ProtoBuf
import kotlinx.serialization.protobuf.ProtoNumber
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

@OptIn(ExperimentalSerializationApi::class)
class BackupReleaseRhythmTest {

    /** An entry as a backup from before the calendar's learning was carried wrote it. */
    @Serializable
    class Older(
        @ProtoNumber(1) val source: Long,
        @ProtoNumber(2) val url: String,
        @ProtoNumber(3) val title: String,
    )

    @Test
    fun `older backups read with no rhythm`() {
        val read = ProtoBuf.decodeFromByteArray(
            BackupManga.serializer(),
            ProtoBuf.encodeToByteArray(Older.serializer(), Older(1, "/a", "A")),
        )
        assertNull(read.releaseRhythm)
    }

    @Test
    fun `rhythm round trips, with and without a manual interval`() {
        listOf(
            BackupReleaseRhythm(1_000L, 604_800_000L, 86_400_000L, 7),
            BackupReleaseRhythm(2_000L, 1_209_600_000L, 3_600_000L, null),
        ).forEach { rhythm ->
            val manga = ProtoBuf.decodeFromByteArray(
                BackupManga.serializer(),
                ProtoBuf.encodeToByteArray(Older.serializer(), Older(1, "/a", "A")),
            )
            manga.releaseRhythm = rhythm
            val again = ProtoBuf.decodeFromByteArray(
                BackupManga.serializer(),
                ProtoBuf.encodeToByteArray(BackupManga.serializer(), manga),
            )
            assertEquals(rhythm, again.releaseRhythm)
        }
    }
}
