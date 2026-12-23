package com.lumenchord.pianoweave.ui.theme

import android.graphics.Color as AndroidColor
import com.lumenchord.pianoweave.R
import com.lumenchord.pianoweave.str
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb

data class AppTheme(
    val id: String,
    val primaryColor: Color,
    val lightColor: Color,
    val upcomingColor: Color,
    val waitTargetColor: Color,
    val waitTargetLightColor: Color,
    val targetColor: Color,
    val baselineColor: Color,
    val baselineGlowColor: Color,
    val successColor: Color,
    val successLightColor: Color,
    val isLightAccent: Boolean = false,
    val palette: NeutralPalette = NeutralPalette.Slate,
    /** A gentle, living touch on the falling-notes stage, taken from the theme's own image. */
    val stageOrnament: StageOrnament = StageOrnament.None,
    /** One of the light themes, by day (see [AppThemeManager.isLight]). */
    val isLight: Boolean = false,
    /**
     * The key buttons' lit fill, top to bottom: by day the gold leaf (the accent's bright version, ink on it), by
     * night the accent brightening toward the top. Null only for a theme built without one.
     */
    val fill: List<Color>? = null
) {
    /** The theme's name in the app's language, by its [id]. */
    val name: String get() = str(AppThemeNames.of(id))
}

/** What moves on a theme's falling-notes stage, behind the notes. Each is faint, slow and never in the way. */
enum class StageOrnament {
    None,
    /** A night sky: still stars that twinkle, fading toward the horizon (Night Watch). */
    Stars
}

/** The non-accent colors: backgrounds, cards, text and the falling-notes stage. */
data class NeutralPalette(
    val text: Color,
    val onText: Color,
    val container: Color,
    val secondaryContainer: Color,
    val background: Color,
    val surface: Color,
    val dialogSurface: Color,
    val onSurface: Color,
    val onSurfaceVariant: Color,
    val muted: Color,
    val mutedContainer: Color,
    val errorContainer: Color,
    val stageTop: Color,
    val stageMiddle: Color,
    val stageBottom: Color,
    val stageLane: Color
) {
    companion object {
        /** Cool piano black, used by every accent theme. */
        val Slate = NeutralPalette(
            text = Color(0xFFECEFF1),
            onText = Color(0xFF101214),
            container = Color(0xFF2C2E33),
            secondaryContainer = Color(0xFF22272E),
            background = Color(0xFF0F1113),
            surface = Color(0xFF16181C),
            dialogSurface = Color(0xFF161B22),
            onSurface = Color(0xFFE3E4E8),
            onSurfaceVariant = Color(0xFF90949F),
            muted = Color(0xFF8B949E),
            mutedContainer = Color(0xFF30363D),
            errorContainer = Color(0xFF221B1C),
            stageTop = Color(0xFF090D14),
            stageMiddle = Color(0xFF0D1117),
            stageBottom = Color(0xFF070A0F),
            stageLane = Color(0xFF161B22)
        )

        /**
         * By day: the glory of God as light, not glare ("God is light; in him there is no darkness at all", 1 John 1:5).
         * A warm parchment ground, cards of warm light lifted by light rather than shadow, a deep warm ink, and a
         * falling-notes stage that is brightest above and settles warmer toward the keys.
         */
        val Sunlit = NeutralPalette(
            text = Color(0xFF2A1D10),
            onText = Color(0xFFFFFDF7),
            container = Color(0xFFEADBBE),
            secondaryContainer = Color(0xFFF1E6D2),
            background = Color(0xFFEFE2C8),
            surface = Color(0xFFF8F0DF),
            dialogSurface = Color(0xFFF9F1E2),
            onSurface = Color(0xFF2E2216),
            onSurfaceVariant = Color(0xFF574632),
            muted = Color(0xFF6B5A45),
            mutedContainer = Color(0xFFE6D5B4),
            errorContainer = Color(0xFFF5E0DC),
            stageTop = Color(0xFFFBF4E4),
            stageMiddle = Color(0xFFF8EEDA),
            stageBottom = Color(0xFFF1E2C4),
            stageLane = Color(0xFFE6D5B4)
        )

        /**
         * [Sunlit] with a little of the theme's [hue] in it, more for a larger [strength]: the rooms keep their
         * parchment warmth, and each day theme still feels its own.
         */
        fun sunlit(hue: Float, strength: Float = 1f, stageStrength: Float = 1f): NeutralPalette {
            val mix = (0.35f * strength).coerceIn(0f, 0.6f)
            fun Color.retint(amount: Float = mix, minSaturation: Float = 0.08f): Color {
                val hsv = FloatArray(3)
                AndroidColor.colorToHSV(toArgb(), hsv)
                val turned = Color(AndroidColor.HSVToColor(floatArrayOf(hue, (hsv[1] * 1.6f).coerceIn(minSaturation, 1f), hsv[2])))
                return lerp(this, turned, amount)
            }
            return with(Sunlit) {
                NeutralPalette(
                    text = text,
                    onText = onText,
                    container = container.retint(),
                    secondaryContainer = secondaryContainer.retint(),
                    background = background.retint(),
                    surface = surface.retint(mix * 0.6f),
                    dialogSurface = dialogSurface.retint(mix * 0.6f),
                    onSurface = onSurface,
                    onSurfaceVariant = onSurfaceVariant,
                    muted = muted,
                    mutedContainer = mutedContainer.retint(),
                    errorContainer = errorContainer,
                    stageTop = stageTop.retint((mix * 0.5f * stageStrength).coerceAtMost(0.8f)),
                    stageMiddle = stageMiddle.retint((mix * 0.6f * stageStrength).coerceAtMost(0.8f)),
                    stageBottom = stageBottom.retint((mix * 0.7f * stageStrength).coerceAtMost(0.8f)),
                    stageLane = stageLane.retint()
                )
            }
        }

        /**
         * Slate with its slight tint turned to [hue] (0-360), so the backgrounds quietly take on
         * the theme's own color while keeping Slate's brightness. [strength] scales how much tint
         * there is (1 = as much as Slate's blue) and [depth] below 1 makes the darks deeper.
         * [textStrength] tints the text greys separately: a strongly colored night or dusk keeps
         * its text near neutral, since tinting greys that much also dims them.
         */
        fun tinted(hue: Float, strength: Float = 1f, depth: Float = 1f, textStrength: Float = strength): NeutralPalette {
            fun Color.retint(isDark: Boolean = true): Color {
                val hsv = FloatArray(3)
                AndroidColor.colorToHSV(toArgb(), hsv)
                val value = if (isDark) hsv[2] * depth else hsv[2]
                val saturation = hsv[1] * if (isDark) strength else textStrength
                return Color(AndroidColor.HSVToColor(floatArrayOf(hue, saturation.coerceIn(0f, 1f), value.coerceIn(0f, 1f))))
            }
            return with(Slate) {
                NeutralPalette(
                    text = text.retint(isDark = false),
                    onText = onText.retint(),
                    container = container.retint(),
                    secondaryContainer = secondaryContainer.retint(),
                    background = background.retint(),
                    surface = surface.retint(),
                    dialogSurface = dialogSurface.retint(),
                    onSurface = onSurface.retint(isDark = false),
                    onSurfaceVariant = onSurfaceVariant.retint(isDark = false),
                    muted = muted.retint(isDark = false),
                    mutedContainer = mutedContainer.retint(),
                    errorContainer = errorContainer,
                    stageTop = stageTop.retint(),
                    stageMiddle = stageMiddle.retint(),
                    stageBottom = stageBottom.retint(),
                    stageLane = stageLane.retint()
                )
            }
        }
    }
}

object AppThemeManager {

    /**
     * "Your word is a lamp to my feet and a light to my path" (Psalm 119:105). Deep and warm, with
     * honey-gold light and lively companion colors: sky blue for notes to play, fresh green for
     * notes played right, a coral hit line.
     */
    private val lamplightTheme = createTheme(
        id = "lamplight",
        primary = Color(0xFFFAD093),
        customWaitTarget = Color(0xFF5CCFFF),
        customSuccess = Color(0xFF4ADE80),
        customBaseline = Color(0xFFFF8A5C),
        palette = Tint(hue = 28f, strength = 1.35f, depth = 0.88f)
    )

    /** Reverence before His glory (Psalm 29:2). */
    private val classicGoldTheme = createTheme(
        id = "gold",
        primary = Color(0xFFDBB955),
        customWaitTarget = Color(0xFF00D2FF),
        customSuccess = Color(0xFF2EA043),
        customBaseline = Color(0xFFFD9B4A),
        tint = 0.8f
    )


    /** Every theme, in the order the list of [themes] gives them; the first is the default. */
    private val specs: List<ThemeSpec> = listOf(
        lamplightTheme,
        classicGoldTheme,
        createTheme("sunburst", Color(0xFFF1E065)), // Joy that comes in the morning (Ps 30:5)
        createTheme("orange", Color(0xFFFDB080)), // Hope at first light (Lk 1:78)
        // Holy awe, fire that does not consume (Ex 3:2). Warm through and through: an ember-gold keyboard
        // line rather than the derived crimson, and backgrounds that glow faintly like a fireside.
        createTheme(
            "solar", Color(0xFFF87840),
            customBaseline = Color(0xFFFFB258),
            palette = Tint(hue = 22f, strength = 1.3f, depth = 0.92f)
        ),
        // Joy at the reaping: "Those who sow with tears will reap with songs of joy; those who go out weeping,
        // carrying seed to sow, will return with songs of joy, carrying sheaves with them" (Ps 126:5-6). Sun-ripe
        // wheat in a golden field: the stage glows like the field at sunset, the keyboard line is the sheaves.
        // Its sibling, Sowing in Tears, is the first half of the same psalm.
        createTheme(
            "goldenrod", Color(0xFFFCA942),
            customBaseline = Color(0xFFFBD452),
            palette = Tint(hue = 40f, strength = 1.5f),
            stage = listOf(Color(0xFF170F07), Color(0xFF22170A), Color(0xFF3A270C), Color(0xFF2A2014))
        ),
        createTheme("crimson", Color(0xFFF47C84)), // Redemption held by faith (Josh 2:18)
        createTheme("rose", Color(0xFFF4A1CF)), // Tender love (Song 2:1)
        createTheme("cherry", Color(0xFFF8CAE0)), // Renewal, the first to wake (Num 17:8)
        createTheme("lavender", Color(0xFFCDB7E2)), // Rest for the soul (Mt 11:29)
        createTheme("electric_purple", Color(0xFFBE9FF1)), // Wonder (Ps 8:3)
        createTheme("royal_violet", Color(0xFFCD81D6)), // Dignity, a royal priesthood (1 Pet 2:9)
        // Keeping watch: "I meditate on you through the watches of the night" (Ps 63:6), waiting "more
        // than watchmen wait for the morning" (Ps 130:6). One of the few strongly colored themes: a true
        // night-navy all around, moonlight as the accent, and the watchman's lamp as the keyboard line,
        // in the amber of Moods.Watch.
        createTheme(
            "deep_velvet", Color(0xFFB2D0FC),
            // Moods.Watch.core by night (not read from Moods: it depends on isLight, set up below)
            customBaseline = Color(0xFFF5AE42),
            palette = Tint(hue = 222f, strength = 3.4f, depth = 0.95f, textStrength = 1.3f),
            // A night sky: darkest overhead, a faint deep-blue horizon above the keys where the lamp sits
            stage = listOf(Color(0xFF01030A), Color(0xFF040A1A), Color(0xFF0B1631), Color(0xFF101A33)),
            stageOrnament = StageOrnament.Stars
        ),
        // Warm evening communion with God: "may my prayer be set before you like incense, the lifting up
        // of my hands like the evening sacrifice" (Ps 141:2). One of the few strongly colored themes: the
        // whole room in a deep, warm dusk plum, the afterglow of sunset as the accent, and His light as a
        // soft gold keyboard line.
        createTheme(
            "indigo", Color(0xFFE79F9C),
            customBaseline = Color(0xFFF5D38E),
            palette = Tint(hue = 328f, strength = 3f, depth = 1f, textStrength = 1.3f)
        ),
        createTheme("cyan", Color(0xFF6DE1F6)), // Refreshment, thirst met (Jn 4:10)
        // Gentle grace: "I will be like the dew to Israel; he will blossom like a lily" (Hos 14:5). Dew on a
        // garden at sunrise, not frost: a soft fresh sage, a sunrise-peach keyboard line, a warm green morning.
        createTheme(
            "neon_cyan", Color(0xFFBDDBBA),
            customBaseline = Color(0xFFFFC29A),
            palette = Tint(hue = 95f, strength = 1.2f),
            stage = listOf(Color(0xFF0C110E), Color(0xFF121812), Color(0xFF2A1E16), Color(0xFF1C221B))
        ),
        // Calm, being led: "He leads me beside still waters, He restores my soul" (Ps 23:2-3). Warm, not cold:
        // the water stays blue, but evening sunlight lies on it as a soft golden keyboard line, and the room
        // is gently warm.
        createTheme(
            "aqua", Color(0xFF82C5DC),
            customBaseline = Color(0xFFF2CB83),
            palette = Tint(hue = 32f, strength = 1f)
        ),
        createTheme("mint", Color(0xFF79DFB7)), // Blessing that falls in season (Joel 2:23)
        // Full of life, rest and peace: "He makes me lie down in green pastures... He restores my soul" (Ps
        // 23:2-3), and the tender rest of the Beloved's garden: "My beloved is mine and I am his; he browses
        // among the lilies" (Song 2:16), be-shoshanim, as in Maja Sowinska's "Be Szoszanim". Tender living
        // green for the notes, a calm meadow on the stage with a blossom warmth near the keys, and a soft
        // rose-blossom keyboard line for the lilies and roses among the green.
        createTheme(
            "emerald", Color(0xFF95D587),
            customBaseline = Color(0xFFF7AAC4),
            palette = Tint(hue = 125f, strength = 1.6f),
            stage = listOf(Color(0xFF0C1A15), Color(0xFF11231A), Color(0xFF2A2A20), Color(0xFF1A2C20))
        ),
        // New beginnings: "I am doing a new thing; now it springs up" (Is 43:19). Growth out of the earth: the
        // lime notes are young shoots, the keyboard line is rich soil with their light breaking through at
        // its center, and the stage darkens toward the soil below.
        createTheme(
            "lime", Color(0xFFB5E171),
            customBaseline = Color(0xFFA77C56),
            stage = listOf(Color(0xFF07090A), Color(0xFF0A100B), Color(0xFF19140D), Color(0xFF1C1A14))
        ),
        // Faithfulness, flourishing: "like a green olive tree in the house of God" (Ps 52:8). The stage is the
        // tree: the shade of silvery olive leaves above, the warm dark of roots and earth below, and the
        // keyboard line its trunk, in grey-brown bark.
        createTheme(
            "olive", Color(0xFFACB470),
            customBaseline = Color(0xFFB19270),
            stage = listOf(Color(0xFF0E120C), Color(0xFF10120D), Color(0xFF17120C), Color(0xFF1A1D16))
        ),
        // Living faith: "Fine linen, bright and clean... stands for the righteous acts of God's holy people"
        // (Rev 19:8). Faith lived out, woven like the priests' linen with blue thread (Ex 28:5-6), the blue cord
        // worn "so you will remember all the commands of the Lord and do them" (Num 15:38-39). Radiant ivory
        // notes in a warm room, with that living blue thread as the keyboard line.
        createTheme(
            "champagne", Color(0xFFF4EAD5),
            customBaseline = Color(0xFF539AF2),
            palette = Tint(hue = 45f, strength = 1.2f),
            stage = listOf(Color(0xFF12100D), Color(0xFF1A1611), Color(0xFF262016), Color(0xFF221E17))
        ),
        // Security in a living God: "The Lord is my rock, my fortress and my deliverer" (Ps 18:2). Not dead
        // stone: sun-warmed rock, and the keyboard line is the water that flowed from it (Ex 17:6), for
        // "that rock was Christ" (1 Cor 10:4).
        createTheme(
            "titanium", Color(0xFFC8B49C),
            customBaseline = Color(0xFF4DDAE9),
            palette = Tint(hue = 34f, strength = 0.9f)
        ),

        // Deep themes, for evenings and quieter hearts: darker backgrounds and lower, still readable
        // accents. Like the lament psalms, each holds sorrow or night together with trust.
        createTheme( // Longing in sorrow, "deep calls to deep" (Ps 42:7)
            "deep_waters", Color(0xFF5F9FD2),
            palette = Tint(hue = 215f, strength = 1.2f, depth = DEEP_THEME_DEPTH)
        ),
        createTheme( // Communion by candlelight (Lk 22:12)
            "upper_room", Color(0xFFE79A51),
            customBaseline = Color(0xFFFEBD56),
            palette = Tint(hue = 32f, strength = 1.3f, depth = DEEP_THEME_DEPTH)
        ),
        // Through the valley (Ps 23:4): sorrow, fear, anger and wrath, each held where Jesus meets it. Strongly
        // colored dark rooms, like Night Watch; text stays near neutral so it reads easily.
        // Sorrow carried in hope, the first half of Harvest's psalm: "those who go out weeping, carrying seed
        // to sow" (Ps 126:5-6); and Jesus: "unless a kernel of wheat falls to the ground and dies, it remains
        // only a single seed. But if it dies, it produces many seeds" (Jn 12:24). An overcast room, notes
        // falling like rain-grey tears, and a keyboard line of earth holding the seed's hidden gold.
        createTheme(
            "sowing_in_tears", Color(0xFFA7B6C6),
            customBaseline = Color(0xFFC7A667),
            palette = Tint(hue = 215f, strength = 1.6f, depth = 0.85f, textStrength = 1.3f),
            stage = listOf(Color(0xFF0E1218), Color(0xFF12161C), Color(0xFF1C1610), Color(0xFF1A1E25))
        ),
        // Sorrow, grief: "a man of sorrows, and acquainted with grief" (Is 53:3); "Jesus wept" (Jn 11:35).
        // A deep night of grief in grey violet, and a gentle rose keyboard line: His compassion, weeping with us.
        createTheme(
            "man_of_sorrows", Color(0xFFA8A5D2),
            customBaseline = Color(0xFFEDA7B9),
            palette = Tint(hue = 250f, strength = 2.2f, depth = 0.8f, textStrength = 1.3f),
            stage = listOf(Color(0xFF08070F), Color(0xFF0E0C18), Color(0xFF171426), Color(0xFF17152A))
        ),
        // Fear, and the One who stills it: "Peace, be still" (Mk 4:39); "Take courage! It is I. Don't be afraid"
        // (Mt 14:27). A storm-dark sea, notes the pale of foam, and a gold keyboard line: He is in the boat.
        createTheme(
            "storm_on_the_lake", Color(0xFFA4E1E4),
            customBaseline = Color(0xFFEFC469),
            palette = Tint(hue = 195f, strength = 2.4f, depth = 0.8f, textStrength = 1.3f),
            stage = listOf(Color(0xFF080E12), Color(0xFF0B181D), Color(0xFF0F2A30), Color(0xFF12242A))
        ),
        // Anger that is holy: "Zeal for your house will consume me" (Jn 2:17, Ps 69:9), as He clears the temple;
        // He "looked around at them in anger, deeply distressed at their stubborn hearts" (Mk 3:5). A smoldering
        // ember room, copper-flame notes, and a keyboard line of temple gold: anger for what is holy.
        createTheme(
            "zeal", Color(0xFFE57669),
            customBaseline = Color(0xFFF4CC64),
            palette = Tint(hue = 10f, strength = 2.6f, depth = 0.85f, textStrength = 1.3f),
            stage = listOf(Color(0xFF120605), Color(0xFF1E0A07), Color(0xFF3A1408), Color(0xFF2A120E))
        ),
        // Wrath, borne by Him: "My Father, if it is possible, may this cup be taken from me. Yet not as I will"
        // (Mt 26:39); the cup of His wrath (Is 51:17); "we shall be saved from God's wrath through him" (Rom 5:9).
        // A near-black wine room, deep garnet notes, and a keyboard line of pale dawn: after the cup, "It is
        // finished", and the morning.
        createTheme(
            "the_cup", Color(0xFFDC7D96),
            customBaseline = Color(0xFFF1E4BF),
            palette = Tint(hue = 345f, strength = 2.8f, depth = 0.72f, textStrength = 1.3f),
            stage = listOf(Color(0xFF080305), Color(0xFF120509), Color(0xFF200710), Color(0xFF1E0A12))
        ),

        // Out of the depths (Ps 130:1): despair, loneliness, brokenness made whole, numbness, doubt and exhaustion, each answered the way the
        // psalms answer it. Strongly colored dark rooms like the valley's; text stays near neutral.
        // Despair: "Out of the depths I cry to you, Lord" (Ps 130:1); "the deep surrounded me, seaweed was wrapped
        // around my head... But you, Lord my God, brought my life up from the pit" (Jon 2:5-6). A deep-sea room,
        // brightest toward the surface above, sea-green notes, and a keyboard line of the light he lifts us to.
        createTheme(
            "out_of_the_depths", Color(0xFF86C29E),
            customBaseline = Color(0xFFF3DFA2),
            palette = Tint(hue = 160f, strength = 2.4f, depth = 0.75f, textStrength = 1.3f),
            stage = listOf(Color(0xFF0D211D), Color(0xFF07130F), Color(0xFF030806), Color(0xFF0F1E1A))
        ),
        // Loneliness: "I lie awake; I have become like a bird alone on a roof" (Ps 102:7); and Jesus: "not one
        // sparrow falls to the ground outside your Father's care... So don't be afraid" (Mt 10:29-31). A lonely
        // rooftop night in indigo, under the stars "he determines and calls each by name" (Ps 147:4), and a
        // keyboard line in the sparrow's warm brown.
        createTheme(
            "sparrow_alone", Color(0xFF9EA8E6),
            customBaseline = Color(0xFFC9A27A),
            palette = Tint(hue = 232f, strength = 2.6f, depth = 0.85f, textStrength = 1.3f),
            stage = listOf(Color(0xFF05060F), Color(0xFF0A0C1C), Color(0xFF12152B), Color(0xFF14172C)),
            stageOrnament = StageOrnament.Stars
        ),
        // The wayfarer: glory and pain, greatness and brokenness, healed on the road back, as Elijah was. Fire fell from heaven
        // at his prayer on Carmel (1 Ki 18:38); a day later one threat from Jezebel sent him running for his life (1
        // Ki 19:2-3). At Horeb, still saying "I am the only one left, and now they are trying to kill me too", the
        // Lord was not in the wind, the earthquake or the fire, but "after the fire came a gentle whisper" (1 Ki
        // 19:10-12). He was not cast off but sent back to his calling, "Go back the way you came", and told he was
        // never alone: "I reserve seven thousand in Israel" (1 Ki 19:15-18). He went, and on the way he took up the
        // burden again: he found Elisha and threw his cloak around him (1 Ki 19:19). Also Odysseus, coming home with
        // Troy on his conscience; and "take my yoke upon you... my burden is light" (Mt 11:29-30). Hard, with
        // fire in it: a near-black room of iron and old blood, embers glowing low above the keys, notes of scarred,
        // fire-burnished copper, and a keyboard line of flame gold, holding every broken piece together.
        createTheme(
            "wayfarer", Color(0xFFD8844E),
            customBaseline = Color(0xFFF0B85A),
            palette = Tint(hue = 8f, strength = 1.8f, depth = 0.7f, textStrength = 1.2f),
            stage = listOf(Color(0xFF0A0808), Color(0xFF130D0C), Color(0xFF341A0C), Color(0xFF1C1513))
        ),
        // Numbness, relief by forgetting: Odysseus among the lotus, broken and wanting nothing but to forget home.
        // "Are your wonders known in the land of forgetfulness?" (Ps 88:12); "let them drink and forget their
        // poverty and remember their misery no more" (Prov 31:7). Jonah, running from his calling, asleep in the
        // hold through the storm, and "very happy about the plant" whose shade eased him (Jon 1:5, 4:6). Yet the
        // One forgotten does not forget: "Though she may forget, I will not forget you!" (Is 49:15); "I will lead
        // her into the wilderness and speak tenderly to her" (Hos 2:14); "Wake up, sleeper, rise from the dead, and
        // Christ will shine on you" (Eph 5:14). A hazy, drowsy room with soft contrast,
        // dreamy lotus-pink notes, and a keyboard line of dulled honey, sweet and a little faded.
        createTheme(
            "sleeper", Color(0xFFE3B5C8),
            customBaseline = Color(0xFFD9C79A),
            palette = Tint(hue = 320f, strength = 1.2f, depth = 0.9f),
            stage = listOf(Color(0xFF141017), Color(0xFF18131A), Color(0xFF1D1719), Color(0xFF1F1A21))
        ),
        // Doubt: "For now we see through a glass, darkly; but then face to face" (1 Cor 13:12); "I do believe;
        // help me overcome my unbelief!" (Mk 9:24); "Stop doubting and believe" (Jn 20:27). A misty room, notes
        // the grey-green of fog, and a keyboard line of polished bronze, the mirror of Paul's day.
        createTheme(
            "glass_darkly", Color(0xFFA9C8C2),
            customBaseline = Color(0xFFC99A5E),
            palette = Tint(hue = 175f, strength = 1.4f, depth = 0.82f, textStrength = 1.1f),
            stage = listOf(Color(0xFF0B1011), Color(0xFF111819), Color(0xFF1A2122), Color(0xFF172021))
        ),
        // Exhaustion: Elijah "came to a broom bush, sat down under it and prayed that he might die. 'I have had
        // enough, Lord'... an angel touched him and said, 'Get up and eat.' He looked around, and there by his
        // head was some bread baked over hot coals" (1 Ki 19:4-6); "Come to me, all you who are weary" (Mt
        // 11:28). A tired desert night, notes in the broom's grey-green, and a keyboard line of those coals.
        createTheme(
            "broom_tree", Color(0xFFBCCB9F),
            customBaseline = Color(0xFFF0915A),
            palette = Tint(hue = 35f, strength = 1.1f, depth = 0.75f),
            stage = listOf(Color(0xFF0B0A08), Color(0xFF110F0C), Color(0xFF1E140D), Color(0xFF1A1813))
        ),

        // Mercy and return: guilt, shame and regret, each met by forgiveness (Ps 51).
        // Guilt: "Have mercy on me, O God... Cleanse me with hyssop, and I will be clean; wash me, and I will be
        // whiter than snow... Create in me a pure heart" (Ps 51:1, 7, 10); "though your sins are like scarlet,
        // they shall be as white as snow" (Is 1:18). An ash-grey room of repentance, snow-white notes, and a
        // keyboard line of green hyssop.
        createTheme(
            "whiter_than_snow", Color(0xFFE4ECF5),
            customBaseline = Color(0xFF9CBF84),
            palette = Tint(hue = 212f, strength = 0.6f, depth = 0.8f),
            stage = listOf(Color(0xFF0C0D10), Color(0xFF121418), Color(0xFF1E2126), Color(0xFF1A1C21))
        ),
        // Shame: the son who came home rehearsing "I am no longer worthy to be called your son", but "while he
        // was still a long way off, his father saw him and was filled with compassion; he ran to his son" and
        // called for "the best robe... a ring on his finger" (Lk 15:19-22). A dusk road in violet, notes the
        // warm dust of that road, and a keyboard line in the gold of the ring.
        createTheme(
            "way_home", Color(0xFFE8B49B),
            customBaseline = Color(0xFFF2CF7A),
            palette = Tint(hue = 290f, strength = 1.6f, depth = 0.85f, textStrength = 1.2f),
            stage = listOf(Color(0xFF0D0912), Color(0xFF150E18), Color(0xFF2A1A1A), Color(0xFF1E1620))
        ),
        // Regret: Peter denied Him warming himself at a charcoal fire, and "went outside and wept bitterly" (Lk
        // 22:62); by a charcoal fire at dawn, the risen Jesus asked him three times, "Do you love me?" and gave
        // him back his calling (Jn 21:9, 15-17). A charcoal room before dawn, notes the rose of that sunrise
        // over the lake, and a keyboard line of glowing coals.
        createTheme(
            "charcoal_fire", Color(0xFFD9B3CF),
            customBaseline = Color(0xFFF08A4B),
            palette = Tint(hue = 20f, strength = 0.8f, depth = 0.78f),
            stage = listOf(Color(0xFF09080A), Color(0xFF0E0D10), Color(0xFF201310), Color(0xFF18161A))
        ),
    )

    /** Dark themes, as the app has always had them. */
    private val darkThemes: List<AppTheme> = specs.map { it.build() }

    /**
     * The day themes: a set of their own, chosen for daylight, one clear colour each (the design's "Themes by day"
     * board). Each is drawn by hand: [DayTheme.top] and [DayTheme.bottom] are its gold-leaf fill, [DayTheme.line]
     * its keyboard line; everything else follows from them. The first is the default.
     */
    private val dayThemes = listOf(
        // The heart and light of Christ: "The Son is the radiance of God's glory" (Hebrews 1:3), and God "made his
        // light shine in our hearts... the glory of God in the face of Christ" (2 Corinthians 4:6). Gold lit from
        // within: a white-gold source at the top pouring into clear gold, and a keyboard line of that light given
        // out. The heart is in wait mode: the note held out to you, waiting, is a warm rose, a heart offered
        // ("while he was still a long way off, his father saw him", Luke 15:20). Lamplight's counterpart by day.
        DayTheme("radiance", Color(0xFFFFEDB8), Color(0xFFE4A93C), Color(0xFFFFD36E),
            waitColor = Color(0xFFE06A82)),
        // "Fan into flame the gift of God" (2 Timothy 1:6); Upper Room's counterpart
        DayTheme("fan_into_flame", Color(0xFFFFC65E), Color(0xFFF2902E), Color(0xFFFFE08A)),
        // "Arise, shine, for your light has come" (Isaiah 60:1); The Cup's counterpart
        DayTheme("rise_up", Color(0xFFFFF5F0), Color(0xFFEFBCC6), Color(0xFFF4D266), skyHue = 78f, stageStrength = 1.3f,
            waitColor = Color(0xFF4FAE52), successColor = Color(0xFF2A86C8)),
        DayTheme("crimson", Color(0xFFE8707A), Color(0xFFC23B4A), Color(0xFFE6B25A)),
        DayTheme("rose", Color(0xFFF08CB2), Color(0xFFD6588A), Color(0xFFA9C46A)),
        DayTheme("lavender", Color(0xFFAE9BE6), Color(0xFF7F66C8), Color(0xFFE3B860)),
        DayTheme("cyan", Color(0xFF52C6D2), Color(0xFF1A97AA), Color(0xFFE5B45A)),
        DayTheme("mint", Color(0xFF6FD3A8), Color(0xFF2E9F74), Color(0xFFE8A96A)),
        DayTheme("emerald", Color(0xFF8CC66A), Color(0xFF559A35), Color(0xFFEE9DB6)),
        // "More than watchmen wait for the morning" (Psalm 130:6); Night Watch's counterpart
        DayTheme("morning_watch", Color(0xFFFFE3A6), Color(0xFFF2B26C), Color(0xFF8DBCEB), strength = 0.9f, skyHue = 208f, stageStrength = 1.9f),
        DayTheme("olive", Color(0xFFB3BE6A), Color(0xFF738433), Color(0xFF7A5A86)),
        DayTheme("titanium", Color(0xFFC9B08E), Color(0xFF9C7F5A), Color(0xFF3FB8C8), strength = 0.5f),
    )

    private val lightThemes: List<AppTheme> = dayThemes.map { it.build() }

    /**
     * Themes that are one image by night and by day under different names, so switching keeps the image. A theme
     * in both sets with the same id needs no entry; anything else goes to the other side's default.
     */
    private val dayPartners = mapOf(
        "lamplight" to "radiance",
        "deep_velvet" to "morning_watch",
        "upper_room" to "fan_into_flame",
        "the_cup" to "rise_up",
    )

    const val DEFAULT_NIGHT_ID = "lamplight"
    const val DEFAULT_DAY_ID = "radiance"

    /**
     * The theme to show after switching to the other side ([toLight]): the same theme if it exists there, else its
     * partner, else [rememberedId] (that side's last choice), else that side's default.
     */
    fun counterpart(id: String, toLight: Boolean, rememberedId: String?): String {
        val resolved = resolveId(id) ?: id
        val target = if (toLight) lightThemes else darkThemes
        val partner = if (toLight) dayPartners[resolved] else dayPartners.entries.firstOrNull { it.value == resolved }?.key
        return when {
            target.any { it.id == resolved } -> resolved
            partner != null -> partner
            rememberedId != null && target.any { it.id == resolveId(rememberedId) } -> resolveId(rememberedId)!!
            else -> if (toLight) DEFAULT_DAY_ID else DEFAULT_NIGHT_ID
        }
    }

    /**
     * Whether the light themes are in use. Kept here, as snapshot state, so composables and drawing code
     * (moods, [Ink]) all follow it; the ViewModel sets it from the saved choice.
     */
    var isLight by mutableStateOf(false)

    /**
     * Names come from the Bible's imagery of creation, worship and joy. Ids stay as they were, so
     * a saved choice keeps working. By day, the themes are the ones of the current light.
     */
    val themes: List<AppTheme> get() = if (isLight) lightThemes else darkThemes

    val defaultTheme: AppTheme get() = themes.first()

    /**
     * The themes as the picker shows them: by the feeling each expresses, so neighbors read as kin and
     * the choice is first of a feeling, then of a color.
     */
    private val groupIds: List<Pair<Int, List<String>>> = listOf(
        R.string.theme_group_joy_glory to listOf("lamplight", "gold", "sunburst", "goldenrod"),
        // Right after Harvest, so its sibling Sowing in Tears sits beside it; and, as in Psalm 23, the valley
        // comes before the green pastures and still waters
        R.string.theme_group_valley to listOf("sowing_in_tears", "man_of_sorrows", "storm_on_the_lake", "zeal", "the_cup"),
        R.string.theme_group_depths to listOf("out_of_the_depths", "sparrow_alone", "wayfarer", "sleeper", "glass_darkly", "broom_tree"),
        // After the valley and the depths, the way back: Psalm 51's cleansing, then the welcome home
        R.string.theme_group_mercy to listOf("whiter_than_snow", "way_home", "charcoal_fire"),
        R.string.theme_group_hope_love to listOf("orange", "crimson", "rose", "cherry"),
        R.string.theme_group_awe_wonder to listOf("solar", "royal_violet", "electric_purple"),
        R.string.theme_group_peace_rest to listOf("lavender", "aqua", "cyan", "neon_cyan", "mint", "emerald"),
        R.string.theme_group_faithfulness to listOf("lime", "olive", "titanium", "champagne"),
        R.string.theme_group_evening_night to listOf("indigo", "upper_room", "deep_velvet", "deep_waters"),
    )

    private val dayGroupIds: List<Pair<Int, List<String>>> = listOf(
        R.string.theme_group_joy_glory to listOf("radiance", "fan_into_flame", "rise_up"),
        R.string.theme_group_hope_love to listOf("crimson", "rose"),
        R.string.theme_group_peace_rest to listOf("lavender", "cyan", "mint", "emerald"),
        R.string.theme_group_watch_faithfulness to listOf("morning_watch", "olive", "titanium"),
    )

    private fun groupsOf(ids: List<Pair<Int, List<String>>>, list: List<AppTheme>) =
        ids.map { (feeling, members) -> feeling to members.map { id -> list.first { it.id == id } } }

    private val darkGroups = groupsOf(groupIds, darkThemes)
    private val lightGroups = groupsOf(dayGroupIds, lightThemes)

    /** The feeling's name as a string resource, and its themes. */
    val themeGroups: List<Pair<Int, List<AppTheme>>> get() = if (isLight) lightGroups else darkGroups

    /**
     * Themes that were merged into another of the same feeling, so their colors could stay distinct. A
     * saved choice of one moves to the theme that took its place instead of falling back to the default.
     */
    private val mergedThemeIds = mapOf(
        "amber" to "gold",
        "coral" to "solar",
        "copper" to "goldenrod",
        "ruby" to "crimson",
        "chartreuse" to "royal_violet",
        "magenta" to "orange",
        "rose_gold" to "cherry",
        "midnight" to "deep_velvet",
        "sapphire" to "deep_waters",
        "electric_blue" to "aqua",
        "cyber_turquoise" to "aqua",
        "teal" to "emerald",
        "toxic_green" to "emerald",
        "silver" to "champagne",
        "gethsemane" to "olive",
        "beauty_for_ashes" to "upper_room",
        "shadow_of_wings" to "deep_velvet"
    )

    /** The theme id to use for a saved [id], following merged themes to their replacement. */
    fun resolveId(id: String?): String? = mergedThemeIds[id] ?: id

    /** The theme for a saved [id], dark or by day as [light] says (the current light by default). */
    fun getTheme(id: String?, light: Boolean = isLight): AppTheme {
        val resolved = resolveId(id)
        val list = if (light) lightThemes else darkThemes
        return list.find { it.id == resolved } ?: list.first()
    }

    /** A theme's background tint: its hue and how strongly the backgrounds take it on (see [NeutralPalette.tinted]). */
    private data class Tint(val hue: Float, val strength: Float = 1f, val depth: Float = 1f, val textStrength: Float = strength)

    /** One theme as declared, built into its dark and its light version. */
    private class ThemeSpec(
        val id: String,
        val primary: Color,
        val isLightAccent: Boolean,
        val customWaitTarget: Color?,
        val customSuccess: Color?,
        val customBaseline: Color?,
        val tint: Float,
        val palette: Tint?,
        val stage: List<Color>?,
        val stageOrnament: StageOrnament
    ) {
        fun build(): AppTheme {
            val hsv = FloatArray(3)
            AndroidColor.colorToHSV(primary.toArgb(), hsv)
            val hue = hsv[0]
            val sat = hsv[1]
            val valVal = hsv[2]

            val lightColor = Color(AndroidColor.HSVToColor(floatArrayOf(hue, maxOf(0f, sat * 0.4f), minOf(1f, valVal * 1.25f))))
            val upcomingColor = Color(AndroidColor.HSVToColor(floatArrayOf(hue, minOf(1f, sat * 1.05f), valVal * 0.85f)))

            val waitTargetColor = customWaitTarget ?: run {
                val targetHue = if (hue in 160f..220f) {
                    45f
                } else if (hue in 40f..80f) {
                    195f
                } else {
                    (hue + 150f) % 360f
                }
                Color(AndroidColor.HSVToColor(floatArrayOf(targetHue, 0.85f, 1f)))
            }

            val waitTargetHsv = FloatArray(3)
            AndroidColor.colorToHSV(waitTargetColor.toArgb(), waitTargetHsv)
            val waitTargetLightColor = Color(AndroidColor.HSVToColor(floatArrayOf(waitTargetHsv[0], 0.3f, 1f)))

            val targetColor = Color(AndroidColor.HSVToColor(floatArrayOf((hue + 15f) % 360f, minOf(1f, sat * 1.1f), minOf(1f, valVal * 1.1f))))
            val baselineColor = customBaseline ?: Color(AndroidColor.HSVToColor(floatArrayOf((hue - 20f + 360f) % 360f, minOf(1f, sat * 1.2f), 1f)))
            val baselineGlowColor = Color(AndroidColor.HSVToColor(floatArrayOf((hue - 30f + 360f) % 360f, sat, valVal * 0.9f)))

            val successColor = customSuccess ?: run {
                if (hue in 80f..160f) {
                    Color(0xFF00B0FF)
                } else {
                    Color(0xFF2EA043)
                }
            }
            val successLightColor = if (hue in 80f..160f) Color(0xFF80D8FF) else Color(0xFF69C67E)

            // Dark text on the accent wherever it reads better than white: the WCAG contrast of the two
            // is equal at a relative luminance of about 0.18, so soft accents get dark text.
            val resolvedIsLightAccent = isLightAccent || primary.luminance() > 0.179f

            val ownPalette = palette?.let { NeutralPalette.tinted(it.hue, it.strength, it.depth, it.textStrength) }
            return AppTheme(
                id = id,
                primaryColor = primary,
                lightColor = lightColor,
                upcomingColor = upcomingColor,
                waitTargetColor = waitTargetColor,
                waitTargetLightColor = waitTargetLightColor,
                targetColor = targetColor,
                baselineColor = baselineColor,
                baselineGlowColor = baselineGlowColor,
                successColor = successColor,
                successLightColor = successLightColor,
                isLightAccent = resolvedIsLightAccent,
                // Near-gray accents have no real hue to borrow, so they keep Slate
                palette = (ownPalette ?: if (sat < 0.15f || tint <= 0f) NeutralPalette.Slate else NeutralPalette.tinted(hue, strength = tint))
                    .let { base ->
                        if (stage == null) base
                        else base.copy(stageTop = stage[0], stageMiddle = stage[1], stageBottom = stage[2], stageLane = stage[3])
                    },
                stageOrnament = stageOrnament,
                // The accent lit from above, as the design's night buttons
                fill = listOf(lerp(primary, Color.White, 0.28f), primary)
            )
        }

    }

    /**
     * One day theme: its gold-leaf fill from [top] to [bottom], its keyboard [line], and how strongly its hue tints
     * the parchment rooms ([strength]). The accent for text and icons is [bottom] deepened until it reads on the
     * parchment; notes fall in [bottom]'s colour.
     */
    private class DayTheme(
        val id: String, val top: Color, val bottom: Color, val line: Color, val strength: Float = 1f,
        /** The rooms' tint when it isn't the accent's own (Morning Watch: the morning sky), and how strongly the stage takes it. */
        val skyHue: Float? = null, val stageStrength: Float = 1f,
        /** Wait mode's colours when the hue rule doesn't suit (Rise Up: the waited-for notes in fresh green). */
        val waitColor: Color? = null, val successColor: Color? = null
    ) {
        fun build(): AppTheme {
            val hue = hueOf(bottom)
            val accent = bottom.inDaylight(0.2f)
            // Waiting notes in a colour apart from the theme's own: amber for blue themes, sky blue for the rest
            val wait = waitColor ?: if (hue in 190f..250f) Color(0xFFE0952E) else Color(0xFF3E93CF)
            val success = successColor ?: if (hue in 90f..170f) Color(0xFF2A86C8) else Color(0xFF3C9A52)
            return AppTheme(
                id = id,
                primaryColor = accent,
                lightColor = top,
                upcomingColor = bottom.inDaylight(0.36f),
                waitTargetColor = wait,
                waitTargetLightColor = lerp(wait, Color.White, 0.55f),
                targetColor = lerp(bottom, top, 0.4f).inDaylight(0.42f),
                baselineColor = line.inDaylight(0.4f),
                baselineGlowColor = line,
                successColor = success,
                successLightColor = lerp(success, Color.White, 0.5f),
                isLightAccent = accent.luminance() > 0.179f,
                palette = NeutralPalette.sunlit(skyHue ?: hue, strength, stageStrength),
                stageOrnament = StageOrnament.None,
                isLight = true,
                fill = listOf(top, bottom)
            )
        }
    }

    /** How much darker the deep themes' backgrounds are than the others'. */
    private const val DEEP_THEME_DEPTH = 0.8f

    private fun createTheme(
        id: String,
        primary: Color,
        isLightAccent: Boolean = false,
        customWaitTarget: Color? = null,
        customSuccess: Color? = null,
        customBaseline: Color? = null,
        /** How strongly the backgrounds take on the theme's color; 0 keeps plain Slate. */
        tint: Float = 0.9f,
        palette: Tint? = null,
        /** The falling-notes stage from top to bottom, then its lane lines; the palette's own otherwise. */
        stage: List<Color>? = null,
        stageOrnament: StageOrnament = StageOrnament.None
    ) = ThemeSpec(id, primary, isLightAccent, customWaitTarget, customSuccess, customBaseline, tint, palette, stage, stageOrnament)
}

/**
 * The accent for shapes that shine (played keys, loop handles, frames, switches, the progress fill): by day the
 * theme's own gold, as the design has it, not the deeper accent kept for text; at night the accent itself.
 */
val AppTheme.litColor: Color get() = if (isLight) fill?.lastOrNull() ?: primaryColor else primaryColor

/**
 * This color deepened, keeping its hue, until its relative luminance is at most [maxLuminance]: a little
 * more saturated as it darkens, so it stays a color in the light rather than turning muddy (and golds lean amber).
 */
internal fun Color.inDaylight(maxLuminance: Float): Color {
    if (luminance() <= maxLuminance) return this
    val hsv = FloatArray(3)
    AndroidColor.colorToHSV(toArgb(), hsv)
    var color = this
    while (color.luminance() > maxLuminance && hsv[2] > 0.05f) {
        hsv[2] -= 0.01f
        hsv[1] = (hsv[1] + 0.014f).coerceAtMost(1f)
        // Yellow darkened turns olive: golds and yellows lean toward amber instead, as sunlit gold does
        if (hsv[0] in 38f..75f) hsv[0] -= 0.35f
        color = Color(AndroidColor.HSVToColor(floatArrayOf(hsv[0], hsv[1], hsv[2])))
    }
    return color.copy(alpha = alpha)
}

private fun hueOf(color: Color): Float = FloatArray(3).also { AndroidColor.colorToHSV(color.toArgb(), it) }[0]

/**
 * The color for text, icons and hairlines that used to be plain white: white at night, the warm
 * ink of the light themes by day. Not for text on an accent, which keeps its own rule.
 */
val Ink: Color get() = if (AppThemeManager.isLight) NeutralPalette.Sunlit.text else Color.White

val LocalAppTheme = compositionLocalOf { AppThemeManager.defaultTheme }

/** The themes' names: one string resource each, by theme id (night and day themes of one id share a name). */
object AppThemeNames {
    fun of(id: String): Int = when (id) {
        "lamplight" -> R.string.theme_lamplight
        "gold" -> R.string.theme_gold
        "sunburst" -> R.string.theme_sunburst
        "orange" -> R.string.theme_orange
        "solar" -> R.string.theme_solar
        "goldenrod" -> R.string.theme_goldenrod
        "crimson" -> R.string.theme_crimson
        "rose" -> R.string.theme_rose
        "cherry" -> R.string.theme_cherry
        "lavender" -> R.string.theme_lavender
        "electric_purple" -> R.string.theme_electric_purple
        "royal_violet" -> R.string.theme_royal_violet
        "deep_velvet" -> R.string.theme_deep_velvet
        "indigo" -> R.string.theme_indigo
        "cyan" -> R.string.theme_cyan
        "neon_cyan" -> R.string.theme_neon_cyan
        "aqua" -> R.string.theme_aqua
        "mint" -> R.string.theme_mint
        "emerald" -> R.string.theme_emerald
        "lime" -> R.string.theme_lime
        "olive" -> R.string.theme_olive
        "champagne" -> R.string.theme_champagne
        "titanium" -> R.string.theme_titanium
        "deep_waters" -> R.string.theme_deep_waters
        "upper_room" -> R.string.theme_upper_room
        "sowing_in_tears" -> R.string.theme_sowing_in_tears
        "man_of_sorrows" -> R.string.theme_man_of_sorrows
        "storm_on_the_lake" -> R.string.theme_storm_on_the_lake
        "zeal" -> R.string.theme_zeal
        "the_cup" -> R.string.theme_the_cup
        "out_of_the_depths" -> R.string.theme_out_of_the_depths
        "sparrow_alone" -> R.string.theme_sparrow_alone
        "wayfarer" -> R.string.theme_wayfarer
        "sleeper" -> R.string.theme_sleeper
        "glass_darkly" -> R.string.theme_glass_darkly
        "broom_tree" -> R.string.theme_broom_tree
        "whiter_than_snow" -> R.string.theme_whiter_than_snow
        "way_home" -> R.string.theme_way_home
        "charcoal_fire" -> R.string.theme_charcoal_fire
        "radiance" -> R.string.theme_radiance
        "fan_into_flame" -> R.string.theme_fan_into_flame
        "rise_up" -> R.string.theme_rise_up
        "morning_watch" -> R.string.theme_morning_watch
        else -> R.string.theme_lamplight
    }
}
