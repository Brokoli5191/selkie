package app.brokoli5191.selkie.gallery

import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okio.Buffer
import org.junit.rules.ExternalResource

/** Plays PyPI. The answers have the shape of the real ones, reduced to what matters here. */
class FakePyPi : ExternalResource() {
    private val server = MockWebServer()
    private val releases: MutableMap<String, List<Release>> = ConcurrentHashMap()
    private val files: MutableMap<String, ByteArray> = ConcurrentHashMap()

    /** The paths that were asked for. */
    val requests = CopyOnWriteArrayList<String>()

    /** Answers in place of PyPI unless it returns null. */
    @Volatile var intercept: (path: String) -> MockResponse? = { null }

    val address: String
        get() = server.url("").toString().removeSuffix("/")

    private class Release(
        val version: String,
        val requirements: List<String>,
        val python: String?,
        val files: List<String>,
        val yanked: Boolean,
        val sha256: String?,
    )

    /**
     * @param files only their names matter here, their content is a small wheel
     * @param sha256 a wrong one, or null for the right one
     */
    fun publish(
        name: String,
        version: String,
        requirements: List<String> = emptyList(),
        python: String? = ">=3.8",
        files: List<String> = listOf("${name.replace('-', '_')}-$version-py3-none-any.whl"),
        content: ByteArray = wheel("${name.replace('-', '_')}/__init__.py" to "# $version"),
        yanked: Boolean = false,
        sha256: String? = null,
    ) {
        files.forEach { this.files[it] = content }
        val release = Release(version, requirements, python, files, yanked, sha256)
        releases[name] = releases[name].orEmpty() + release
    }

    fun goOffline() = server.shutdown()

    private fun Release.toJson(name: String): JsonObject = buildJsonObject {
        putJsonObject("info") {
            put("name", name)
            put("version", version)
            put("requires_python", python)
            if (requirements.isEmpty()) put("requires_dist", JsonNull)
            else putJsonArray("requires_dist") { requirements.forEach(::add) }
        }
        putJsonArray("urls") {
            for (file in files) addJsonObject {
                val content = this@FakePyPi.files.getValue(file)
                put("filename", file)
                put("url", "$address/files/$file")
                put("size", content.size)
                put("yanked", yanked)
                putJsonObject("digests") { put("sha256", sha256 ?: sha256(content)) }
            }
        }
    }

    private fun index(name: String): JsonObject = buildJsonObject {
        putJsonArray("files") {
            for (release in releases.getValue(name)) for (file in release.files) addJsonObject {
                put("filename", file)
                put("requires-python", release.python)
            }
        }
    }

    private fun answer(path: String): MockResponse {
        val parts = path.trim('/').split('/')
        val name = parts.getOrNull(1).orEmpty()
        return when {
            parts[0] == "files" -> MockResponse().setBody(Buffer().write(files.getValue(name)))
            name !in releases -> MockResponse().setResponseCode(404)
            parts[0] == "simple" -> MockResponse().setBody(index(name).toString())
            parts.size == 3 ->
                MockResponse().setBody(releases.getValue(name).last().toJson(name).toString())
            else -> {
                val release = releases.getValue(name).first { it.version == parts[2] }
                MockResponse().setBody(release.toJson(name).toString())
            }
        }
    }

    override fun before() {
        server.dispatcher =
            object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    val path = request.path.orEmpty()
                    requests += path
                    return intercept(path) ?: answer(path)
                }
            }
        server.start()
    }

    override fun after() = goOffline()

    companion object {
        fun wheel(vararg files: Pair<String, String>): ByteArray {
            val bytes = ByteArrayOutputStream()
            ZipOutputStream(bytes).use { zip ->
                for ((name, content) in files) {
                    zip.putNextEntry(ZipEntry(name))
                    zip.write(content.toByteArray())
                }
            }
            return bytes.toByteArray()
        }

        private fun sha256(content: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(content).joinToString("") {
                "%02x".format(it)
            }
    }
}
