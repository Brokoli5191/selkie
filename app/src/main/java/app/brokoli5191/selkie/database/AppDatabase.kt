package app.brokoli5191.selkie.database

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import app.brokoli5191.selkie.database.objects.CommandTemplate
import app.brokoli5191.selkie.database.objects.CookieProfile
import app.brokoli5191.selkie.database.objects.DownloadedFile
import app.brokoli5191.selkie.database.objects.DownloadedVideoInfo
import app.brokoli5191.selkie.database.objects.OptionShortcut

@Database(
    entities =
        [
            DownloadedVideoInfo::class,
            DownloadedFile::class,
            CommandTemplate::class,
            CookieProfile::class,
            OptionShortcut::class,
        ],
    // 5 is where Selkie started. No older schema has ever been installed under its ID.
    version = 7,
    autoMigrations = [AutoMigration(from = 6, to = 7)],
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun history(): HistoryDao

    abstract fun commands(): CommandDao

    abstract fun cookieProfiles(): CookieProfileDao

    companion object {
        const val NAME = "app_database"

        fun open(context: Context, name: String = NAME): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, name)
                .addMigrations(FilesGetTheirOwnTable)
                .build()
    }
}
