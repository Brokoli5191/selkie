package app.brokoli5191.selkie.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReleaseSelectorTest {

    private val installed = requireNotNull(AppVersion.parse("1.0.0"))
    private val s23 = listOf("arm64-v8a", "armeabi-v7a", "armeabi")

    private fun asset(name: String) =
        ReleaseAsset(name = name, size = 1, downloadUrl = "https://example.invalid/$name")

    private fun assets(version: String) =
        listOf("arm64-v8a", "armeabi-v7a", "universal", "x86", "x86_64").map {
            asset("Selkie-$version-$it.apk")
        } + asset("SHA256SUMS.txt")

    private fun release(
        version: String,
        preRelease: Boolean = "-" in version,
        draft: Boolean = false,
        assets: List<ReleaseAsset> = assets(version),
    ) =
        GitHubRelease(
            tagName = "v$version",
            preRelease = preRelease,
            draft = draft,
            assets = assets,
        )

    private fun select(
        vararg releases: GitHubRelease,
        installed: AppVersion = this.installed,
        includePreReleases: Boolean = false,
        abis: List<String> = s23,
    ) = ReleaseSelector.select(releases.toList(), installed, includePreReleases, abis)

    @Test
    fun `no release exists yet`() {
        assertNull(select())
    }

    @Test
    fun `offers the newest version, not the first one in the list`() {
        val update = select(release("1.0.1"), release("1.10.0"), release("1.9.0"))
        assertEquals("1.10.0", update?.version.toString())
    }

    @Test
    fun `offers nothing when the app is up to date or ahead`() {
        assertNull(select(release("1.0.0"), release("0.9.0")))
    }

    @Test
    fun `pre-releases only on request`() {
        val candidate = release("1.1.0-rc1")
        assertNull(select(candidate))
        assertEquals("1.1.0-rc1", select(candidate, includePreReleases = true)?.version.toString())
    }

    @Test
    fun `trusts the pre-release flag even without a suffix`() {
        assertNull(select(release("1.1.0", preRelease = true)))
    }

    @Test
    fun `a finished version replaces its own release candidate`() {
        val candidate = requireNotNull(AppVersion.parse("1.1.0-rc3"))
        assertEquals("1.1.0", select(release("1.1.0"), installed = candidate)?.version.toString())
    }

    @Test
    fun `skips drafts, unknown tags and releases without a fitting file`() {
        assertNull(select(release("1.1.0", draft = true)))
        assertNull(select(GitHubRelease(tagName = "nightly", assets = assets("nightly"))))
        assertNull(select(release("1.1.0", assets = emptyList())))
        assertNull(select(release("1.1.0", assets = listOf(asset("Selkie-1.1.0-x86.apk")))))
    }

    /** The release workflow gives its previews such a tag. They are an app of their own. */
    @Test
    fun `does not offer a preview for testing`() {
        val preview = release("1.1.0-rc1", preRelease = true).copy(tagName = "preview-1.1.0-rc1")

        assertNull(select(preview, includePreReleases = true))
    }

    @Test
    fun `picks the file for the preferred ABI`() {
        val assets = assets("1.1.0")
        fun pick(vararg abis: String) = ReleaseSelector.assetFor(assets, abis.toList())?.name

        assertEquals("Selkie-1.1.0-arm64-v8a.apk", pick("arm64-v8a", "armeabi-v7a", "armeabi"))
        assertEquals("Selkie-1.1.0-armeabi-v7a.apk", pick("armeabi-v7a", "armeabi"))
        assertEquals("Selkie-1.1.0-x86_64.apk", pick("x86_64", "arm64-v8a", "x86"))
        assertEquals("Selkie-1.1.0-x86.apk", pick("x86", "armeabi-v7a"))
    }

    @Test
    fun `x86 never gets the 64-bit file and falls back to universal`() {
        val withoutX86 = assets("1.1.0").filterNot { it.name.endsWith("-x86.apk") }
        assertEquals(
            "Selkie-1.1.0-universal.apk",
            ReleaseSelector.assetFor(withoutX86, listOf("x86"))?.name,
        )
    }

    @Test
    fun `reads the digest only when it is SHA-256`() {
        val asset = asset("a.apk")
        assertEquals("abc", asset.copy(digest = "sha256:abc").sha256)
        assertNull(asset.copy(digest = "sha512:abc").sha256)
        assertNull(asset.sha256)
    }
}
