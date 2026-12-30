package com.forge.workout.wear

import com.forge.workout.wear.data.WearRestSoundOverride
import com.forge.workout.wear.data.WearRestSoundPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WearRestSoundPolicyTest {

    @Test
    fun `effectiveSoundEnabled follows phone by default and honors overrides`() {
        assertTrue(WearRestSoundPolicy.effectiveSoundEnabled(true, WearRestSoundOverride.FOLLOW_PHONE))
        assertFalse(WearRestSoundPolicy.effectiveSoundEnabled(false, WearRestSoundOverride.FOLLOW_PHONE))

        assertFalse(WearRestSoundPolicy.effectiveSoundEnabled(true, WearRestSoundOverride.MUTED))
        assertFalse(WearRestSoundPolicy.effectiveSoundEnabled(false, WearRestSoundOverride.MUTED))

        assertTrue(WearRestSoundPolicy.effectiveSoundEnabled(true, WearRestSoundOverride.ENABLED))
        assertTrue(WearRestSoundPolicy.effectiveSoundEnabled(false, WearRestSoundOverride.ENABLED))
    }

    @Test
    fun `toggledOverride returns FOLLOW_PHONE when toggling back to phone setting`() {
        assertEquals(
            WearRestSoundOverride.MUTED,
            WearRestSoundPolicy.toggledOverride(true, WearRestSoundOverride.FOLLOW_PHONE),
        )
        assertEquals(
            WearRestSoundOverride.FOLLOW_PHONE,
            WearRestSoundPolicy.toggledOverride(true, WearRestSoundOverride.MUTED),
        )
        assertEquals(
            WearRestSoundOverride.MUTED,
            WearRestSoundPolicy.toggledOverride(true, WearRestSoundOverride.ENABLED),
        )

        assertEquals(
            WearRestSoundOverride.ENABLED,
            WearRestSoundPolicy.toggledOverride(false, WearRestSoundOverride.FOLLOW_PHONE),
        )
        assertEquals(
            WearRestSoundOverride.FOLLOW_PHONE,
            WearRestSoundPolicy.toggledOverride(false, WearRestSoundOverride.ENABLED),
        )
        assertEquals(
            WearRestSoundOverride.ENABLED,
            WearRestSoundPolicy.toggledOverride(false, WearRestSoundOverride.MUTED),
        )
    }

    @Test
    fun `fromStorageName falls back to FOLLOW_PHONE for null or unknown values`() {
        assertEquals(WearRestSoundOverride.FOLLOW_PHONE, WearRestSoundOverride.fromStorageName(null))
        assertEquals(WearRestSoundOverride.FOLLOW_PHONE, WearRestSoundOverride.fromStorageName(""))
        assertEquals(WearRestSoundOverride.FOLLOW_PHONE, WearRestSoundOverride.fromStorageName("UNKNOWN"))
        assertEquals(WearRestSoundOverride.MUTED, WearRestSoundOverride.fromStorageName("MUTED"))
        assertEquals(WearRestSoundOverride.ENABLED, WearRestSoundOverride.fromStorageName("ENABLED"))
        assertEquals(WearRestSoundOverride.FOLLOW_PHONE, WearRestSoundOverride.fromStorageName("FOLLOW_PHONE"))
    }
}
