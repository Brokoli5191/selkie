package app.brokoli5191.selkie.ui.settings

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.settings.AnimationLevel
import app.brokoli5191.selkie.settings.Appearance
import app.brokoli5191.selkie.settings.ColorStyle
import app.brokoli5191.selkie.settings.ContrastLevel
import app.brokoli5191.selkie.settings.Settings
import app.brokoli5191.selkie.settings.ThemeMode
import app.brokoli5191.selkie.ui.component.ActionRow
import app.brokoli5191.selkie.ui.component.ConnectedChoiceRow
import app.brokoli5191.selkie.ui.component.PickerRow
import app.brokoli5191.selkie.ui.component.Screen
import app.brokoli5191.selkie.ui.component.SwitchRow
import app.brokoli5191.selkie.ui.component.group
import app.brokoli5191.selkie.ui.component.heading
import app.brokoli5191.selkie.ui.theme.hasDynamicColor

@Composable
fun AppearanceScreen(settings: Settings, onBack: () -> Unit, onLanguage: () -> Unit) {
    Screen(title = stringResource(R.string.look_and_feel), onBack = onBack) {
        item(contentType = "preview") { LookPreview(Modifier.padding(bottom = 20.dp)) }
        group {
            row(key = Appearance.Theme.key) {
                ConnectedChoiceRow(
                    title = stringResource(R.string.theme),
                    options = ThemeMode.entries,
                    selected = settings[Appearance.Theme],
                    onSelect = { settings[Appearance.Theme] = it },
                    label = { stringResource(it.label) },
                    optionIcon = { it.icon },
                )
            }
            row(key = Appearance.PureBlack.key) {
                val isNeverDark = settings[Appearance.Theme] == ThemeMode.Light
                SwitchRow(
                    title = stringResource(R.string.pure_black),
                    checked = settings[Appearance.PureBlack],
                    onCheckedChange = { settings[Appearance.PureBlack] = it },
                    icon = R.drawable.ic_invert_colors,
                    text = if (isNeverDark) stringResource(R.string.pure_black_only_dark) else null,
                    enabled = !isNeverDark,
                )
            }
        }
        heading(R.string.colors)
        group {
            val isDynamic = settings[Appearance.DynamicColor] && hasDynamicColor
            val style = settings[Appearance.Style]
            val seed = settings[Appearance.Seed]
            row(key = Appearance.Seed.key) {
                // Gray looks the same with every color.
                val hasColor = !isDynamic && style != ColorStyle.Gray
                SeedColorRow(
                    selected = seed.takeIf { hasColor },
                    style = if (style == ColorStyle.Gray) ColorStyle.Balanced else style,
                    onSelect = {
                        settings[Appearance.Seed] = it
                        settings[Appearance.DynamicColor] = false
                        if (style == ColorStyle.Gray) {
                            settings[Appearance.Style] = ColorStyle.Balanced
                        }
                    },
                )
            }
            if (!isDynamic) {
                row(key = Appearance.Style.key) {
                    ColorStyleRow(style, seed, onSelect = { settings[Appearance.Style] = it })
                }
            }
            if (hasDynamicColor) {
                row(key = Appearance.DynamicColor.key) {
                    SwitchRow(
                        title = stringResource(R.string.dynamic_color),
                        checked = isDynamic,
                        onCheckedChange = { settings[Appearance.DynamicColor] = it },
                        icon = R.drawable.ic_wallpaper,
                    )
                }
            }
            row(key = Appearance.Contrast.key) {
                PickerRow(
                    title = stringResource(R.string.contrast),
                    options = ContrastLevel.entries,
                    selected = settings[Appearance.Contrast],
                    onSelect = { settings[Appearance.Contrast] = it },
                    label = { stringResource(it.label) },
                    icon = R.drawable.ic_contrast,
                )
            }
        }
        heading(R.string.motion_and_touch)
        group {
            row(key = Appearance.Animations.key) {
                PickerRow(
                    title = stringResource(R.string.animations),
                    options = AnimationLevel.entries,
                    selected = settings[Appearance.Animations],
                    onSelect = { settings[Appearance.Animations] = it },
                    label = { stringResource(it.label) },
                    icon = R.drawable.ic_animation,
                    explanation = { level -> level.explanation?.let { stringResource(it) } },
                )
            }
            row(key = Appearance.Haptics.key) {
                SwitchRow(
                    title = stringResource(R.string.haptics),
                    checked = settings[Appearance.Haptics],
                    onCheckedChange = { settings[Appearance.Haptics] = it },
                    icon = R.drawable.ic_vibration,
                )
            }
        }
        group {
            row(key = "language") {
                ActionRow(
                    title = stringResource(R.string.language),
                    text = spokenLanguage(),
                    icon = R.drawable.ic_translate,
                    onClick = onLanguage,
                )
            }
        }
    }
}

@get:StringRes
internal val ThemeMode.label: Int
    get() =
        when (this) {
            ThemeMode.System -> R.string.follow_system
            ThemeMode.Light -> R.string.theme_light
            ThemeMode.Dark -> R.string.theme_dark
        }

@get:DrawableRes
private val ThemeMode.icon: Int
    get() =
        when (this) {
            ThemeMode.System -> R.drawable.ic_routine
            ThemeMode.Light -> R.drawable.ic_light_mode
            ThemeMode.Dark -> R.drawable.ic_dark_mode
        }

@get:StringRes
private val ContrastLevel.label: Int
    get() =
        when (this) {
            ContrastLevel.System -> R.string.like_android
            ContrastLevel.Standard -> R.string.contrast_standard
            ContrastLevel.Medium -> R.string.contrast_medium
            ContrastLevel.High -> R.string.contrast_high
        }

@get:StringRes
private val AnimationLevel.label: Int
    get() =
        when (this) {
            AnimationLevel.System -> R.string.like_android
            AnimationLevel.Full -> R.string.animations_full
            AnimationLevel.Reduced -> R.string.animations_reduced
            AnimationLevel.Off -> R.string.off
        }

@get:StringRes
private val AnimationLevel.explanation: Int?
    get() = if (this == AnimationLevel.Reduced) R.string.animations_reduced_desc else null
