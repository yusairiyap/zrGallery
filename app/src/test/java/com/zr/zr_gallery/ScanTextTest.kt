package com.zr.zr_gallery

import com.zr.zr_gallery.data.ScanProgress
import org.junit.Assert.assertEquals
import org.junit.Test

class ScanTextTest {
    @Test fun saysHowLongIsLeft() {
        assertEquals("Getting ready", ScanProgress(true).text())
        assertEquals("57 of 9767", ScanProgress(true, 57, 9767).text())
        assertEquals("57 of 9767 · about 40 min left", ScanProgress(true, 57, 9767, null, 40).text())
        assertEquals("57 of 9767 · about 2 hours left", ScanProgress(true, 57, 9767, null, 100).text())
        assertEquals("9760 of 9767 · almost done", ScanProgress(true, 9760, 9767, null, 0).text())
        // Paused or waiting: no guess.
        assertEquals("57 of 9767", ScanProgress(false, 57, 9767, null, 40).text())
    }
}
