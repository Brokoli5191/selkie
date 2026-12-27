package app.brokoli5191.selkie

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers.ClassParameter
import org.robolectric.util.ReflectionHelpers.callConstructor
import org.robolectric.util.ReflectionHelpers.callInstanceMethod
import org.robolectric.util.ReflectionHelpers.setField
import org.w3c.dom.Element

/** Logins belong to one phone, and only the user may take them to another one. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class AndroidBackupTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    /** Android asks the context for the storage that needs the PIN of the phone. */
    private val home =
        callInstanceMethod<Context>(context, "createCredentialProtectedStorageContext")
            .dataDir
            .canonicalPath

    /** All folders and files that leave the phone, in the words of Android itself. */
    private fun takenAlong(destination: Int): Set<String> {
        // Robolectric reads only the older one of the two attributes from the manifest.
        setField(context.applicationInfo, "dataExtractionRulesRes", R.xml.data_extraction_rules)
        val scheme =
            callConstructor(
                Class.forName("android.app.backup.FullBackup\$BackupScheme"),
                ClassParameter.from(Context::class.java, context),
                ClassParameter.from(Int::class.java, destination),
            )
        val paths =
            callInstanceMethod<Map<String, Set<Any>>>(
                scheme,
                "maybeParseAndGetCanonicalIncludePaths",
            )
        return paths.values
            .flatten()
            .map { callInstanceMethod<String>(it, "getPath").removePrefix("$home/") }
            .toSet()
    }

    private val harmless =
        setOf("databases/app_database", "databases/app_database-journal") +
            setOf("databases/app_database-wal", "files/mmkv", "files/archive.txt")

    @Test
    fun `nothing but these files gets into the cloud or onto the next phone`() {
        assertEquals("cloud", harmless, takenAlong(destination = 0))
        assertEquals("next phone", harmless, takenAlong(destination = 1))
    }

    @Test
    fun `the manifest names the rules`() {
        val application = parse("AndroidManifest.xml").getElementsByTagName("application").item(0)
        fun attribute(name: String) = (application as Element).getAttribute("android:$name")

        assertEquals("@xml/data_extraction_rules", attribute("dataExtractionRules"))
        assertEquals("@xml/backup_rules", attribute("fullBackupContent"))
    }

    private fun parse(file: String): Element =
        DocumentBuilderFactory.newInstance()
            .newDocumentBuilder()
            .parse(File("src/main/$file"))
            .documentElement

    /** The entries of a file for Android 11 and older. */
    private fun entries(file: String): List<Triple<String, String, String>> {
        val nodes = parse("res/$file").getElementsByTagName("*")
        return (0 until nodes.length).map {
            val entry = nodes.item(it) as Element
            assertEquals("include", entry.tagName)
            Triple(
                entry.getAttribute("domain"),
                entry.getAttribute("path"),
                entry.getAttribute("requireFlags"),
            )
        }
    }

    // The settings can hold the password of a proxy, and there can be others in the commands.
    @Test
    fun `older versions take most things along only if nobody else can read them`() {
        val always = listOf(Triple("file", "archive.txt", ""))

        assertEquals(always, entries("xml/backup_rules.xml"))
        assertEquals(
            always +
                Triple("database", "app_database", "clientSideEncryption") +
                Triple("database", "app_database", "deviceToDeviceTransfer") +
                Triple("file", "mmkv", "clientSideEncryption") +
                Triple("file", "mmkv", "deviceToDeviceTransfer"),
            entries("xml-v28/backup_rules.xml"),
        )
    }
}
