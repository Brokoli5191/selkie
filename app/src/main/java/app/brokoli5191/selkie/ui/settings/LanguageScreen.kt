package app.brokoli5191.selkie.ui.settings

import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.core.os.LocaleListCompat
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.settings.ownName
import app.brokoli5191.selkie.ui.component.ActionRow
import app.brokoli5191.selkie.ui.component.ChoiceRow
import app.brokoli5191.selkie.ui.component.Screen
import app.brokoli5191.selkie.ui.component.group
import java.util.Locale

/**
 * @param chosen null if Selkie follows Android
 * @param onAndroidPage opens the page that Android has for this, or null if there is none
 */
@Composable
fun LanguageScreen(
    languages: List<Locale>,
    chosen: Locale?,
    onChoose: (Locale?) -> Unit,
    onAndroidPage: (() -> Unit)?,
    onBack: () -> Unit,
    snackbars: SnackbarHostState,
) {
    val marked = chosen?.let(languages::closestTo)
    Screen(
        title = stringResource(R.string.language),
        subtitle = stringResource(R.string.language_incomplete),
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
                        onClick = onAndroidPage,
                        trailing = {
                            Icon(painterResource(R.drawable.ic_open_in_new), null)
                        },
                    )
                }
            }
        }
        group {
            rows(languages, key = Locale::toLanguageTag) { language ->
                ChoiceRow(
                    title = language.ownName,
                    selected = language == marked,
                    onClick = { onChoose(language) },
                )
            }
        }
    }
}

/** On the page of Android somebody can choose German as it is in Austria. Selkie has only one. */
internal fun List<Locale>.closestTo(chosen: Locale): Locale? =
    find { it.toLanguageTag() == chosen.toLanguageTag() }
        ?: find { LocaleListCompat.matchesLanguageAndScript(it, chosen) }
