/*
 * ReShape — Copyright (c) 2026 Shishir (github.com/Shishir-ip). All rights reserved.
 */
package com.shishir.reshape.core

import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType

object Haptics {
    var enabled: Boolean = true
}

/** Light tap for selections / toggles. */
fun HapticFeedback.tap() {
    if (Haptics.enabled) performHapticFeedback(HapticFeedbackType.TextHandleMove)
}

/** Firmer tick for navigation and primary actions. */
fun HapticFeedback.nav() {
    if (Haptics.enabled) performHapticFeedback(HapticFeedbackType.LongPress)
}
