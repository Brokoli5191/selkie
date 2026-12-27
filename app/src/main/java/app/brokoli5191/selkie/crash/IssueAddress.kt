package app.brokoli5191.selkie.crash

import app.brokoli5191.selkie.util.ProjectLinks
import java.net.URLEncoder

/**
 * The form for a new issue on GitHub with everything in it that Selkie knows. What was going on
 * before the crash is up to the user.
 *
 * @param report what [Reports] has written about an exception. An address has no room for all of
 *   it, so calls that are far away from the error are left out.
 */
fun issueAddress(report: String): String {
    val versions = report.substringBefore("\n\n").lines().joinToString()
    val trace = report.substringAfter("\n\n", "")
    val title = "Crash: " + trace.lineSequence().first().withoutPackage()
    return trace
        .shorterAndShorter()
        .map { form(title.take(MAX_TITLE), versions.take(MAX_VERSIONS), log = it) }
        // Who has to sign in first gets to a page that carries this address in its own one.
        .first { it.encoded().length <= MAX_LENGTH }
}

/** The names are those of the fields in `.github/ISSUE_TEMPLATE/bug_report.yml`. */
private fun form(title: String, version: String, log: String): String =
    "${ProjectLinks.ISSUES}/new?template=bug_report.yml" +
        "&title=${title.encoded()}&version=${version.encoded()}&log=${log.encoded()}"

private fun String.encoded(): String = URLEncoder.encode(this, "UTF-8")

/** `java.io.IOException: No space left` becomes `IOException: No space left`. */
private fun String.withoutPackage(): String =
    substringBefore(':').substringAfterLast('.') + substring(substringBefore(':').length)

/** This stack trace, then with less and less in it until nothing is left. */
private fun String.shorterAndShorter(): Sequence<String> = sequence {
    yield(this@shorterAndShorter)
    for (calls in listOf(40, 20, 10, 5, 2)) yield(withCalls(calls))
    // The message of an error can be endless as well.
    yieldAll(generateSequence(withCalls(2)) { it.take(it.length * 3 / 4).ifEmpty { null } })
    yield("")
}

/** Keeps every error in a stack trace, but only the calls right below it. */
private fun String.withCalls(count: Int): String {
    var calls = 0
    return lines()
        .mapNotNull { line ->
            calls = if (line.trimStart().startsWith("at ")) calls + 1 else 0
            when {
                calls <= count -> line
                calls == count + 1 -> "\t…"
                else -> null
            }
        }
        .joinToString("\n")
}

private const val MAX_TITLE = 100
private const val MAX_VERSIONS = 200

/** GitHub refuses addresses that are too long. It does not say how long, but 8 KB are usual. */
private const val MAX_LENGTH = 7_500
