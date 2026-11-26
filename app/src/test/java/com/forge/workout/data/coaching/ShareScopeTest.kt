package com.forge.workout.data.coaching

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShareScopeTest {

    @Test
    fun defaultShareScopeHasAllReadEnabledAndAllowEditDisabled() {
        val def = ShareScope.DEFAULT
        assertTrue(def.routines)
        assertTrue(def.exercises)
        assertTrue(def.mesocycles)
        assertTrue(def.sessions)
        assertTrue(def.bodyweight)
        assertTrue(def.measurements)
        assertFalse(def.allowEdit.routines)
        assertFalse(def.allowEdit.exercises)
        assertFalse(def.allowEdit.mesocycles)
    }

    @Test
    fun disablingReadAutoDisablesMatchingAllowEdit() {
        val enabled = ShareScope.DEFAULT
            .withAllowEditFlag(AllowEditCategory.ROUTINES, true)
            .withAllowEditFlag(AllowEditCategory.EXERCISES, true)
            .withAllowEditFlag(AllowEditCategory.MESOCYCLES, true)

        assertTrue(enabled.isEditable(AllowEditCategory.ROUTINES))
        assertTrue(enabled.isEditable(AllowEditCategory.EXERCISES))
        assertTrue(enabled.isEditable(AllowEditCategory.MESOCYCLES))

        val afterDisable = enabled.withReadFlag(ShareCategory.ROUTINES, false)
        assertFalse(afterDisable.routines)
        assertFalse(afterDisable.allowEdit.routines)
        assertTrue(afterDisable.allowEdit.exercises)
        assertTrue(afterDisable.allowEdit.mesocycles)
    }

    @Test
    fun enablingAllowEditWhileReadDisabledRemainsFalse() {
        val noMesoRead = ShareScope.DEFAULT.withReadFlag(ShareCategory.MESOCYCLES, false)
        val attempted = noMesoRead.withAllowEditFlag(AllowEditCategory.MESOCYCLES, true)
        assertEquals(noMesoRead, attempted)
        assertFalse(attempted.allowEdit.mesocycles)
    }
}
