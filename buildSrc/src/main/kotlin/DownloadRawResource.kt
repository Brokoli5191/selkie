import java.net.URI
import java.security.MessageDigest
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.TaskAction

/** Downloads a file, checks it and turns it into the raw resource [resourceName]. */
@CacheableTask
abstract class DownloadRawResource : DefaultTask() {
    @get:Input abstract val url: Property<String>
    @get:Input abstract val sha256: Property<String>
    @get:Input abstract val resourceName: Property<String>
    @get:OutputDirectory abstract val outputDirectory: DirectoryProperty

    @TaskAction
    fun download() {
        val content = URI(url.get()).toURL().openStream().use { it.readBytes() }
        val actual =
            MessageDigest.getInstance("SHA-256").digest(content).joinToString("") {
                "%02x".format(it)
            }
        if (actual != sha256.get()) {
            throw GradleException("${url.get()} has the SHA-256 $actual, not ${sha256.get()}")
        }
        outputDirectory.file("raw/${resourceName.get()}").get().asFile.run {
            parentFile.mkdirs()
            writeBytes(content)
        }
    }
}
