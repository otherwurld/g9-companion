package com.otherwurld.g9

import com.otherwurld.g9.ui.buildOf
import kotlin.test.*

class UpdateTest {
    @Test fun readsTheBuildNumber() {
        assertEquals(11, buildOf("0.1.11"))
        assertTrue(buildOf("0.1.10")!! > buildOf("0.1.9")!!)
    }

    @Test fun ignoresAnythingElse() = listOf("", "0.2.1", "0.1.", "0.1.11-beta", "v0.1.11").forEach { assertNull(buildOf(it)) }
}
