/*
 * ReShape — Copyright (c) 2026 Shishir (github.com/Shishir-ip). All rights reserved.
 */
package com.shishir.reshape.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shishir.reshape.R
import com.shishir.reshape.core.Prefs
import kotlinx.coroutines.delay

@Composable
fun SplashScreen(onDone: () -> Unit) {
    val animations = Prefs.state.collectAsState().value.animations
    var shown by remember { mutableStateOf(false) }

    val logoScale by animateFloatAsState(
        targetValue = if (shown) 1f else 0.6f,
        animationSpec = if (animations) spring(dampingRatio = 0.55f, stiffness = 220f) else snap(),
        label = "logoScale",
    )
    val logoAlpha by animateFloatAsState(if (shown) 1f else 0f, tween(if (animations) 350 else 0), label = "logoAlpha")
    val textAlpha by animateFloatAsState(if (shown) 1f else 0f, tween(if (animations) 450 else 0, delayMillis = if (animations) 250 else 0), label = "textAlpha")
    val textShift by animateFloatAsState(if (shown) 0f else 14f, tween(if (animations) 450 else 0, delayMillis = if (animations) 250 else 0), label = "textShift")

    LaunchedEffect(Unit) {
        shown = true
        delay(if (animations) 1150L else 250L)
        onDone()
    }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Image(
                painter = painterResource(R.drawable.ic_logo_full),
                contentDescription = "ReShape",
                modifier = Modifier.size(96.dp).scale(logoScale).graphicsLayer { alpha = logoAlpha },
            )
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.graphicsLayer { alpha = textAlpha; translationY = textShift },
            ) {
                Text("ReShape", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
                Spacer(Modifier.height(4.dp))
                Text("Your files, reshaped.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
