package app.brokoli5191.selkie.database

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.core.content.contentValuesOf
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.selkie.database.objects.CommandTemplate
import app.brokoli5191.selkie.database.objects.CookieProfile
import app.brokoli5191.selkie.database.objects.DownloadedFile
import app.brokoli5191.selkie.database.objects.DownloadedVideoInfo
import app.brokoli5191.selkie.media.MediaType
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MigrationTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    /** Creates the database just as the old app did, and lets the new one open it. */
    private fun upgrade(
        from: Int = 5,
        old: SQLiteDatabase.() -> Unit,
        check: suspend AppDatabase.() -> Unit,
    ) = runTest {
        val file = context.getDatabasePath(AppDatabase.NAME)
        checkNotNull(file.parentFile).mkdirs()
        SQLiteDatabase.openOrCreateDatabase(file, null).use { database ->
            database.createVersion(from)
            database.old()
        }
        val database = AppDatabase.open(context)
        try {
            database.check()
        } finally {
            database.close()
        }
    }

    /** Room writes a description of every version into the repository. */
    private fun SQLiteDatabase.createVersion(number: Int) {
        val schema = File("schemas/${AppDatabase::class.java.name}/$number.json").readText()
        val description = Json.parseToJsonElement(schema).jsonObject.getValue("database").jsonObject
        for (table in description.getValue("entities").jsonArray.map { it.jsonObject }) {
            val name = table.text("tableName")
            val indices = table["indices"]?.jsonArray.orEmpty().map { it.jsonObject }
            for (part in listOf(table) + indices) {
                execSQL(part.text("createSql").replace("\${TABLE_NAME}", name))
            }
        }
        // They store the hash that Room compares with its own.
        description.getValue("setupQueries").jsonArray.forEach { execSQL(it.jsonPrimitive.content) }
        version = number
    }

    private fun JsonObject.text(name: String) = getValue(name).jsonPrimitive.content

    private fun SQLiteDatabase.addDownload(id: Int, title: String, path: String) {
        insertOrThrow(
            "DownloadedVideoInfo",
            null,
            contentValuesOf(
                "id" to id,
                "videoTitle" to title,
                "videoAuthor" to "Uploader of $id",
                "videoUrl" to "https://example.com/watch?v=$id",
                "thumbnailUrl" to "https://example.com/$id.jpg",
                "videoPath" to path,
                "extractor" to "Youtube",
            ),
        )
    }

    private fun entry(id: Int, title: String, path: String, type: MediaType, fileId: Int) =
        StoredEntry(
            info =
                DownloadedVideoInfo(
                    id = id,
                    videoTitle = title,
                    videoAuthor = "Uploader of $id",
                    videoUrl = "https://example.com/watch?v=$id",
                    thumbnailUrl = "https://example.com/$id.jpg",
                    extractor = "Youtube",
                ),
            files = listOf(DownloadedFile(id = fileId, entryId = id, path = path, type = type)),
        )

    @Test
    fun `every download gets a file of its own in version 6`() {
        val video = "/storage/emulated/0/Download/Selkie/Otters.mp4"
        val song = "content://com.android.externalstorage.documents/document/A%2FLanterns.m4a"
        val title = """"Don't" -- it's a \ 'test'; 🦭"""

        upgrade(
            old = {
                addDownload(1, "Otters", video)
                addDownload(2, "Lanterns", song)
                addDownload(5, "Without a path", "")
                addDownload(9, title, "/storage/emulated/0/Download/$title.mkv")
            },
        ) {
            assertEquals(
                listOf(
                    entry(9, title, "/storage/emulated/0/Download/$title.mkv", MediaType.Video, 4),
                    entry(5, "Without a path", "", MediaType.Video, 3),
                    entry(2, "Lanterns", song, MediaType.Audio, 2),
                    entry(1, "Otters", video, MediaType.Video, 1),
                ),
                history().all().first(),
            )
        }
    }

    @Test
    fun `a new download finds its place after the old ones`() =
        upgrade(old = { addDownload(9, "Otters", "/Otters.mp4") }) {
            val info =
                DownloadedVideoInfo(
                    videoTitle = "New",
                    videoAuthor = "",
                    videoUrl = "",
                    thumbnailUrl = "",
                    extractor = "",
                    finishedAt = 1,
                )
            history().add(StoredEntry(info, emptyList()))

            assertEquals(listOf(10, 9), history().all().first().map { it.info.id })
            history().delete(listOf(9))
            assertEquals(listOf(10), history().all().first().map { it.info.id })
            assertEquals(0, history().fileCount(9))
        }

    @Test
    fun `nothing was live before version 7`() {
        val add =
            "INSERT INTO DownloadedVideoInfo (id, videoTitle, videoAuthor, videoUrl, " +
                "thumbnailUrl, mediaId, duration, missing) " +
                "VALUES (3, 'Otters', 'Mira', 'https://example.com/3', '', 'three', 60, 1)"
        upgrade(from = 6, old = { execSQL(add) }) {
            val entry = history().all().first().single().info

            assertEquals(
                DownloadedVideoInfo(
                    id = 3,
                    videoTitle = "Otters",
                    videoAuthor = "Mira",
                    videoUrl = "https://example.com/3",
                    thumbnailUrl = "",
                    extractor = "Unknown",
                    mediaId = "three",
                    duration = 60,
                    missing = 1,
                    isLive = false,
                ),
                entry,
            )
        }
    }

    @Test
    fun `an empty history stays empty`() =
        upgrade(old = {}) { assertEquals(emptyList<StoredEntry>(), history().all().first()) }

    @Test
    fun `everything else is still there`() =
        upgrade(
            old = {
                execSQL("INSERT INTO CommandTemplate VALUES (3, 'Songs', '-x --audio-quality 0')")
                execSQL("INSERT INTO CookieProfile VALUES (4, 'https://example.com', 'a=b')")
                execSQL("INSERT INTO OptionShortcut VALUES (6, '--no-mtime')")
            },
        ) {
            assertEquals(
                listOf(CommandTemplate(3, "Songs", "-x --audio-quality 0")),
                commands().templates().first(),
            )
            assertEquals(
                listOf(CookieProfile(4, "https://example.com", "a=b")),
                cookieProfiles().all().first(),
            )
            assertEquals(listOf("--no-mtime"), commands().shortcuts().first().map { it.option })
        }
}
