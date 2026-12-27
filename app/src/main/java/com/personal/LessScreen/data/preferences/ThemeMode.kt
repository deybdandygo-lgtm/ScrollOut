package com.personal.LessScreen.data.preferences

/**
 * User-selectable appearance mode, defaulting to [SYSTEM].
 */
enum class ThemeMode(
    val storageValue: String,
    val label: String,
) {
    SYSTEM("system", "System"),
    LIGHT("light", "Light"),
    DARK("dark", "Dark"),
    ;

    fun next(): ThemeMode = when (this) {
        SYSTEM -> LIGHT
        LIGHT -> DARK
        DARK -> SYSTEM
    }

    companion object {
        fun fromStorageValue(raw: String?): ThemeMode = when (raw?.trim()?.lowercase()) {
            LIGHT.storageValue -> LIGHT
            DARK.storageValue -> DARK
            SYSTEM.storageValue, null, "" -> SYSTEM
            else -> SYSTEM
        }
    }
}
