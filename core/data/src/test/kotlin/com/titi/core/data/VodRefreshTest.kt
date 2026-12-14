package com.titi.core.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VodRefreshTest {
    private val hour = 3_600_000L
    private val now = 1_000 * hour

    @Test fun jamaisCharge_aRecharger() = assertTrue(VodRefresh.isDue(lastLoaded = 0, now = now))

    @Test fun chargeIlYaUneHeure_rienAFaire() = assertFalse(VodRefresh.isDue(lastLoaded = now - hour, now = now))

    @Test fun chargeIlYaPlusDUnJour_aRecharger() = assertTrue(VodRefresh.isDue(lastLoaded = now - 25 * hour, now = now))

    @Test fun horlogeRecule_aRecharger() = assertTrue(VodRefresh.isDue(lastLoaded = now + hour, now = now))
}
