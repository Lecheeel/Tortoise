package io.github.lecheeel.tortoise.service

import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VolumeKeyGestureDetectorTest {
    @Test
    fun shortPressDispatchesOnceOnMatchingRelease() {
        val detector = VolumeKeyGestureDetector()
        assertTrue(detector.onDown(KeyEvent.KEYCODE_VOLUME_DOWN, 100))
        assertEquals(KeyEvent.KEYCODE_VOLUME_DOWN, detector.onUp(KeyEvent.KEYCODE_VOLUME_DOWN))
        assertNull(detector.onUp(KeyEvent.KEYCODE_VOLUME_DOWN))
    }

    @Test
    fun longPressDispatchesAtThresholdAndReleaseDoesNotRepeatIt() {
        val detector = VolumeKeyGestureDetector()
        detector.onDown(KeyEvent.KEYCODE_VOLUME_UP, 100)
        assertNull(detector.onLongPressTimeout(749, 650))
        assertEquals(KeyEvent.KEYCODE_VOLUME_UP, detector.onLongPressTimeout(750, 650))
        assertNull(detector.onLongPressTimeout(800, 650))
        assertNull(detector.onUp(KeyEvent.KEYCODE_VOLUME_UP))
    }

    @Test
    fun mismatchedReleaseKeepsTheActivePress() {
        val detector = VolumeKeyGestureDetector()
        detector.onDown(KeyEvent.KEYCODE_VOLUME_DOWN, 100)
        assertNull(detector.onUp(KeyEvent.KEYCODE_VOLUME_UP))
        assertEquals(KeyEvent.KEYCODE_VOLUME_DOWN, detector.onUp(KeyEvent.KEYCODE_VOLUME_DOWN))
        detector.onDown(KeyEvent.KEYCODE_VOLUME_UP, 200)
        detector.reset()
        assertNull(detector.onLongPressTimeout(1000, 300))
    }
}
