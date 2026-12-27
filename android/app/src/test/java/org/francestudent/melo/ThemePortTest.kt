package org.francestudent.melo

import org.francestudent.melo.ui.AppSkin
import org.francestudent.melo.ui.AppTheme
import org.francestudent.melo.ui.BackdropKind
import org.francestudent.melo.ui.CustomColors
import org.francestudent.melo.ui.CustomTheme
import org.francestudent.melo.ui.HexPair
import org.francestudent.melo.ui.Looks
import org.francestudent.melo.ui.MarkKind
import org.francestudent.melo.ui.ScrubberKind
import org.francestudent.melo.ui.SignatureArt
import org.francestudent.melo.ui.SignatureThemes
import org.francestudent.melo.ui.StageKind
import org.francestudent.melo.ui.ThemeContrast
import org.francestudent.melo.ui.ThemeCornerKind
import org.francestudent.melo.ui.ThemeGallery
import org.francestudent.melo.ui.ThemeJson
import org.francestudent.melo.ui.ThemeReadError
import org.francestudent.melo.ui.ThemeReadException
import org.francestudent.melo.ui.ThemeSharing
import org.francestudent.melo.ui.ThemeTypeWeight
import org.francestudent.melo.ui.ThemeTypeWidth
import org.francestudent.melo.ui.isNightHour
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class ThemePortTest {
    private val gapTheme = """
        {
          "format": "melo-theme",
          "version": 1,
          "theme": {
            "name": "Abysses",
            "base": "aurora",
            "mode": "dark",
            "colors": {
              "background": "E8F2F7/04141F",
              "surface": "FFFFFF/0B2433",
              "elevated": "CFE4EE/143A50",
              "field": "DCECF3/0F2D40",
              "solid": "FFFFFF/0F2D40",
              "textSecondary": "3D5866/A9C8D8",
              "accent": "00607A/5FE0F5",
              "fill": "5FE0F5/5FE0F5",
              "onFill": "00222B/00222B",
              "second": "3F4FB0/9FB0FF",
              "outline": "5B8A9E/5FE0F5"
            },
            "typeface": "rounded",
            "headingWeight": "semibold",
            "panelRadius": 24,
            "tileRadius": 16,
            "controlRadius": 24,
            "artworkRatio": 0.16,
            "outlineOpacity": 0.25,
            "backdrop": "lights",
            "stage": "halo",
            "scrubber": "wave",
            "mark": "capsule"
          }
        }
    """.trimIndent()

    @Test fun readsTheThemeFilesOfTheGallery() {
        val theme = ThemeSharing.galleryTheme(gapTheme)
        assertEquals("Abysses", theme.name)
        assertEquals(AppSkin.Aurora, theme.base)
        assertEquals(AppTheme.Dark, theme.mode)
        assertEquals(24f, theme.panelRadius)
        assertEquals(0.16f, theme.artworkRatio)
        assertEquals(0.25f, theme.outlineOpacity)
        assertEquals(BackdropKind.Lights, theme.backdrop)
        assertEquals(StageKind.Halo, theme.stage)
        // Defaults fill the missing fields, like on iOS.
        assertEquals("MELO", theme.backdropWord)
        assertEquals(1f, theme.panelOpacity)
        assertEquals(HexPair(0x00607A, 0x5FE0F5), theme.colors.accent)
    }

    @Test fun roundTripKeepsEveryValueAndRenewsTheIdentifier() {
        val theme = CustomTheme(
            name = "Mon thème",
            base = AppSkin.Disco,
            mode = AppTheme.Light,
            colors = CustomColors.generated(0xFF3366),
            corner = ThemeCornerKind.Cut,
            panelRadius = 18f,
            tileRadius = 9f,
            controlRadius = 30f,
            playRadius = 22f,
            artworkRatio = 0.12f,
            outlineWidth = 2f,
            outlineOpacity = 0.6f,
            panelOpacity = 0.8f,
            hasHardShadow = true,
            outlinesControls = true,
            backdrop = BackdropKind.Acid,
            backdropStrength = 0.5f,
            backdropWord = "acid",
            stage = StageKind.Vapor,
            scrubber = ScrubberKind.Tape,
            mark = MarkKind.Heart,
            uppercasesHeadings = true,
            headingWeight = ThemeTypeWeight.Black,
        ).sanitized()
        val text = ThemeJson.encodeEnvelope(theme)
        assertTrue(text.contains("\"format\": \"melo-theme\""))
        val read = ThemeSharing.theme(text)
        assertNotNull(read)
        assertNotEquals(theme.id, read.id)
        assertEquals(theme.sanitized().copy(id = read.id), read)
        assertEquals("ACID", read.backdropWord)
    }

    @Test fun rejectsBrokenOrNewerFiles() {
        try {
            ThemeSharing.theme("{\"format\":\"melo-theme\",\"version\":2,\"theme\":{}}")
            fail("A newer version must be refused")
        } catch (error: ThemeReadException) {
            assertEquals(ThemeReadError.NewerVersion, error.error)
        }
        try {
            ThemeSharing.theme("{\"format\":\"other\",\"version\":1}")
            fail("Another format must be refused")
        } catch (error: ThemeReadException) {
            assertEquals(ThemeReadError.Unreadable, error.error)
        }
        try {
            ThemeSharing.theme("not json")
            fail("Broken JSON must be refused")
        } catch (error: ThemeReadException) {
            assertEquals(ThemeReadError.Unreadable, error.error)
        }
    }

    @Test fun sanitizesOutOfRangeValues() {
        val theme = CustomTheme(
            name = "   ",
            backdropWord = "a b-c12!4567890",
            panelRadius = 99f,
            artworkRatio = -1f,
            panelOpacity = 0.05f,
            stageScale = 5f,
            outlineWidth = 12f,
        ).sanitized()
        assertEquals(CustomTheme.DEFAULT_NAME, theme.name)
        assertEquals("ABC124567", theme.backdropWord)
        assertEquals(40f, theme.panelRadius)
        assertEquals(0f, theme.artworkRatio)
        assertEquals(0.2f, theme.panelOpacity)
        assertEquals(1f, theme.stageScale)
        assertEquals(5f, theme.outlineWidth)
    }

    @Test fun contrastFixesUnreadableColors() {
        val colors = CustomColors.madeReadable(
            CustomColors.generated(0x336699).copy(
                background = HexPair(0xF0F0F0, 0x101010),
                textSecondary = HexPair(0xEEEEEE, 0x222222),
                accent = HexPair(0xFFFFFF, 0x000000),
            ),
        )
        assertTrue(ThemeContrast.ratio(colors.textSecondary.light, colors.background.light) >= ThemeContrast.MINIMUM)
        assertTrue(ThemeContrast.ratio(colors.textSecondary.dark, colors.background.dark) >= ThemeContrast.MINIMUM)
        assertTrue(ThemeContrast.ratio(colors.accent.light, colors.background.light) >= ThemeContrast.MINIMUM)
        assertTrue(ThemeContrast.ratio(colors.accent.dark, colors.background.dark) >= ThemeContrast.MINIMUM)
        assertEquals(colors, CustomColors.madeReadable(colors))
    }

    @Test fun generatedPalettesAreReadableInBothModes() {
        for (seed in listOf(0x7C5CFFL, 0xFF3DA5L, 0x00AACCL, 0x808080L, 0xFFFFFFL, 0x000000L)) {
            val colors = CustomColors.generated(seed)
            for (dark in listOf(false, true)) {
                val background = colors.background.inMode(dark)
                assertTrue(ThemeContrast.ratio(colors.textSecondary.inMode(dark), background) >= ThemeContrast.MINIMUM)
                assertTrue(ThemeContrast.ratio(colors.accent.inMode(dark), background) >= ThemeContrast.MINIMUM)
                assertTrue(ThemeContrast.ratio(colors.onFill.inMode(dark), colors.fill.inMode(dark)) >= ThemeContrast.MINIMUM)
            }
        }
    }

    @Test fun copiesOfOriginalThemesKeepTheirLook() {
        val hardtekk = CustomTheme.copying(AppSkin.Hardtekk, "Hardtekk")
        assertEquals("Hardtekk perso", hardtekk.name)
        assertEquals(AppSkin.Hardtekk, hardtekk.base)
        assertEquals(ThemeTypeWidth.Compressed, hardtekk.headingWidth)
        assertTrue(hardtekk.uppercasesHeadings)
        assertEquals(hardtekk, hardtekk.sanitized())

        for (skin in AppSkin.entries) {
            val look = Looks.forSkin(skin, dark = !skin.preferredLight)
            assertTrue(look.colors.background != look.colors.accent)
            val other = Looks.forSkin(skin, dark = skin.preferredLight)
            assertTrue(look.colors.background != other.colors.background)
        }
    }

    @Test fun signatureThemesHaveFixedIdentifiers() {
        assertEquals(10, SignatureThemes.all.size)
        val acid = SignatureThemes.theme(SignatureArt.Acid)
        assertEquals("4D454C4F-0000-4000-8000-000000000001", acid.id)
        assertTrue(SignatureThemes.contains(acid))
        assertNotNull(SignatureThemes.artOf(acid.id))
        val accents = SignatureThemes.all.map { it.colors.accent.dark }.distinct()
        assertEquals(10, accents.size)
    }

    @Test fun galleryEntriesStayInsideTheFolder() {
        val entries = ThemeGallery.entries(
            """{"themes":[{"file":"abysses.json","author":"Melo"},{"file":"../secret.json","author":"X"},{"file":"index.json","author":"X"},{"file":"a/b.json","author":"X"},{"file":"braise.json","author":"Melo"}]}""",
        )
        assertEquals(listOf("abysses.json", "braise.json"), entries.map { it.file })
        assertEquals(listOf("Melo", "Melo"), entries.map { it.author })
    }

    @Test fun automaticThemeFollowsTheHours() {
        assertTrue(isNightHour(23, 7, 19))
        assertTrue(isNightHour(2, 7, 19))
        assertTrue(isNightHour(19, 7, 19))
        assertTrue(!isNightHour(7, 7, 19))
        assertTrue(!isNightHour(14, 7, 19))
        // A night that starts before the day, like 22 h to 6 h.
        assertTrue(isNightHour(22, 6, 22))
        assertTrue(!isNightHour(5, 22, 22) == false)
    }
}
