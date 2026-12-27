package app.brokoli5191.selkie.database

import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import androidx.core.content.contentValuesOf
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import app.brokoli5191.selkie.media.MediaType

/** A post can have several files. Until now, every file was an entry of its own. */
internal object FilesGetTheirOwnTable : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `new_DownloadedVideoInfo` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `videoTitle` TEXT NOT NULL,
                `videoAuthor` TEXT NOT NULL,
                `videoUrl` TEXT NOT NULL,
                `thumbnailUrl` TEXT NOT NULL,
                `extractor` TEXT NOT NULL DEFAULT 'Unknown',
                `mediaId` TEXT NOT NULL DEFAULT '',
                `sharedUrl` TEXT NOT NULL DEFAULT '',
                `duration` INTEGER,
                `finishedAt` INTEGER NOT NULL DEFAULT 0,
                `taskId` TEXT,
                `missing` INTEGER NOT NULL DEFAULT 0
            )
            """,
        )
        db.execSQL(
            """
            INSERT INTO `new_DownloadedVideoInfo`
                (`id`, `videoTitle`, `videoAuthor`, `videoUrl`, `thumbnailUrl`, `extractor`)
            SELECT `id`, `videoTitle`, `videoAuthor`, `videoUrl`, `thumbnailUrl`, `extractor`
            FROM `DownloadedVideoInfo`
            """,
        )
        val files =
            db.query("SELECT `id`, `videoPath` FROM `DownloadedVideoInfo` ORDER BY `id`").use {
                buildList { while (it.moveToNext()) add(it.getInt(0) to it.getString(1)) }
            }
        db.execSQL("DROP TABLE `DownloadedVideoInfo`")
        db.execSQL("ALTER TABLE `new_DownloadedVideoInfo` RENAME TO `DownloadedVideoInfo`")
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `DownloadedFile` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `entryId` INTEGER NOT NULL,
                `path` TEXT NOT NULL,
                `type` TEXT NOT NULL,
                `size` INTEGER NOT NULL DEFAULT 0,
                FOREIGN KEY(`entryId`) REFERENCES `DownloadedVideoInfo`(`id`)
                    ON UPDATE NO ACTION ON DELETE CASCADE
            )
            """,
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_DownloadedFile_entryId` " +
                "ON `DownloadedFile` (`entryId`)",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_DownloadedFile_path` ON `DownloadedFile` (`path`)",
        )
        for ((entry, path) in files) {
            val type = MediaType.ofFile(Uri.decode(path)) ?: MediaType.Video
            db.insert(
                "DownloadedFile",
                SQLiteDatabase.CONFLICT_ABORT,
                contentValuesOf("entryId" to entry, "path" to path, "type" to type.name),
            )
        }
    }
}
