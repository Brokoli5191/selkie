package app.brokoli5191.selkie.update

import app.brokoli5191.selkie.update.AppVersion.Stage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppVersionTest {

    private fun version(text: String) = requireNotNull(AppVersion.parse(text)) { text }

    @Test
    fun `parses stable versions and release candidates in every spelling`() {
        assertEquals(AppVersion(1, 0, 0), version("1.0.0"))
        assertEquals(AppVersion(1, 0, 0), version("v1.0.0"))
        assertEquals(AppVersion(1, 2, 3, Stage.ReleaseCandidate, 4), version("1.2.3-rc4"))
        assertEquals(AppVersion(1, 2, 3, Stage.ReleaseCandidate, 4), version("V1.2.3-rc.4"))
        assertEquals(AppVersion(2, 0, 0, Stage.Alpha, 5), version("2.0.0-alpha.5"))
        assertEquals(AppVersion(2, 0, 0, Stage.Beta, 1), version(" 2.0.0-beta1\n"))
    }

    @Test
    fun `ignores the suffix of the debug build type`() {
        assertEquals(version("1.0.0"), version("1.0.0-debug"))
        assertEquals(version("1.0.0-rc2"), version("1.0.0-rc2-debug"))
    }

    @Test
    fun `rejects what is not a version`() {
        for (text in
            listOf("", "nightly", "1.0", "1.0.0.0", "1.0.0-foo1", "Selkie 1.0.0", "1.0.0-rc")) {
            assertNull(text, AppVersion.parse(text))
        }
        assertNull(AppVersion.parse(null))
    }

    @Test
    fun `orders versions the way releases follow each other`() {
        val ordered =
            listOf(
                    "0.9.9",
                    "1.0.0-alpha1",
                    "1.0.0-beta1",
                    "1.0.0-rc1",
                    "1.0.0-rc2",
                    "1.0.0-rc10",
                    "1.0.0",
                    "1.0.1",
                    "1.1.0-rc1",
                    "1.1.0",
                    "1.10.0",
                    "2.0.0",
                )
                .map(::version)

        assertEquals(ordered, ordered.shuffled().sorted())
        ordered.zipWithNext { older, newer -> assertTrue("$older < $newer", older < newer) }
    }

    @Test
    fun `knows which versions are pre-releases`() {
        assertTrue(version("1.0.0-rc1").isPreRelease)
        assertFalse(version("1.0.0").isPreRelease)
    }

    @Test
    fun `prints what it parsed`() {
        for (text in listOf("1.0.0", "1.0.0-rc1", "2.3.4-beta12")) {
            assertEquals(text, version(text).toString())
        }
    }
}
