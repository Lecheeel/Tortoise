package io.github.lecheeel.tortoise.service

import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RootVolumeEventParserTest {
    @Test
    fun parsesVolumeDownAndVolumeUpTransitionsFromGeteventOutput() {
        assertEquals(
            RootVolumeEvent(KeyEvent.KEYCODE_VOLUME_DOWN, RootVolumeEvent.Action.DOWN),
            RootVolumeEventParser.parse("[ 123.456789] /dev/input/event1: EV_KEY KEY_VOLUMEDOWN DOWN")
        )
        assertEquals(
            RootVolumeEvent(KeyEvent.KEYCODE_VOLUME_UP, RootVolumeEvent.Action.UP),
            RootVolumeEventParser.parse("[ 123.556789] /dev/input/event0: EV_KEY KEY_VOLUMEUP UP")
        )
    }

    @Test
    fun ignoresUnrelatedKeysAndKernelRepeatEvents() {
        assertNull(RootVolumeEventParser.parse("[ 123.456789] /dev/input/event1: EV_KEY KEY_POWER DOWN"))
        assertNull(RootVolumeEventParser.parse("[ 123.456789] /dev/input/event1: EV_KEY KEY_VOLUMEDOWN 2"))
    }
}
