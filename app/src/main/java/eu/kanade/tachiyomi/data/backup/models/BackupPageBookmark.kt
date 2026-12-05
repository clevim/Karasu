package eu.kanade.tachiyomi.data.backup.models

import kotlinx.serialization.Serializable
import kotlinx.serialization.protobuf.ProtoNumber

/** A page saved to come back to. The picture of it stays on the device. */
@Serializable
data class BackupPageBookmark(
    @ProtoNumber(1) var chapterUrl: String,
    @ProtoNumber(2) var page: Int,
    @ProtoNumber(3) var note: String = "",
    @ProtoNumber(4) var createdAt: Long = 0,
)
