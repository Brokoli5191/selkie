package app.brokoli5191.selkie.ui.settings

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.settings.Language
import app.brokoli5191.selkie.settings.Languages
import app.brokoli5191.selkie.settings.closestTo
import app.brokoli5191.selkie.settings.ownName
import app.brokoli5191.selkie.ui.component.ActionRow
import app.brokoli5191.selkie.ui.component.ChoiceRow
import app.brokoli5191.selkie.ui.component.LeavesSelkie
import app.brokoli5191.selkie.ui.component.RowPlace
import app.brokoli5191.selkie.ui.component.Screen
import app.brokoli5191.selkie.ui.component.group
import app.brokoli5191.selkie.ui.component.heading
import app.brokoli5191.selkie.ui.text.percentText
import java.util.Locale

/**
 * @param chosen null if Selkie follows Android
 * @param onAndroidPage opens the page that Android has for this, or null if there is none
 */
@Composable
fun LanguageScreen(
    languages: List<Language>,
    chosen: Locale?,
    onChoose: (Locale?) -> Unit,
    onAndroidPage: (() -> Unit)?,
    onBack: () -> Unit,
    snackbars: SnackbarHostState,
) {
    val marked = chosen?.let(languages::closestTo)
    val (complete, incomplete) = languages.partition(Language::isComplete)
    Screen(
        title = stringResource(R.string.language),
        onBack = onBack,
        snackbars = snackbars,
    ) {
        group {
            row {
                ChoiceRow(
                    title = stringResource(R.string.like_android),
                    selected = chosen == null,
                    onClick = { onChoose(null) },
                )
            }
            if (onAndroidPage != null) {
                row {
                    ActionRow(
                        title = stringResource(R.string.language_in_android),
                        icon = R.drawable.ic_settings,
                        onClick = onAndroidPage,
                        trailing = { LeavesSelkie() },
                    )
                }
            }
        }
        group { rows(complete, key = Language::tag) { LanguageRow(it, it == marked, onChoose) } }
        if (incomplete.isNotEmpty()) {
            heading(R.string.languages_incomplete)
            group {
                rows(incomplete, key = Language::tag) { LanguageRow(it, it == marked, onChoose) }
            }
        }
    }
}

@Composable
private fun RowPlace.LanguageRow(
    language: Language,
    selected: Boolean,
    onChoose: (Locale) -> Unit,
) {
    ChoiceRow(
        title = language.locale.ownName,
        selected = selected,
        onClick = { onChoose(language.locale) },
        text = if (language.isComplete) null else percentText(language.translated / 100f),
    )
}

/** The language of the app by the name that it has on this page, wherever the phone is from. */
@Composable
internal fun spokenLanguage(): String {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    return remember(context, locale) {
        val language = Languages.all(context).closestTo(locale)
        (language?.locale ?: locale).ownName
    }
}
