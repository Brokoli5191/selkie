package app.brokoli5191.selkie.gallery

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PackageVersionTest {
    private fun version(text: String) = PackageVersion.parse(text)!!

    private fun assertRange(range: String, fits: List<String>, tooMuch: List<String>) {
        val parsed = VersionRange.parse(range)!!
        fits.forEach { assertTrue("$it in $range", version(it) in parsed) }
        tooMuch.forEach { assertFalse("$it in $range", version(it) in parsed) }
    }

    @Test
    fun `numbers count, not letters`() {
        val sorted = listOf("0.9", "1.2", "1.2.1", "1.10", "2.0", "2026.12.25")

        assertEquals(sorted, sorted.reversed().map(::version).sorted().map { it.toString() })
        assertEquals(version("2.0"), version("2"))
        assertEquals(version("2.0").hashCode(), version("2").hashCode())
        assertEquals(version("1.4"), version("v1.4"))
    }

    @Test
    fun `only final releases are versions`() {
        listOf("3.0.0rc1", "2.0b2", "1.0.dev3", "1.0.post1", "1!2.0", "", "x").forEach {
            assertNull(it, PackageVersion.parse(it))
        }
    }

    @Test
    fun `understands the ranges that packages write`() {
        assertRange("<3,>=1.26", listOf("1.26", "1.26.20", "2.9"), listOf("1.25.9", "3.0", "3"))
        assertRange(">=3.8", listOf("3.8", "3.12.11"), listOf("3.7.17", "2.7"))
        assertRange("~=1.4.2", listOf("1.4.2", "1.4.9"), listOf("1.4.1", "1.5", "2.0"))
        assertRange("~=1.4", listOf("1.4", "1.9.3"), listOf("1.3", "2.0"))
        assertRange("==2.*", listOf("2.0", "2.7.1"), listOf("1.9", "3.0"))
        assertRange("!=1.5.7", listOf("1.5.6", "1.5.8"), listOf("1.5.7"))
        assertRange(
            ">=2.7, !=3.0.*, !=3.1.*",
            listOf("2.7", "3.2", "3.12.11"),
            listOf("3.0", "3.0.4", "3.1.5", "2.6"),
        )
        assertRange("", listOf("0.1", "99"), emptyList())
    }

    @Test
    fun `a range that makes no sense is no range`() {
        listOf(">=3.8;", "3.8", ">=banana", "=>3", "<3.*").forEach {
            assertNull(it, VersionRange.parse(it))
        }
    }
}
