package app.brokoli5191.selkie.gallery

/**
 * The version of a Python package, for example `2.34.2`. Only final releases can be read, which are
 * the only ones that Selkie installs.
 */
class PackageVersion private constructor(private val numbers: List<Int>, private val text: String) :
    Comparable<PackageVersion> {

    /** The first [count] numbers. Those that are not written down are 0. */
    fun first(count: Int): List<Int> = List(count) { numbers.getOrElse(it) { 0 } }

    /** How many numbers are written down. */
    val length: Int
        get() = numbers.size

    override fun compareTo(other: PackageVersion): Int {
        val count = maxOf(length, other.length)
        return first(count)
            .zip(other.first(count)) { a, b -> a.compareTo(b) }
            .firstOrNull {
                it != 0
            } ?: 0
    }

    override fun equals(other: Any?): Boolean = other is PackageVersion && compareTo(other) == 0

    override fun hashCode(): Int = numbers.dropLastWhile { it == 0 }.hashCode()

    override fun toString(): String = text

    companion object {
        private val FINAL = Regex("""v?(\d+(?:\.\d+)*)""")

        /** Returns null for everything that is no final release, such as `3.0.0rc1`. */
        fun parse(text: String): PackageVersion? {
            val numbers = FINAL.matchEntire(text.trim())?.groupValues?.get(1)?.split('.')
            // The numbers of some packages are dates with the time, which do not fit into an Int.
            return numbers
                ?.map { it.toIntOrNull() ?: return null }
                ?.let { PackageVersion(it, text.trim()) }
        }
    }
}

/** The versions that are good enough for somebody, for example `>=2.5,<4`. */
class VersionRange private constructor(private val conditions: List<(PackageVersion) -> Boolean>) {

    operator fun contains(version: PackageVersion): Boolean = conditions.all { it(version) }

    companion object {
        private val CONDITION = Regex("""(~=|===?|!=|<=|>=|<|>)\s*([^\s,]+?)(\.\*)?""")

        /** Returns null if the text is not understood. An empty one allows every version. */
        fun parse(text: String): VersionRange? {
            val parts = text.split(',').map(String::trim).filter(String::isNotEmpty)
            return VersionRange(parts.map { condition(it) ?: return null })
        }

        private fun condition(text: String): ((PackageVersion) -> Boolean)? {
            val (operator, number, wildcard) =
                CONDITION.matchEntire(text)?.destructured ?: return null
            val limit = PackageVersion.parse(number) ?: return null
            val beginsLike = { it: PackageVersion, count: Int ->
                it.first(count) == limit.first(count)
            }
            if (wildcard.isNotEmpty()) {
                return when (operator) {
                    "==" -> { it ->
                        beginsLike(it, limit.length)
                    }
                    "!=" -> { it ->
                        !beginsLike(it, limit.length)
                    }
                    else -> null
                }
            }
            return when (operator) {
                "==",
                "===" -> { it ->
                    it == limit
                }

                "!=" -> { it ->
                    it != limit
                }
                "<=" -> { it ->
                    it <= limit
                }
                ">=" -> { it ->
                    it >= limit
                }
                "<" -> { it ->
                    it < limit
                }
                ">" -> { it ->
                    it > limit
                }
                // "~=1.4.2" means at least 1.4.2, but still 1.4.
                else -> { it ->
                    it >= limit && beginsLike(it, limit.length - 1)
                }
            }
        }
    }
}
