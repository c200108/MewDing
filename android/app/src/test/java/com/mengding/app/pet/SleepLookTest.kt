package com.mengding.app.pet

import com.mengding.app.data.ConfigState
import com.mengding.app.data.Pet
import com.mengding.app.logic.PetSim
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/** 睡着时头上的动作和名字牌上的话要对得上 */
class SleepLookTest {
    private val pet = Pet(id = "a", species = "cat", name = "咪咪", stamina = 50f)

    @Test fun lulledPetSleepsInsteadOfRunningFlat() {
        val st = ConfigState()
        assertEquals("sleep", PetFx.actionFor(pet.copy(sleeping = true, lulled = true, stamina = 20f), st, isOuting = false))
        assertEquals("sleep", PetFx.actionFor(pet.copy(sleeping = true, stamina = 50f), st, isOuting = false))
        assertEquals("exhausted", PetFx.actionFor(pet.copy(sleeping = true, stamina = 20f), st, isOuting = false))
        assertEquals("exhausted", PetFx.actionFor(pet.copy(stamina = 5f), st, isOuting = false))
    }

    @Test fun dozingAtNightIsNotLively() {
        val fine = pet.copy(stamina = 95f, satiety = 95f, hydration = 95f)
        assertEquals("睡着了", PetSim.describe(fine, dozing = true))
        assertNotEquals("睡着了", PetSim.describe(fine))
    }
}
