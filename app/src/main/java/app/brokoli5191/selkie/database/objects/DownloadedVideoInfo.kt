package app.brokoli5191.selkie.database.objects

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Something that was downloaded, whether it is a video, a song or a post with pictures. The name is
 * older than the last two. What came of it is in [DownloadedFile].
 */
@Entity
data class DownloadedVideoInfo(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val videoTitle: String,
    val videoAuthor: String,
    /** The page of the video, whatever link led to it. */
    val videoUrl: String,
    val thumbnailUrl: String,
    @ColumnInfo(defaultValue = "Unknown") val extractor: String,
    /** The ID that the website uses, unique together with [extractor] unless that is "Generic". */
    @ColumnInfo(defaultValue = "") val mediaId: String = "",
    /** The link as it was shared, for example a short one. */
    @ColumnInfo(defaultValue = "") val sharedUrl: String = "",
    /** In seconds. */
    val duration: Int? = null,
    /** In milliseconds since 1970, or 0 if nobody knows. */
    @ColumnInfo(defaultValue = "0") val finishedAt: Long = 0,
    /** The task in the queue that did it. */
    val taskId: String? = null,
    /** How many files of a post could not be downloaded. */
    @ColumnInfo(defaultValue = "0") val missing: Int = 0,
    /** Whether it was recorded while it was live. */
    @ColumnInfo(defaultValue = "0") val isLive: Boolean = false,
)
