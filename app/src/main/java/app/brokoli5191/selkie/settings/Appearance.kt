package app.brokoli5191.selkie.settings

object Appearance : SettingGroup() {
    val Theme = choice("theme", ThemeMode.System)
    /** Black instead of dark gray while the dark theme is on. */
    val PureBlack = switch("pure_black", false)
    /** The colors of the wallpaper. Android offers them since version 12. */
    val DynamicColor = switch("dynamic_color", true)
    /** What the colors are made of if they do not come from the wallpaper. */
    val Seed = choice("seed_color", SeedColor.Water)
    val Style = choice("color_style", ColorStyle.Balanced)
    val Contrast = choice("contrast", ContrastLevel.System)
    val Animations = choice("animations", AnimationLevel.System)
    val Haptics = switch("haptics", true)
}

enum class ThemeMode {
    System,
    Light,
    Dark,
}

/** The first two are from the app icon. */
enum class SeedColor(val argb: Int) {
    Water(0xFF1B6A86.toInt()),
    Amber(0xFFF0AE3A.toInt()),
    Moss(0xFF5B7F3B.toInt()),
    Brick(0xFFB5523B.toInt()),
    Raspberry(0xFFB13A6B.toInt()),
    Lilac(0xFF7A5FB3.toInt()),
    Ink(0xFF3F5BA9.toInt()),
    Spruce(0xFF1F7A63.toInt()),
}

enum class ColorStyle {
    Balanced,
    Muted,
    Vivid,
    Playful,
    Gray,
}

enum class ContrastLevel {
    System,
    Standard,
    Medium,
    High,
}

enum class AnimationLevel {
    /** Everything moves, unless animations are turned off in Android. */
    System,
    /** Everything moves, whatever Android says. */
    Full,
    /** Things fade instead of moving. */
    Reduced,
    Off,
}
