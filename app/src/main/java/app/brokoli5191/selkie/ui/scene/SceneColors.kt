package app.brokoli5191.selkie.ui.scene

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import app.brokoli5191.selkie.color.withTone
import app.brokoli5191.selkie.ui.theme.isDark

/**
 * What a shape of a drawing is. The names in the files are the same, but begin with a small letter.
 */
internal enum class Role {
    Sky,
    SkySoft,
    /** The sun in the light theme and the moon in the dark one. */
    Disc,
    DiscSoft,
    Far,
    Near,
    Water,
    WaterDeep,
    WaterLight,
    Fur,
    FurShade,
    FurDark,
    Ink,
    /** For the one thing that catches the eye. */
    Accent,
    AccentSoft,
    Wood,
    WoodDark;

    companion object {
        fun of(name: String): Role = valueOf(name.replaceFirstChar(Char::uppercase))
    }
}

/**
 * The colors of a drawing.
 *
 * @param night 1 in the dark theme and 0 in the light one, and between the two while the theme
 *   changes
 */
internal class SceneColors(private val colors: List<Color>, val night: Float) {
    operator fun get(role: Role): Color = colors[role.ordinal]

    fun fadeTo(other: SceneColors, share: Float): SceneColors =
        SceneColors(
            colors = colors.mapIndexed { index, color -> lerp(color, other.colors[index], share) },
            night = night + (other.night - night) * share,
        )
}

/**
 * Day in the light theme, night in the dark one. The tones are those of Material and some between
 * them, because a landscape needs more of them than a button.
 */
internal fun ColorScheme.sceneColors(): SceneColors {
    val isNight = isDark
    fun tone(byDay: Int, byNight: Int) = primary.withTone(if (isNight) byNight else byDay)
    return SceneColors(
        colors =
            Role.entries.map { role ->
                when (role) {
                    Role.Sky -> primaryContainer
                    Role.SkySoft -> tone(95, 35)
                    Role.Disc -> tertiary.withTone(80)
                    Role.DiscSoft ->
                        if (isNight) lerp(primaryContainer, tertiary.withTone(80), 0.3f)
                        else tertiaryContainer

                    Role.Far -> tone(80, 37)
                    Role.Near -> tone(65, 45)
                    Role.Water -> tone(40, 55)
                    Role.WaterDeep -> tone(30, 20)
                    Role.WaterLight -> tone(60, 70)
                    Role.Fur -> tone(100, 90)
                    Role.FurShade -> tone(97, 83)
                    Role.FurDark -> tone(78, 68)
                    Role.Ink -> tone(15, 15)
                    Role.Accent -> tertiary.withTone(if (isNight) 80 else 40)
                    Role.AccentSoft -> tertiaryContainer
                    Role.Wood -> secondary.withTone(60)
                    Role.WoodDark -> secondary.withTone(40)
                }
            },
        night = if (isNight) 1f else 0f,
    )
}
