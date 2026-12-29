package app.brokoli5191.selkie.ui.text

import java.text.Normalizer

/** What somebody has typed into a search, without anything that makes no difference there. */
fun String.toSearchWords(): List<String> =
    simplified().split(' ', '\n', '\t').filter(String::isNotEmpty)

/**
 * Small letters without accents, because hardly anybody types those into a search. It also turns
 * the bold and curly letters that some people decorate their titles with into plain ones, and the
 * digits of all languages into the same ones, because each keyboard writes those of its own.
 */
fun String.simplified(): String =
    buildString(length) {
        for (letter in Normalizer.normalize(this@simplified, Normalizer.Form.NFKD)) {
            if (letter.category == CharCategory.NON_SPACING_MARK) continue
            when (val small = letter.lowercaseChar()) {
                // Unicode does not take these apart.
                'ß' -> append("ss")
                'æ' -> append("ae")
                'œ' -> append("oe")
                'ø' -> append('o')
                'ł' -> append('l')
                'đ' -> append('d')
                'ı' -> append('i')
                else -> append(if (small.isDigit()) small.digitToInt().digitToChar() else small)
            }
        }
    }
