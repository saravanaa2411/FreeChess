package io.github.saravanaa2411.kuttyknight.core.data.settings

/** Who is playing. Kids mode is friendlier; Adult mode is plainer. The looks come in M6. */
enum class AppMode {
    KIDS,
    ADULT,
}

/** The color theme choice. Follow phone (the default) uses the phone's dark mode. */
enum class AppTheme {
    LIGHT,
    DARK,
    FOLLOW_PHONE,
}

/** The board style choice. Classic (the default) is the muted warm board. */
enum class AppBoardStyle {
    CLASSIC,
    WARM,
    OCEAN,
    HIGH_CONTRAST,
}

/** How loud the game sounds are. */
enum class SoundVolume {
    LOW,
    MEDIUM,
    HIGH,
}

/**
 * The text size the user chooses. [scale] multiplies the font scale of the system, so a
 * person who already made the system text bigger gets bigger text again.
 */
enum class AppTextSize(val scale: Float) {
    SMALL(0.85f),
    NORMAL(1.0f),
    LARGE(1.15f),
    EXTRA_LARGE(1.35f),
}
