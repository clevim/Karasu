package eu.kanade.tachiyomi.data.backup.models

import kotlinx.serialization.Serializable
import kotlinx.serialization.protobuf.ProtoNumber

/**
 * What the release calendar learned about an entry: when the next chapter is expected, the usual
 * gap, how far either side it lands, and the gap the reader set by hand, if any. Times in ms.
 */
@Serializable
data class BackupReleaseRhythm(
    @ProtoNumber(1) var nextRelease: Long = 0,
    @ProtoNumber(2) var interval: Long = 0,
    @ProtoNumber(3) var spread: Long = 0,
    @ProtoNumber(4) var manualIntervalDays: Int? = null,
)
