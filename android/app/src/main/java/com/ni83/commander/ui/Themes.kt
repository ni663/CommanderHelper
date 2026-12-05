package com.ni83.commander.ui

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb

/** One selectable color theme. [group] heads its section in the picker. */
data class ThemeOption(val id: String, val label: String, val note: String, val group: String)

/** The five colors a theme is built from. Everything else (containers, text) is worked out from them. */
private data class Palette(
    val primary: Long,
    val secondary: Long,
    val background: Long,
    val surface: Long,
    val variant: Long,
    val dark: Boolean = true,
)

object Themes {

    private val palettes: Map<String, Pair<ThemeOption, Palette>> = listOf(
        // Classic
        t("gold", "Commander gold", "The original", "Classic", Palette(0xFFC9A227, 0xFF8FB8DE, 0xFF121016, 0xFF1B1822, 0xFF2A2633)),
        t("oled", "OLED black", "True black, easiest on battery", "Classic", Palette(0xFFC9A227, 0xFF9E9E9E, 0xFF000000, 0xFF0A0A0A, 0xFF1C1C1C)),
        t("phyrexian", "Phyrexian", "The Glistening Oil and Bone Ivory", "Classic", Palette(0xFF8FD3B6, 0xFFE0C8A0, 0xFF0F1412, 0xFF161D1A, 0xFF232D29)),
        t("eldrazi", "Eldrazi", "Colorless, cold, and hungry", "Classic", Palette(0xFFB9B4AD, 0xFF8FA3B8, 0xFF101114, 0xFF18191D, 0xFF25272D)),
        // Light
        t("light", "Parchment", "Warm light theme for bright rooms", "Light", Palette(0xFF8A6A00, 0xFF305C85, 0xFFF7F4EC, 0xFFFFFCF5, 0xFFE9E3D6, dark = false)),
        t("island_light", "Tidewater", "Cool blue light theme", "Light", Palette(0xFF1F5FA8, 0xFF6A4C93, 0xFFEEF3F9, 0xFFFFFFFF, 0xFFDDE6F1, dark = false)),
        t("system", "Follow phone", "Commander gold when the phone is dark, Parchment when light", "Light", Palette(0xFFC9A227, 0xFF8FB8DE, 0xFF121016, 0xFF1B1822, 0xFF2A2633)),
        // Guilds
        t("azorius", "Azorius", "The Azorius Senate: white and blue", "Guilds", Palette(0xFF6FA8DC, 0xFFF3EBC8, 0xFF0E1620, 0xFF16202C, 0xFF223042)),
        t("dimir", "Dimir", "House Dimir: blue and black", "Guilds", Palette(0xFF5FA8D3, 0xFFA58BC9, 0xFF0D1018, 0xFF151A24, 0xFF222A38)),
        t("rakdos", "Rakdos", "The Cult of Rakdos: black and red", "Guilds", Palette(0xFFE0573E, 0xFFB08A8A, 0xFF170D0E, 0xFF211416, 0xFF332022)),
        t("gruul", "Gruul", "The Gruul Clans: red and green", "Guilds", Palette(0xFFE07A3E, 0xFF8FC46A, 0xFF15110C, 0xFF201A13, 0xFF30281D)),
        t("selesnya", "Selesnya", "The Selesnya Conclave: green and white", "Guilds", Palette(0xFF9CCB6B, 0xFFF0E6C0, 0xFF10140E, 0xFF182016, 0xFF263023)),
        t("orzhov", "Orzhov", "The Orzhov Syndicate: white and black", "Guilds", Palette(0xFFE8E0C8, 0xFFB7A4D6, 0xFF141317, 0xFF1D1B21, 0xFF2C2932)),
        t("izzet", "Izzet", "The Izzet League: blue and red", "Guilds", Palette(0xFFE85D4A, 0xFF5FB0E8, 0xFF0F1219, 0xFF181C26, 0xFF262C3A)),
        t("golgari", "Golgari", "The Golgari Swarm: black and green", "Guilds", Palette(0xFF7DB46C, 0xFFA48BC2, 0xFF10140F, 0xFF181E17, 0xFF263024)),
        t("boros", "Boros", "The Boros Legion: red and white", "Guilds", Palette(0xFFF0A040, 0xFFF3EBC8, 0xFF17110D, 0xFF221A14, 0xFF33271E)),
        t("simic", "Simic", "The Simic Combine: green and blue", "Guilds", Palette(0xFF4CC2A3, 0xFF7FB5E8, 0xFF0D1615, 0xFF14201F, 0xFF1F302E)),
        // Shards and wedges
        t("esper", "Esper", "Shard of Alara: white, blue, black", "Shards and wedges", Palette(0xFF8DB4E2, 0xFFD9D0B8, 0xFF0F1218, 0xFF171B23, 0xFF242A36)),
        t("grixis", "Grixis", "Shard of Alara: blue, black, red", "Shards and wedges", Palette(0xFFD0583F, 0xFF7E9BD1, 0xFF120E14, 0xFF1B151E, 0xFF2A2130)),
        t("jund", "Jund", "Shard of Alara: black, red, green", "Shards and wedges", Palette(0xFFD9883A, 0xFF7FAE5F, 0xFF14100D, 0xFF1E1814, 0xFF2E251E)),
        t("naya", "Naya", "Shard of Alara: red, green, white", "Shards and wedges", Palette(0xFFF2B33D, 0xFF8CC26C, 0xFF15130D, 0xFF201C14, 0xFF302A1E)),
        t("bant", "Bant", "Shard of Alara: green, white, blue", "Shards and wedges", Palette(0xFF7CCFA8, 0xFFF1E6BF, 0xFF0E1514, 0xFF161F1D, 0xFF22302D)),
        t("abzan", "Abzan", "The Abzan Houses: white, black, green", "Shards and wedges", Palette(0xFFD8C27A, 0xFF8BB574, 0xFF121310, 0xFF1B1D18, 0xFF2A2D25)),
        t("jeskai", "Jeskai", "The Jeskai Way: blue, red, white", "Shards and wedges", Palette(0xFFF08A4B, 0xFF7FB8E8, 0xFF10131A, 0xFF181D26, 0xFF262D3A)),
        t("sultai", "Sultai", "The Sultai Brood: black, green, blue", "Shards and wedges", Palette(0xFF4FB9A0, 0xFFA98BD0, 0xFF0D1314, 0xFF141C1E, 0xFF202C2F)),
        t("mardu", "Mardu", "The Mardu Horde: red, white, black", "Shards and wedges", Palette(0xFFE4634C, 0xFFE8DDC0, 0xFF150F10, 0xFF201718, 0xFF312325)),
        t("temur", "Temur", "The Temur Frontier: green, blue, red", "Shards and wedges", Palette(0xFF5FC2D6, 0xFFE58C5A, 0xFF0D1416, 0xFF151E21, 0xFF213035)),
        // Planes
        t("innistrad", "Innistrad", "Gothic moonlight", "Planes", Palette(0xFFB7C4D9, 0xFFC45B5B, 0xFF0D0F14, 0xFF15181F, 0xFF22262F)),
        t("kamigawa", "Neon Kamigawa", "Neon pink and cyan", "Planes", Palette(0xFFFF5FA2, 0xFF4FE3E8, 0xFF0D0B16, 0xFF161322, 0xFF241F36)),
        t("theros", "Theros", "Gold and Aegean blue", "Planes", Palette(0xFFE8C062, 0xFF5B9BD5, 0xFF0F1219, 0xFF171B25, 0xFF242A38)),
        t("zendikar", "Zendikar", "Hedrons and wild jungle", "Planes", Palette(0xFFC8A46E, 0xFF5FB38A, 0xFF101310, 0xFF181C18, 0xFF262B25)),
        t("ravnica_night", "Ravnica nights", "City lights over slate", "Planes", Palette(0xFFF0C24A, 0xFF9AA7FF, 0xFF0F1014, 0xFF17181E, 0xFF25262E)),
        t("dominaria", "Dominaria", "Warm old paper, dark", "Planes", Palette(0xFFD9A15A, 0xFFB5A27E, 0xFF14110D, 0xFF1F1A14, 0xFF2F281F)),
        t("high_contrast", "High contrast", "Black and yellow, easiest to read", "Planes", Palette(0xFFFFD60A, 0xFFFFFFFF, 0xFF000000, 0xFF0D0D0D, 0xFF262626)),
        t("sand_light", "Desert of Amonkhet", "Sandy light theme", "Light", Palette(0xFF9A5B13, 0xFF3D6B6B, 0xFFF6EEDF, 0xFFFFF9EE, 0xFFE8DCC4, dark = false)),
        t("forest_light", "Llanowar", "Green light theme", "Light", Palette(0xFF2F6B3A, 0xFF7A5C2E, 0xFFEFF4EC, 0xFFFFFFFF, 0xFFDCE6D7, dark = false)),
        // One color
        t("plains", "Plains", "White", "One color", Palette(0xFFF3E3A8, 0xFFC9C1A8, 0xFF141310, 0xFF1E1C18, 0xFF2D2A24)),
        t("island", "Island", "Blue", "One color", Palette(0xFF5B9BE0, 0xFFA8C8EC, 0xFF0C121C, 0xFF131B28, 0xFF1F2A3C)),
        t("swamp", "Swamp", "Black", "One color", Palette(0xFFB48CD8, 0xFF8E8496, 0xFF0F0D12, 0xFF17141B, 0xFF25212B)),
        t("mountain", "Mountain", "Red", "One color", Palette(0xFFF06A4A, 0xFFF0B080, 0xFF170E0C, 0xFF221513, 0xFF33201C)),
        t("forest", "Forest", "Green", "One color", Palette(0xFF5FBF6A, 0xFFC9D98A, 0xFF0D140E, 0xFF141E15, 0xFF203022)),
        // Four and five colors
        t("yore_tiller", "Yore-Tiller", "Artifice: white, blue, black, red", "Four and five colors", Palette(0xFFE7B96A, 0xFF7FA8E0, 0xFF121014, 0xFF1B1820, 0xFF2A2532)),
        t("glint_eye", "Glint-Eye", "Chaos: blue, black, red, green", "Four and five colors", Palette(0xFF6FC3A0, 0xFFE07A5A, 0xFF0E1213, 0xFF161B1C, 0xFF232A2B)),
        t("dune_brood", "Dune-Brood", "Aggression: black, red, green, white", "Four and five colors", Palette(0xFFE8A060, 0xFF9BC27A, 0xFF14100E, 0xFF1E1916, 0xFF2E2622)),
        t("ink_treader", "Ink-Treader", "Altruism: red, green, white, blue", "Four and five colors", Palette(0xFF8CC7E8, 0xFFE8B070, 0xFF0F1215, 0xFF171B20, 0xFF242A31)),
        t("witch_maw", "Witch-Maw", "Growth: green, white, blue, black", "Four and five colors", Palette(0xFF8FD3A8, 0xFFC9B8E8, 0xFF0E1211, 0xFF161B19, 0xFF232A27)),
        t("five_color", "Five-color", "WUBRG: all five colors", "Four and five colors", Palette(0xFFE9C46A, 0xFF8FB8DE, 0xFF111014, 0xFF1A1820, 0xFF29262F)),
    ).associateBy { it.first.id }

    private fun t(id: String, label: String, note: String, group: String, p: Palette) =
        ThemeOption(id, label, note, group) to p

    val options: List<ThemeOption> = palettes.values.map { it.first }

    /** Section names in picker order. */
    val groups: List<String> = options.map { it.group }.distinct()

    fun isDark(id: String, systemDark: Boolean): Boolean = when (id) {
        "system" -> systemDark
        else -> palettes[id]?.second?.dark ?: true
    }

    fun label(id: String): String = palettes[id]?.first?.label ?: options.first().label

    /** The theme's main color, for the watch (always a black screen, so light themes get a brighter version). */
    fun accent(id: String, systemDark: Boolean): Long {
        val palette = if (id == "system") (if (systemDark) palettes.getValue("gold") else palettes.getValue("light")).second
        else (palettes[id] ?: palettes.getValue("gold")).second
        if (palette.dark) return palette.primary
        val c = Color(palette.primary)
        val mix = 0.45f
        return Color(c.red + (1 - c.red) * mix, c.green + (1 - c.green) * mix, c.blue + (1 - c.blue) * mix, 1f).toArgb().toLong() and 0xFFFFFFFFL
    }

    fun scheme(id: String, systemDark: Boolean): ColorScheme {
        val palette = when (id) {
            "system" -> if (systemDark) palettes.getValue("gold").second else palettes.getValue("light").second
            else -> (palettes[id] ?: palettes.getValue("gold")).second
        }
        return if (palette.dark) dark(palette) else light(palette)
    }

    private fun dark(p: Palette): ColorScheme {
        val primary = Color(p.primary)
        val variant = Color(p.variant)
        return darkColorScheme(
            primary = primary,
            onPrimary = Color(0xFF1A1820),
            primaryContainer = primary.copy(alpha = 0.22f).compositeOver(Color(p.surface)),
            onPrimaryContainer = Color(0xFFF2EEE6),
            secondary = Color(p.secondary),
            onSecondary = Color(0xFF1A1820),
            secondaryContainer = variant,
            onSecondaryContainer = primary,
            background = Color(p.background),
            onBackground = Color(0xFFECE8E1),
            surface = Color(p.surface),
            onSurface = Color(0xFFECE8E1),
            surfaceVariant = variant,
            onSurfaceVariant = Color(0xFFBDB6C4),
            surfaceContainer = Color(p.surface),
            surfaceContainerLow = Color(p.surface),
            surfaceContainerHigh = variant,
            surfaceContainerHighest = variant,
            outline = Color(0xFF6F6878),
            outlineVariant = Color(0xFF3A3642),
            error = Color(0xFFE5737A),
        )
    }

    private fun light(p: Palette): ColorScheme {
        val primary = Color(p.primary)
        return lightColorScheme(
            primary = primary,
            onPrimary = Color.White,
            primaryContainer = primary.copy(alpha = 0.16f).compositeOver(Color(p.surface)),
            onPrimaryContainer = Color(0xFF1D1B18),
            secondary = Color(p.secondary),
            onSecondary = Color.White,
            secondaryContainer = Color(p.variant),
            onSecondaryContainer = primary,
            background = Color(p.background),
            onBackground = Color(0xFF1D1B18),
            surface = Color(p.surface),
            onSurface = Color(0xFF1D1B18),
            surfaceVariant = Color(p.variant),
            onSurfaceVariant = Color(0xFF4D4639),
            surfaceContainer = Color(p.surface),
            surfaceContainerLow = Color(p.surface),
            surfaceContainerHigh = Color(p.variant),
            surfaceContainerHighest = Color(p.variant),
            outline = Color(0xFF8A8172),
            outlineVariant = Color(0xFFCFC7B8),
            error = Color(0xFFB3261E),
        )
    }

    private fun Color.compositeOver(background: Color): Color {
        val a = alpha
        return Color(
            red = red * a + background.red * (1 - a),
            green = green * a + background.green * (1 - a),
            blue = blue * a + background.blue * (1 - a),
            alpha = 1f,
        )
    }
}
