package com.otherwurld.g9.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

/** A newer version of the app, and how far along installing it is. */
sealed class Update(val version: String?) {
    data object None : Update(null)
    data class Ready(val name: String, val notes: String = "") : Update(name)
    data class Busy(val name: String, val percent: Int) : Update(name)
    data class Failed(val name: String) : Update(name)
}

/** The build number in a version such as 0.1.11, which is what Android compares. */
fun buildOf(version: String): Long? = Regex("""0\.1\.(\d+)""").matchEntire(version)?.groupValues?.get(1)?.toLongOrNull()

@Composable
internal fun UpdatePill(u: Update, modifier: Modifier, go: () -> Unit) {
    val busy = u is Update.Busy
    val label = when (u) {
        Update.None -> return
        is Update.Ready -> "Update to ${u.name}"
        is Update.Busy -> if (u.percent < 100) "Downloading ${u.percent}%" else "Installing"
        is Update.Failed -> "Update failed. Try again"
    }
    Box(
        modifier.height(44.dp).clip(CircleShape).background(if (busy) Ink.raised else Ink.hot)
            .clickable(!busy, role = Role.Button, onClick = go).padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center,
    ) { T(label, Type.label, color = if (busy) Ink.soft else Ink.onHot, lines = 1) }
}
