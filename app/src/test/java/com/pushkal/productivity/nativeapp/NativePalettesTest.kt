package com.pushkal.productivity.nativeapp

import org.junit.Assert.*
import org.junit.Test

class NativePalettesTest {
    @Test fun everyPaletteHasDistinctLightAndDarkSurfaces() {
        AppPalette.values().forEach { palette ->
            val light=NativePalettes.tokens(palette,false); val dark=NativePalettes.tokens(palette,true)
            assertNotEquals(light.background,dark.background)
            assertNotEquals(light.surface,dark.surface)
        }
    }
    @Test fun allElevenThemesAreRegistered() {
        assertEquals(setOf("Forest","Ocean","Lavender","Sunset","Rose","Midnight","Monochrome","Mint","Clay","Dusk","Citrus"),
            AppPalette.values().map { it.label }.toSet())
    }
    @Test fun systemLightAndDarkAppearanceModesExist() {
        assertEquals(setOf(AppearanceMode.SYSTEM,AppearanceMode.LIGHT,AppearanceMode.DARK),AppearanceMode.values().toSet())
    }
}
