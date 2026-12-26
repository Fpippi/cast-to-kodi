package it.franc.casttokodi

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceTest {
    @Test
    fun senzaSceltaEFireTv() {
        // Chi aveva già l'app prima della scelta continua come prima
        assertEquals(DeviceKind.FIRE_TV, deviceKind(null))
        assertEquals(DeviceKind.FIRE_TV, deviceKind("boh"))
        DeviceKind.entries.forEach { assertEquals(it, deviceKind(it.id)) }
    }

    @Test
    fun adbSoloSuFireTvEAndroidTv() {
        assertTrue(usesAdb(DeviceKind.FIRE_TV))
        assertTrue(usesAdb(DeviceKind.ANDROID_TV))
        assertFalse(usesAdb(DeviceKind.OTHER))
    }

    @Test
    fun aiutiDiversiPerDispositivo() {
        assertTrue(manualIpHelp(DeviceKind.FIRE_TV).contains("Fire TV"))
        assertFalse(manualIpHelp(DeviceKind.OTHER).contains("Fire TV"))
        assertFalse(manualIpHelp(DeviceKind.ANDROID_TV).contains("Fire TV"))
        assertNotEquals(adbSwitchHelp(DeviceKind.FIRE_TV), adbSwitchHelp(DeviceKind.ANDROID_TV))
        assertEquals("TV", deviceShort(DeviceKind.ANDROID_TV))
    }
}
