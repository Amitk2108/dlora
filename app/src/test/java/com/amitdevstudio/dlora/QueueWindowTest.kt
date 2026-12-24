package com.amitdevstudio.dlora

import com.amitdevstudio.dlora.download.Window
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QueueWindowTest {
    @Test fun windows() {
        assertTrue(Window.open(-1, -1, 600))
        assertTrue(Window.open(9 * 60, 17 * 60, 12 * 60))
        assertFalse(Window.open(9 * 60, 17 * 60, 17 * 60))
        // 22:00 to 06:00 passes midnight.
        assertTrue(Window.open(22 * 60, 6 * 60, 23 * 60))
        assertTrue(Window.open(22 * 60, 6 * 60, 5 * 60))
        assertFalse(Window.open(22 * 60, 6 * 60, 12 * 60))
        assertTrue(Window.open(22 * 60, -1, 22 * 60))
        assertFalse(Window.open(22 * 60, -1, 21 * 60))
    }
}
