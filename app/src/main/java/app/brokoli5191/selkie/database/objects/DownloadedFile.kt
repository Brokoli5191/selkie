package app.brokoli5191.selkie.database.objects

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import app.brokoli5191.selkie.media.MediaType

/** One of the files of a [DownloadedVideoInfo]. */
@Entity(
    foreignKeys =
        [
            ForeignKey(
                entity = DownloadedVideoInfo::class,
                parentColumns = ["id"],
                childColumns = ["entryId"],
                onDelete = ForeignKey.CASCADE,
            ),
        ],
    indices = [Index("entryId"), Index("path")],
)
data class DownloadedFile(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val entryId: Int,
    /** A path, or a `content:` link if the file is on an SD card. */
    val path: String,
    val type: MediaType,
    /** In bytes, or 0 if nobody knows. */
    @ColumnInfo(defaultValue = "0") val size: Long = 0,
)
