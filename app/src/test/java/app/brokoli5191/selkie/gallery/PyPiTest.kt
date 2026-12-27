package app.brokoli5191.selkie.gallery

import app.brokoli5191.selkie.update.UpdateProblem
import java.io.IOException
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class PyPiTest {
    @get:Rule val pyPi = FakePyPi()

    private val python = PackageVersion.parse("3.12.11")!!

    private fun resolve(vararg packages: String): Map<String, String> = runBlocking {
        PyPi(OkHttpClient(), pyPi.address).resolve(packages.asList(), python).associate {
            it.name to it.version
        }
    }

    private fun publishAll() {
        pyPi.publish(
            "gallery-dl",
            "1.32.23",
            listOf("requests>=2.11.0", "yt-dlp; extra == \"video\""),
        )
        pyPi.publish(
            "requests",
            "2.34.2",
            listOf(
                "charset_normalizer<4,>=2",
                "idna<4,>=2.5",
                "urllib3<3,>=1.26",
                "certifi>=2023.5.7",
                "PySocks!=1.5.7,>=1.5.6; extra == \"socks\"",
            ),
        )
        pyPi.publish(
            "charset-normalizer",
            "3.5.0",
            files =
                listOf(
                    "charset_normalizer-3.5.0-cp312-cp312-manylinux_2_17_aarch64.whl",
                    "charset_normalizer-3.5.0-py3-none-any.whl",
                    "charset_normalizer-3.5.0.tar.gz",
                ),
        )
        pyPi.publish("idna", "3.12")
        pyPi.publish("urllib3", "2.7.0")
        pyPi.publish("certifi", "2026.11.12", files = listOf("certifi-2026.11.12-py3-none-any.whl"))
        pyPi.publish(
            "pysocks",
            "1.7.1",
            python = ">=2.7, !=3.0.*, !=3.1.*",
            files = listOf("PySocks-1.7.1-py3-none-any.whl"),
        )
    }

    @Test
    fun `finds everything that gallery-dl needs`() {
        publishAll()

        assertEquals(
            mapOf(
                "gallery-dl" to "1.32.23",
                "pysocks" to "1.7.1",
                "requests" to "2.34.2",
                "charset-normalizer" to "3.5.0",
                "idna" to "3.12",
                "urllib3" to "2.7.0",
                "certifi" to "2026.11.12",
            ),
            resolve("gallery-dl", "PySocks"),
        )
        // The newest versions fit together, so one question for each of them is enough.
        assertEquals(7, pyPi.requests.size)
    }

    @Test
    fun `takes the file without machine code`() {
        publishAll()

        val wheel = runBlocking {
            PyPi(OkHttpClient(), pyPi.address)
                .resolve(listOf("charset-normalizer"), python)
                .single()
        }

        assertTrue(wheel.url, wheel.url.endsWith("/charset_normalizer-3.5.0-py3-none-any.whl"))
        assertTrue(wheel.size > 0)
        assertEquals(64, wheel.sha256.length)
    }

    @Test
    fun `goes back to a version that the others can work with`() {
        pyPi.publish("requests", "2.34.2", listOf("urllib3<3,>=1.26"))
        listOf("1.25", "2.6.3", "2.10.0", "3.0.0").forEach { pyPi.publish("urllib3", it) }

        assertEquals(mapOf("requests" to "2.34.2", "urllib3" to "2.10.0"), resolve("requests"))
    }

    @Test
    fun `goes back to a version for this Python`() {
        pyPi.publish("idna", "3.11", python = ">=3.8")
        pyPi.publish("idna", "3.12", python = ">=3.9")
        pyPi.publish("idna", "4.0", python = ">=3.13")

        assertEquals(mapOf("idna" to "3.12"), resolve("idna"))
    }

    @Test
    fun `leaves out versions that were withdrawn or are not finished`() {
        pyPi.publish("idna", "3.11")
        pyPi.publish("idna", "3.12", yanked = true)
        pyPi.publish("idna", "3.13", files = listOf("idna-3.13.tar.gz"))
        pyPi.publish("idna", "4.0rc1")

        assertEquals(mapOf("idna" to "3.11"), resolve("idna"))
    }

    @Test
    fun `a requirement that comes later can change an earlier choice`() {
        pyPi.publish("a", "1.0", listOf("c", "b"))
        pyPi.publish("b", "1.0", listOf("c<2"))
        pyPi.publish("c", "1.9")
        pyPi.publish("c", "2.0")

        assertEquals(mapOf("a" to "1.0", "b" to "1.0", "c" to "1.9"), resolve("a"))
    }

    @Test
    fun `says so if nothing fits together`() {
        pyPi.publish("requests", "2.34.2", listOf("urllib3<2"))
        pyPi.publish("urllib3", "2.7.0")

        val error = assertThrows(IOException::class.java) { resolve("requests") }

        assertEquals("There is no version of urllib3 that fits Python 3.12.11", error.message)
    }

    @Test
    fun `a broken answer is an error like a missing one`() {
        fun problem() = UpdateProblem.of(failureOf { resolve("gallery-dl") })
        assertEquals(UpdateProblem.Refused, problem())

        publishAll()
        pyPi.intercept = { MockResponse().setBody("<html>Sign in to this hotspot</html>") }
        assertEquals(UpdateProblem.Damaged, problem())

        pyPi.goOffline()
        assertEquals(UpdateProblem.Offline, problem())
    }

    private fun failureOf(block: () -> Unit): IOException =
        assertThrows(IOException::class.java) { block() }
}
