package com.fanhua.camera.ui.camera.filter

import com.fanhua.camera.camera.filters.FilterPreset
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class FilterIconMappingTest {
    @Test
    fun everyPresetHasAnIntentionalPhotographicIcon() {
        FilterPreset.entries.forEach { preset ->
            assertNotEquals(
                "Missing icon mapping for ${preset.name}",
                FilterIconKind.PALETTE,
                iconKindForPreset(preset.name, preset.group.name)
            )
        }
    }

    @Test
    fun unknownNamesUseOnlyGroupFallbacks() {
        assertEquals(FilterIconKind.LEICA_BADGE, iconKindForPreset("NEW_LOOK", "LEICA"))
        assertEquals(FilterIconKind.CINEMA, iconKindForPreset("NEW_FILM", "FILM"))
        assertEquals(FilterIconKind.CUSTOM, iconKindForPreset("IMPORTED", "CUSTOM"))
        assertEquals(FilterIconKind.PALETTE, iconKindForPreset("UNKNOWN", "STYLE"))
    }
}
