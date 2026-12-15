package tv.openbrowser.core

import android.graphics.Color

/**
 * Colour palettes for the built-in themes. All values are opaque ARGB ints so
 * custom views can draw them without resource lookups on every frame.
 *
 * LIGHT is the default. The dark themes reuse the same palette contract and
 * the matching values-night resources so both native views and XML resources
 * switch together.
 */
data class Palette(
    val bgTop: Int,
    val bgBottom: Int,
    val glowViolet: Int,
    val glowBlue: Int,
    val surface: Int,
    val surfaceFocused: Int,
    val surfaceSoft: Int,
    val stroke: Int,
    val accent: Int,
    val accent2: Int,
    val text: Int,
    val muted: Int,
    val dim: Int
)

enum class ThemeMode(val key: String, val dark: Boolean) {
    LIGHT("light", false),
    MIDNIGHT("midnight", true),
    AURORA("aurora", true),
    AMOLED("amoled", true);

    companion object {
        fun fromKey(key: String?): ThemeMode =
            entries.firstOrNull { it.key == key } ?: LIGHT
    }
}

object Palettes {
    private val light = Palette(
        bgTop = Color.rgb(248, 249, 254),
        bgBottom = Color.rgb(236, 232, 252),
        glowViolet = Color.argb(34, 124, 92, 255),
        glowBlue = Color.argb(28, 59, 130, 246),
        surface = Color.WHITE,
        surfaceFocused = Color.rgb(243, 240, 255),
        surfaceSoft = Color.rgb(247, 248, 253),
        stroke = Color.rgb(226, 230, 241),
        accent = Color.rgb(109, 74, 255),
        accent2 = Color.rgb(59, 130, 246),
        text = Color.rgb(21, 24, 43),
        muted = Color.rgb(90, 97, 120),
        dim = Color.rgb(139, 145, 166)
    )

    private val midnight = Palette(
        bgTop = Color.rgb(7, 10, 28),
        bgBottom = Color.rgb(20, 11, 46),
        glowViolet = Color.argb(64, 124, 92, 255),
        glowBlue = Color.argb(40, 59, 130, 246),
        surface = Color.rgb(20, 26, 51),
        surfaceFocused = Color.rgb(31, 39, 74),
        surfaceSoft = Color.rgb(15, 20, 40),
        stroke = Color.rgb(38, 46, 79),
        accent = Color.rgb(124, 92, 255),
        accent2 = Color.rgb(59, 130, 246),
        text = Color.rgb(245, 247, 255),
        muted = Color.rgb(154, 163, 192),
        dim = Color.rgb(107, 116, 146)
    )

    private val aurora = Palette(
        bgTop = Color.rgb(6, 20, 38),
        bgBottom = Color.rgb(12, 10, 42),
        glowViolet = Color.argb(56, 139, 92, 246),
        glowBlue = Color.argb(56, 34, 211, 238),
        surface = Color.rgb(16, 31, 53),
        surfaceFocused = Color.rgb(26, 46, 74),
        surfaceSoft = Color.rgb(11, 23, 42),
        stroke = Color.rgb(31, 54, 82),
        accent = Color.rgb(139, 92, 246),
        accent2 = Color.rgb(34, 211, 238),
        text = Color.rgb(245, 248, 255),
        muted = Color.rgb(148, 170, 196),
        dim = Color.rgb(103, 126, 154)
    )

    private val amoled = Palette(
        bgTop = Color.BLACK,
        bgBottom = Color.rgb(6, 6, 14),
        glowViolet = Color.argb(28, 124, 92, 255),
        glowBlue = Color.argb(18, 59, 130, 246),
        surface = Color.rgb(12, 14, 26),
        surfaceFocused = Color.rgb(22, 25, 44),
        surfaceSoft = Color.rgb(8, 9, 17),
        stroke = Color.rgb(28, 32, 54),
        accent = Color.rgb(124, 92, 255),
        accent2 = Color.rgb(59, 130, 246),
        text = Color.rgb(245, 247, 255),
        muted = Color.rgb(154, 163, 192),
        dim = Color.rgb(100, 108, 134)
    )

    fun of(mode: ThemeMode): Palette = when (mode) {
        ThemeMode.LIGHT -> light
        ThemeMode.MIDNIGHT -> midnight
        ThemeMode.AURORA -> aurora
        ThemeMode.AMOLED -> amoled
    }

    /** Accent pairs: 0 keeps the theme, 1..5 replace the gradient accents. */
    private val ACCENTS = arrayOf(
        null,
        intArrayOf(Color.rgb(47, 107, 255), Color.rgb(56, 189, 248)),
        intArrayOf(Color.rgb(13, 148, 136), Color.rgb(34, 211, 238)),
        intArrayOf(Color.rgb(224, 68, 124), Color.rgb(244, 114, 182)),
        intArrayOf(Color.rgb(217, 119, 6), Color.rgb(245, 158, 11)),
        intArrayOf(Color.rgb(22, 163, 74), Color.rgb(74, 222, 128))
    )

    fun accent(index: Int): IntArray? = ACCENTS[index.coerceIn(0, ACCENTS.size - 1)]

    /** Wallpaper tints keep the base theme legible by nudging the background hues. */
    private val WALLPAPERS = arrayOf(
        null,
        intArrayOf(Color.rgb(253, 242, 248), Color.rgb(224, 242, 254)),
        intArrayOf(Color.rgb(236, 253, 245), Color.rgb(224, 247, 250)),
        intArrayOf(Color.rgb(245, 243, 255), Color.rgb(237, 233, 254)),
        intArrayOf(Color.rgb(255, 251, 235), Color.rgb(254, 243, 199))
    )

    fun wallpaper(index: Int): IntArray? = WALLPAPERS[index.coerceIn(0, WALLPAPERS.size - 1)]

    fun tint(color: Int, toward: Int, amount: Float): Int {
        val a = amount.coerceIn(0f, 1f)
        return Color.rgb(
            (Color.red(color) * (1 - a) + Color.red(toward) * a).toInt(),
            (Color.green(color) * (1 - a) + Color.green(toward) * a).toInt(),
            (Color.blue(color) * (1 - a) + Color.blue(toward) * a).toInt()
        )
    }
}
