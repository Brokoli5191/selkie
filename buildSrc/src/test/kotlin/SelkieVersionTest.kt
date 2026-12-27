import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class SelkieVersionTest {

    @Test
    fun `version codes follow the documented formula`() {
        assertEquals((1 * 1_000_000 + 99) * 10, SelkieVersion("1.0.0").code)
        assertEquals((1 * 1_000_000 + 1) * 10, SelkieVersion("1.0.0-rc1").code)
        assertEquals(
            (2 * 1_000_000 + 13 * 10_000 + 4 * 100 + 99) * 10,
            SelkieVersion("2.13.4").code,
        )
    }

    @Test
    fun `every ABI has its own code and universal is the lowest`() {
        val version = SelkieVersion("1.0.0")
        assertEquals(version.code, version.codeFor(null))
        assertEquals(version.code + 1, version.codeFor("armeabi-v7a"))
        assertEquals(version.code + 2, version.codeFor("arm64-v8a"))
        assertEquals(version.code + 3, version.codeFor("x86"))
        assertEquals(version.code + 4, version.codeFor("x86_64"))
    }

    @Test
    fun `codes grow with every release, across ABIs`() {
        val releases = listOf("0.1.0", "1.0.0-rc1", "1.0.0-rc2", "1.0.0", "1.0.1", "1.1.0", "2.0.0")
        releases.map(::SelkieVersion).zipWithNext { older, newer ->
            assertTrue(older.codeFor("x86_64") < newer.codeFor(null), "${older.name} < ${newer.name}")
        }
    }

    @Test
    fun `rejects names that are not a version or do not fit`() {
        val names =
            listOf("", "1.0", "v1.0.0", "1.0.0-beta1", "1.0.0-rc", "1.0.0-rc0", "1.0.0-rc99") +
                listOf("1.100.0", "210.0.0", "01.0.0", "1.08.0", "1.0.00", "1.0.0-rc01")
        for (name in names) {
            assertFailsWith<IllegalArgumentException>(name) { SelkieVersion(name) }
        }
    }
}
