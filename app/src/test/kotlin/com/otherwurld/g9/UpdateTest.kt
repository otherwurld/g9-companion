package com.otherwurld.g9

import com.otherwurld.g9.ui.*
import kotlin.test.*

class UpdateTest {
    @Test fun readsTheBuildNumber() {
        assertEquals(11, buildOf("0.1.11"))
        assertTrue(buildOf("0.1.10")!! > buildOf("0.1.9")!!)
    }

    @Test fun asksUntilPutOff() {
        val s = UiState(update = Update.Ready("0.1.20"))
        assertTrue(s.asksUpdate); assertFalse(s.copy(updateLater = true).asksUpdate); assertFalse(UiState().asksUpdate)
    }

    @Test fun showsNotesAsPlainText() {
        assertEquals("New\nA night mode", plainNotes("## New\n\n- A **night** [mode](https://example.com)\n**Full Changelog**: https://example.com"))
        assertEquals("", plainNotes(""))
        assertTrue(plainNotes("word ".repeat(200)).length <= 403)
    }

    @Test fun ignoresAnythingElse() = listOf("", "0.2.1", "0.1.", "0.1.11-beta", "v0.1.11").forEach { assertNull(buildOf(it)) }
}
