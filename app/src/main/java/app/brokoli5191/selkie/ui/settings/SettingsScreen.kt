package app.brokoli5191.selkie.ui.settings

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.download.Resolution
import app.brokoli5191.selkie.download.VideoFormat
import app.brokoli5191.selkie.settings.Appearance
import app.brokoli5191.selkie.settings.Behavior
import app.brokoli5191.selkie.settings.Connection
import app.brokoli5191.selkie.settings.Formats
import app.brokoli5191.selkie.settings.Settings
import app.brokoli5191.selkie.settings.StartType
import app.brokoli5191.selkie.settings.Subtitles
import app.brokoli5191.selkie.settings.ThemeMode
import app.brokoli5191.selkie.settings.Updates
import app.brokoli5191.selkie.settings.hasOwnSorting
import app.brokoli5191.selkie.settings.ownName
import app.brokoli5191.selkie.ui.component.ActionRow
import app.brokoli5191.selkie.ui.component.RowGroupScope
import app.brokoli5191.selkie.ui.component.Screen
import app.brokoli5191.selkie.ui.component.Tint
import app.brokoli5191.selkie.ui.component.group
import app.brokoli5191.selkie.ui.navigation.Navigator
import app.brokoli5191.selkie.ui.navigation.Route
import app.brokoli5191.selkie.ui.text.audioFormatText
import app.brokoli5191.selkie.ui.text.label
import app.brokoli5191.selkie.ui.text.videoFormatText

/**
 * Leads to everything that can be set. What people need most often comes first. Below the name of a
 * page stands what is set there.
 *
 * @param place where downloads go, for example "Download/Selkie"
 * @param version the one of the app
 */
@Composable
fun SettingsScreen(settings: Settings, place: String, version: String, navigator: Navigator) {
    fun RowGroupScope.page(
        route: Route,
        @StringRes title: Int,
        @DrawableRes icon: Int,
        tint: Tint,
        text: @Composable () -> String? = { null },
    ) = row {
        ActionRow(
            title = stringResource(title),
            onClick = { navigator.open(route) },
            text = text(),
            icon = icon,
            tint = tint,
        )
    }

    Screen(title = stringResource(R.string.settings), onBack = navigator::back) {
        group {
            page(Route.Format, R.string.format, R.drawable.ic_tune, Tint.First) {
                formatText(settings)
            }
            page(
                Route.Subtitles,
                R.string.settings_subtitles,
                R.drawable.ic_subtitles,
                Tint.First,
            ) {
                if (settings[Subtitles.IsOn]) subtitleLanguagesText(settings[Subtitles.Languages])
                else stringResource(R.string.off)
            }
            page(Route.Folders, R.string.settings_folders, R.drawable.ic_folder, Tint.First) {
                place
            }
        }
        group {
            page(Route.Downloads, R.string.downloads_title, R.drawable.ic_download, Tint.Third) {
                stringResource(
                    if (settings[Behavior.AskFirst]) R.string.settings_asks_first
                    else R.string.settings_downloads_at_once,
                )
            }
            page(Route.Network, R.string.network, R.drawable.ic_wifi, Tint.Third) {
                stringResource(
                    if (settings[Connection.MobileData]) R.string.settings_all_networks
                    else R.string.settings_only_wifi,
                )
            }
            page(Route.Cookies, R.string.logins, R.drawable.ic_cookie, Tint.Third) {
                onOrOff(settings[Connection.Cookies])
            }
            page(Route.Commands, R.string.commands, R.drawable.ic_terminal, Tint.Third) {
                onOrOff(settings[Behavior.Commands])
            }
        }
        group {
            page(Route.Appearance, R.string.look_and_feel, R.drawable.ic_palette, Tint.Second) {
                stringResource(settings[Appearance.Theme].summary)
            }
            page(Route.Language, R.string.language, R.drawable.ic_translate, Tint.Second) {
                LocalConfiguration.current.locales[0].ownName
            }
        }
        group {
            page(Route.Updates, R.string.updates_title, R.drawable.ic_update, Tint.First) {
                updatesText(settings)
            }
            page(Route.Backup, R.string.backup_title, R.drawable.ic_archive, Tint.First)
            page(Route.Troubleshooting, R.string.trouble_shooting, R.drawable.ic_build, Tint.First)
            page(Route.About, R.string.about, R.drawable.ic_info, Tint.First) {
                stringResource(R.string.settings_version, version)
            }
        }
    }
}

@Composable
private fun formatText(settings: Settings): String {
    val resolution = settings[Formats.MaxResolution]
    val hasLimit = resolution != Resolution.Highest && resolution != Resolution.Lowest
    return when {
        settings[Formats.Start] == StartType.Audio ->
            stringResource(R.string.settings_audio, audioFormatText(settings))
        settings.hasOwnSorting -> stringResource(R.string.own_sorting)
        hasLimit && settings[Formats.Video] == VideoFormat.Quality ->
            stringResource(R.string.settings_quality_up_to, resolution.label)
        else -> videoFormatText(settings)
    }
}

@Composable
private fun updatesText(settings: Settings): String {
    val app = settings[Updates.App]
    val tools = settings[Updates.Automatic]
    return stringResource(
        when {
            app && tools -> R.string.on
            tools -> R.string.settings_updates_tools
            app -> R.string.settings_updates_selkie
            else -> R.string.off
        },
    )
}

@Composable
private fun onOrOff(isOn: Boolean): String = stringResource(if (isOn) R.string.on else R.string.off)

@get:StringRes
private val ThemeMode.summary: Int
    get() =
        when (this) {
            ThemeMode.System -> R.string.like_android
            ThemeMode.Light -> R.string.theme_light
            ThemeMode.Dark -> R.string.theme_dark
        }
