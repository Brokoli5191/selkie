package app.brokoli5191.selkie.update

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** The part of GitHub's release object that the updater needs. */
@Serializable
data class GitHubRelease(
    @SerialName("tag_name") val tagName: String,
    val name: String? = null,
    val body: String? = null,
    val draft: Boolean = false,
    @SerialName("prerelease") val preRelease: Boolean = false,
    @SerialName("html_url") val htmlUrl: String? = null,
    val assets: List<ReleaseAsset> = emptyList(),
) {
    val version: AppVersion?
        get() = AppVersion.parse(tagName)
}

@Serializable
data class ReleaseAsset(
    val name: String,
    val size: Long = 0,
    /** `sha256:<hex>`, missing for files that were uploaded before GitHub computed digests. */
    val digest: String? = null,
    @SerialName("browser_download_url") val downloadUrl: String,
) {
    val sha256: String?
        get() = digest?.takeIf { it.startsWith(SHA256_PREFIX) }?.removePrefix(SHA256_PREFIX)

    private companion object {
        const val SHA256_PREFIX = "sha256:"
    }
}

/** A release that is newer than the installed app, with the file that fits this device. */
data class AvailableUpdate(
    val version: AppVersion,
    val release: GitHubRelease,
    val asset: ReleaseAsset,
)
