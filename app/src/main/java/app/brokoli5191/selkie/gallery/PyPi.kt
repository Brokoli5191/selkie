package app.brokoli5191.selkie.gallery

import app.brokoli5191.selkie.net.DamagedException
import app.brokoli5191.selkie.net.RefusedException
import app.brokoli5191.selkie.net.send
import java.io.IOException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request

/** A Python package in a single file that is the same for every device. */
data class Wheel(
    val name: String,
    val version: String,
    val url: String,
    val sha256: String,
    val size: Long,
)

/**
 * Finds out on PyPI, the package index of Python, which files belong to a program. Python for
 * Android comes without pip, which would do that.
 */
class PyPi(private val http: OkHttpClient, private val address: String = "https://pypi.org") {

    /**
     * Returns the newest versions of [packages] and of everything they need.
     *
     * @param python the version of Python that has to run them
     * @throws IOException if PyPI does not answer, or if there are no versions that fit together
     */
    suspend fun resolve(packages: List<String>, python: PackageVersion): List<Wheel> {
        val ranges = mutableMapOf<String, MutableList<VersionRange>>()
        val chosen = linkedMapOf<String, Release>()
        val open = ArrayDeque(packages.map(::normalized))
        while (open.isNotEmpty()) {
            val name = open.removeFirst()
            val fits = { version: PackageVersion -> ranges[name].orEmpty().all { version in it } }
            if (chosen[name]?.let { fits(it.version) } == true) continue
            // Ranges only come and never go, so a package gets older with each round, and this
            // ends.
            val release = newest(name, python, fits)
            chosen[name] = release
            for (requirement in release.requirements) {
                ranges.getOrPut(requirement.name, ::mutableListOf) += requirement.range
                open += requirement.name
            }
        }
        return chosen.values.map(Release::wheel)
    }

    private suspend fun newest(
        name: String,
        python: PackageVersion,
        fits: (PackageVersion) -> Boolean,
    ): Release {
        val newest = get<Answer>("$address/pypi/$name/json").toRelease(name, python)
        if (newest != null && fits(newest.version)) return newest
        // It asks for a newer Python, or the others cannot work with it yet.
        val index = get<Index>("$address/simple/$name/", INDEX_TYPE)
        return index.versions(python).filter(fits).sortedDescending().firstNotNullOfOrNull {
            get<Answer>("$address/pypi/$name/$it/json").toRelease(name, python)
        } ?: throw IOException("There is no version of $name that fits Python $python")
    }

    private suspend inline fun <reified T> get(
        url: String,
        accept: String = "application/json",
    ): T {
        val request = Request.Builder().url(url).header("Accept", accept).build()
        return http.send(request) { response ->
            if (!response.isSuccessful) throw RefusedException("pypi.org", response.code)
            try {
                json.decodeFromString<T>(response.body.string())
            } catch (e: SerializationException) {
                throw DamagedException("pypi.org has sent something unexpected: ${e.message}")
            }
        }
    }

    private class Release(
        val version: PackageVersion,
        val wheel: Wheel,
        val requirements: List<Requirement>,
    )

    /** One version of a package. */
    @Serializable
    private class Answer(val info: Info, val urls: List<File>) {

        /** Returns null if [python] cannot run it, or if it was withdrawn. */
        fun toRelease(name: String, python: PackageVersion): Release? {
            val version = PackageVersion.parse(info.version) ?: return null
            if (!info.requiresPython.allows(python)) return null
            val file = urls.firstOrNull { it.isUsable && !it.yanked } ?: return null
            return Release(
                version = version,
                wheel = Wheel(name, info.version, file.url, file.digests.sha256, file.size),
                requirements = info.requirements.orEmpty().mapNotNull(Requirement::parse),
            )
        }

        @Serializable
        class Info(
            val version: String,
            @SerialName("requires_python") val requiresPython: String? = null,
            @SerialName("requires_dist") val requirements: List<String>? = null,
        )

        @Serializable
        class File(
            val filename: String,
            val url: String,
            val size: Long,
            val digests: Digests,
            val yanked: Boolean = false,
        ) {
            val isUsable: Boolean
                get() = filename.isUniversalWheel
        }

        @Serializable class Digests(val sha256: String)
    }

    /** All files of a package that there have ever been. */
    @Serializable
    private class Index(val files: List<File>) {

        fun versions(python: PackageVersion): Set<PackageVersion> =
            files
                .filter { it.filename.isUniversalWheel && it.requiresPython.allows(python) }
                .mapNotNullTo(mutableSetOf()) { PackageVersion.parse(it.filename.split('-')[1]) }

        @Serializable
        class File(
            val filename: String,
            @SerialName("requires-python") val requiresPython: String? = null,
        )
    }

    private companion object {
        const val INDEX_TYPE = "application/vnd.pypi.simple.v1+json"
        val json = Json { ignoreUnknownKeys = true }

        /** `name-version-py3-none-any.whl` works everywhere, the others contain machine code. */
        val String.isUniversalWheel: Boolean
            get() {
                val parts = removeSuffix(".whl").split('-')
                return endsWith("-none-any.whl") &&
                    parts.size >= 5 &&
                    "py3" in parts[parts.size - 3].split('.')
            }

        fun String?.allows(python: PackageVersion): Boolean =
            isNullOrBlank() || VersionRange.parse(this)?.contains(python) == true
    }
}

/** What a package needs, for example `urllib3<3,>=1.26`. */
internal class Requirement private constructor(val name: String, val range: VersionRange) {
    companion object {
        private val REQUIREMENT =
            Regex("""([\w.-]+)\s*(?:\[[^]]*])?\s*\(?([^;()@]*)\)?\s*(?:;(.*))?""")

        /**
         * Returns null for what is only needed for something extra. Whatever else stands behind the
         * semicolon is about systems and versions of Python, and one package too many does no harm.
         *
         * @throws IOException if it is not understood
         */
        fun parse(text: String): Requirement? {
            val (name, versions, condition) =
                REQUIREMENT.matchEntire(text.trim())?.destructured
                    ?: throw IOException("Cannot read the requirement $text")
            if ("extra" in condition) return null
            val range =
                VersionRange.parse(versions)
                    ?: throw IOException("Cannot read the versions in $text")
            return Requirement(normalized(name), range)
        }
    }
}

/** For PyPI, `charset_normalizer` and `Charset-Normalizer` are the same. */
internal fun normalized(name: String): String = name.lowercase().replace(Regex("[-_.]+"), "-")
