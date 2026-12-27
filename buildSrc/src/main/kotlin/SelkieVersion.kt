/**
 * The version of the app. The name comes from `selkie.version` in gradle.properties or from
 * `-Pselkie.version=1.0.0-rc1` on the command line, everything else follows from it.
 */
class SelkieVersion(val name: String) {

    /** The version code of the universal APK. */
    val code: Int

    init {
        val match =
            requireNotNull(PATTERN.matchEntire(name)) {
                "\"$name\" is not a version. Expected something like 1.0.0 or 1.0.0-rc1."
            }
        val (major, minor, patch) = match.destructured.toList().take(3).map { it.toInt() }
        val candidate = match.groupValues[4].toIntOrNull()
        require(major <= 209 && minor <= 99 && patch <= 99) { "$name does not fit a version code" }
        require(candidate == null || candidate in 1..98) { "$name does not fit a version code" }
        code =
            (major * 1_000_000 + minor * 10_000 + patch * 100 + (candidate ?: FINISHED)) * 10
    }

    /** Store clients and the package manager only accept an update with a higher code. */
    fun codeFor(abi: String?): Int = code + (ABI_INDEX[abi] ?: 0)

    companion object {
        /** No zeros in front, or two names would have the same code. */
        private val PATTERN =
            Regex("""(0|[1-9]\d{0,2})\.(0|[1-9]\d?)\.(0|[1-9]\d?)(?:-rc([1-9]\d?))?""")
        private const val FINISHED = 99

        val ABI_INDEX = mapOf("armeabi-v7a" to 1, "arm64-v8a" to 2, "x86" to 3, "x86_64" to 4)
    }
}
