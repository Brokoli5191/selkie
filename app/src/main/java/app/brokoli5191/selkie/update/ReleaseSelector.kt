package app.brokoli5191.selkie.update

/** Decides which release and which file of it the updater offers. */
object ReleaseSelector {

    private const val UNIVERSAL = "universal"

    /**
     * Returns the newest release above [installed] that has an APK for this device, or null when
     * there is nothing to offer. An empty list is a normal answer: no release exists yet.
     */
    fun select(
        releases: List<GitHubRelease>,
        installed: AppVersion,
        includePreReleases: Boolean,
        supportedAbis: List<String>,
    ): AvailableUpdate? =
        releases
            .asSequence()
            .filterNot { it.draft }
            .mapNotNull { release ->
                val version = release.version ?: return@mapNotNull null
                val asset = assetFor(release.assets, supportedAbis) ?: return@mapNotNull null
                AvailableUpdate(version, release, asset)
            }
            .filter { it.version > installed }
            .filter { includePreReleases || !(it.version.isPreRelease || it.release.preRelease) }
            .maxByOrNull { it.version }

    /**
     * Picks the APK for the first ABI in [supportedAbis] that has one, otherwise the universal APK.
     * The ABI has to be the whole last part of the name, because `x86` is also the start of
     * `x86_64`.
     */
    fun assetFor(assets: List<ReleaseAsset>, supportedAbis: List<String>): ReleaseAsset? =
        (supportedAbis + UNIVERSAL).firstNotNullOfOrNull { abi ->
            assets.firstOrNull { it.name.endsWith("-$abi.apk", ignoreCase = true) }
        }
}
