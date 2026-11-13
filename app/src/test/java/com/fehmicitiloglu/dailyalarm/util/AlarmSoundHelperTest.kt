package com.fehmicitiloglu.dailyalarm.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AlarmSoundHelperTest {

    @Test
    fun `normalizeSoundUri treats null and blank strings as system default`() {
        assertNull(AlarmSoundHelper.normalizeSoundUri(null))
        assertNull(AlarmSoundHelper.normalizeSoundUri(""))
        assertNull(AlarmSoundHelper.normalizeSoundUri("   \t\n "))
    }

    @Test
    fun `normalizeSoundUri canonicalizes silent sentinel case-insensitively`() {
        assertEquals(AlarmSoundHelper.SILENT_SOUND_URI, AlarmSoundHelper.normalizeSoundUri("silent"))
        assertEquals(AlarmSoundHelper.SILENT_SOUND_URI, AlarmSoundHelper.normalizeSoundUri(" SILENT "))
        assertTrue(AlarmSoundHelper.isSilentSound("Silent"))
        assertTrue(AlarmSoundHelper.isSilentSound("silent"))
    }

    @Test
    fun `normalizeSoundUri trims valid uris and isSilentSound returns false for normal sounds`() {
        val raw = "  content://media/internal/audio/media/42  "
        assertEquals("content://media/internal/audio/media/42", AlarmSoundHelper.normalizeSoundUri(raw))
        assertFalse(AlarmSoundHelper.isSilentSound(raw))
        assertFalse(AlarmSoundHelper.isSilentSound(null))
        assertFalse(AlarmSoundHelper.isSilentSound(""))
    }
}
