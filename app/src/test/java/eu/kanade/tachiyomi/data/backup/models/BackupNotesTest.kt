package eu.kanade.tachiyomi.data.backup.models

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.protobuf.ProtoBuf
import kotlinx.serialization.protobuf.ProtoNumber
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

@OptIn(ExperimentalSerializationApi::class)
class BackupNotesTest {

    @Serializable
    class Mihon(
        @ProtoNumber(1) val source: Long,
        @ProtoNumber(2) val url: String,
        @ProtoNumber(110) val notes: String,
    )

    @Test
    fun `mihon notes read and page bookmarks round trip`() {
        val read = ProtoBuf.decodeFromByteArray(
            BackupManga.serializer(),
            ProtoBuf.encodeToByteArray(Mihon.serializer(), Mihon(1, "/a", "hi")),
        )
        assertEquals("hi", read.notes)

        read.pageBookmarks = listOf(BackupPageBookmark("/c1", 3, "n", 5))
        val again = ProtoBuf.decodeFromByteArray(
            BackupManga.serializer(),
            ProtoBuf.encodeToByteArray(BackupManga.serializer(), read),
        )
        assertEquals(read.pageBookmarks, again.pageBookmarks)
    }
}
