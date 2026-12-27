package app.brokoli5191.selkie.ui.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.brokoli5191.selkie.R
import app.brokoli5191.selkie.settings.AnimationLevel
import app.brokoli5191.selkie.settings.Appearance
import app.brokoli5191.selkie.settings.ColorStyle
import app.brokoli5191.selkie.settings.ContrastLevel
import app.brokoli5191.selkie.settings.SeedColor
import app.brokoli5191.selkie.settings.Settings
import app.brokoli5191.selkie.settings.ThemeMode
import app.brokoli5191.selkie.ui.component.ActionRow
import app.brokoli5191.selkie.ui.component.ConnectedChoiceRow
import app.brokoli5191.selkie.ui.component.PickerRow
import app.brokoli5191.selkie.ui.component.PlainRow
import app.brokoli5191.selkie.ui.component.RowPlace
import app.brokoli5191.selkie.ui.component.Screen
import app.brokoli5191.selkie.ui.component.SwitchRow
import app.brokoli5191.selkie.ui.component.group
import app.brokoli5191.selkie.ui.component.heading
import app.brokoli5191.selkie.ui.theme.SelkieShapes
import app.brokoli5191.selkie.ui.theme.hasDynamicColor
import app.brokoli5191.selkie.ui.theme.isDark
import app.brokoli5191.selkie.ui.theme.selkieColors
import app.brokoli5191.selkie.util.toDisplayName

@Composable
fun AppearanceScreen(settings: Settings, onBack: () -> Unit, onLanguage: () -> Unit) {
    Screen(title = stringResource(R.string.look_and_feel), onBack = onBack) {
        group {
            row {
                ConnectedChoiceRow(
                    title = stringResource(R.string.theme),
                    options = ThemeMode.entries,
                    selected = settings[Appearance.Theme],
                    onSelect = { settings[Appearance.Theme] = it },
                    label = { stringResource(it.label) },
                    accent = true,
                )
            }
            row {
                SwitchRow(
                    title = stringResource(R.string.pure_black),
                    text = stringResource(R.string.pure_black_desc),
                    checked = settings[Appearance.PureBlack],
                    onCheckedChange = { settings[Appearance.PureBlack] = it },
                )
            }
        }
        heading(R.string.colors)
        group {
            val isDynamic = settings[Appearance.DynamicColor] && hasDynamicColor
            if (hasDynamicColor) {
                row(key = Appearance.DynamicColor.key) {
                    SwitchRow(
                        title = stringResource(R.string.dynamic_color),
                        text = stringResource(R.string.dynamic_color_desc),
                        checked = isDynamic,
                        onCheckedChange = { settings[Appearance.DynamicColor] = it },
                    )
                }
            }
            if (!isDynamic) {
                row(key = Appearance.Style.key) {
                    PickerRow(
                        title = stringResource(R.string.color_style),
                        options = ColorStyle.entries,
                        selected = settings[Appearance.Style],
                        onSelect = { settings[Appearance.Style] = it },
                        label = { stringResource(it.label) },
                    )
                }
                // All of them make the same gray.
                if (settings[Appearance.Style] != ColorStyle.Gray) {
                    row(key = Appearance.Seed.key) {
                        SeedColorRow(
                            selected = settings[Appearance.Seed],
                            onSelect = { settings[Appearance.Seed] = it },
                            style = settings[Appearance.Style],
                        )
                    }
                }
            }
            row(key = Appearance.Contrast.key) {
                PickerRow(
                    title = stringResource(R.string.contrast),
                    options = ContrastLevel.entries,
                    selected = settings[Appearance.Contrast],
                    onSelect = { settings[Appearance.Contrast] = it },
                    label = { stringResource(it.label) },
                )
            }
        }
        heading(R.string.motion_and_touch)
        group {
            row {
                PickerRow(
                    title = stringResource(R.string.animations),
                    options = AnimationLevel.entries,
                    selected = settings[Appearance.Animations],
                    onSelect = { settings[Appearance.Animations] = it },
                    label = { stringResource(it.label) },
                    explanation = { stringResource(it.explanation) },
                )
            }
            row {
                SwitchRow(
                    title = stringResource(R.string.haptics),
                    text = stringResource(R.string.haptics_desc),
                    checked = settings[Appearance.Haptics],
                    onCheckedChange = { settings[Appearance.Haptics] = it },
                )
            }
        }
        group {
            row {
                ActionRow(
                    title = stringResource(R.string.language),
                    text = LocalConfiguration.current.locales[0].toDisplayName(),
                    onClick = onLanguage,
                )
            }
        }
    }
}

@Composable
private fun RowPlace.SeedColorRow(
    selected: SeedColor,
    onSelect: (SeedColor) -> Unit,
    style: ColorStyle,
) {
    PlainRow {
        Column {
            Text(stringResource(R.string.color))
            FlowRow(
                modifier = Modifier.padding(top = 12.dp, bottom = 4.dp).selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SeedColor.entries.forEach { seed ->
                    Swatch(seed, style, isSelected = seed == selected) { onSelect(seed) }
                }
            }
        }
    }
}

/** Shows what the app will look like, which is not the seed color itself. */
@Composable
private fun Swatch(seed: SeedColor, style: ColorStyle, isSelected: Boolean, onClick: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    val isDark = MaterialTheme.colorScheme.isDark
    val colors = remember(seed, style, isDark) { selkieColors(isDark, seed, style) }
    val name = stringResource(seed.label)
    Box(
        modifier =
            Modifier.size(52.dp)
                .clip(SelkieShapes.Pill)
                .background(colors.primary)
                .selectable(isSelected, role = Role.RadioButton) {
                    haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    onClick()
                }
                .semantics { contentDescription = name },
        contentAlignment = Alignment.Center,
    ) {
        if (isSelected) {
            Icon(
                painterResource(R.drawable.ic_check),
                contentDescription = null,
                tint = colors.onPrimary,
            )
        }
    }
}

@get:StringRes
private val ThemeMode.label: Int
    get() =
        when (this) {
            ThemeMode.System -> R.string.follow_system
            ThemeMode.Light -> R.string.theme_light
            ThemeMode.Dark -> R.string.theme_dark
        }

@get:StringRes
private val SeedColor.label: Int
    get() =
        when (this) {
            SeedColor.Water -> R.string.color_water
            SeedColor.Amber -> R.string.color_amber
            SeedColor.Moss -> R.string.color_moss
            SeedColor.Brick -> R.string.color_brick
            SeedColor.Raspberry -> R.string.color_raspberry
            SeedColor.Lilac -> R.string.color_lilac
            SeedColor.Ink -> R.string.color_ink
            SeedColor.Spruce -> R.string.color_spruce
        }

@get:StringRes
private val ColorStyle.label: Int
    get() =
        when (this) {
            ColorStyle.Balanced -> R.string.color_style_balanced
            ColorStyle.Muted -> R.string.color_style_muted
            ColorStyle.Vivid -> R.string.color_style_vivid
            ColorStyle.Playful -> R.string.color_style_playful
            ColorStyle.Gray -> R.string.color_style_gray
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
private val AnimationLevel.explanation: Int
    get() =
        when (this) {
            AnimationLevel.System -> R.string.animations_system_desc
            AnimationLevel.Full -> R.string.animations_full_desc
            AnimationLevel.Reduced -> R.string.animations_reduced_desc
            AnimationLevel.Off -> R.string.animations_off_desc
        }
