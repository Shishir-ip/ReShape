/*
 * ReShape — Copyright (c) 2026 Shishir (github.com/Shishir-ip). All rights reserved.
 */
package com.shishir.reshape.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.shishir.reshape.BuildConfig
import com.shishir.reshape.core.Prefs
import com.shishir.reshape.core.nav
import com.shishir.reshape.core.tap
import com.shishir.reshape.ui.components.*
import com.shishir.reshape.update.UpdateInfo
import com.shishir.reshape.update.Updater
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(nav: NavController) {
    val settings by Prefs.state.collectAsState()
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current

    var checking by remember { mutableStateOf(false) }
    var upToDate by remember { mutableStateOf(false) }
    var checkError by remember { mutableStateOf<String?>(null) }
    var foundUpdate by remember { mutableStateOf<UpdateInfo?>(null) }

    Scaffold(
        topBar = { ToolTopBar("Settings", onBack = { nav.popBackStack() }) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier.widthIn(max = 720.dp).fillMaxWidth()
                    .verticalScroll(androidx.compose.foundation.rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                SectionCard("Appearance") {
                    Segmented(
                        options = listOf("System", "Light", "Dark"),
                        selected = when (settings.themeMode) { 1 -> "Light"; 2 -> "Dark"; else -> "System" },
                        onSelect = { scope.launch { Prefs.setTheme(when (it) { "Light" -> 1; "Dark" -> 2; else -> 0 }) } },
                    )
                    SwitchRow("Animations", "Page transitions and motion effects", settings.animations) {
                        scope.launch { Prefs.setAnimations(it) }
                    }
                }

                SectionCard("Feedback") {
                    SwitchRow("Haptic feedback", "Subtle vibration on taps and navigation", settings.haptics) {
                        scope.launch { Prefs.setHaptics(it) }
                    }
                }

                SectionCard("Export defaults") {
                    Text("Default image format", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Segmented(
                        options = listOf("PNG", "JPG", "WebP"),
                        selected = settings.defaultFormat,
                        onSelect = { scope.launch { Prefs.setDefaultFormat(it) } },
                    )
                    SliderRow(
                        label = "Default quality",
                        value = settings.defaultQuality.toFloat(),
                        range = 10f..100f,
                        valueText = "${settings.defaultQuality}%",
                        onChange = { scope.launch { Prefs.setDefaultQuality(it.toInt()) } },
                    )
                }

                SectionCard("Updates") {
                    SwitchRow("Check automatically", "Look for new versions when the app opens", settings.autoUpdateCheck) {
                        scope.launch { Prefs.setAutoUpdate(it) }
                    }
                    PrimaryButton(
                        text = if (checking) "Checking…" else "Check for updates",
                        loading = checking,
                        onClick = {
                            checking = true; upToDate = false; checkError = null
                            scope.launch {
                                val result = runCatching { Updater.check() }
                                checking = false
                                result.fold(
                                    onSuccess = { if (it != null) foundUpdate = it else upToDate = true },
                                    onFailure = { e -> checkError = if (e is IllegalStateException) e.message else "Couldn't reach GitHub. Check your connection." },
                                )
                            }
                        },
                    )
                    if (upToDate) Text(
                        "You're on the latest version (${BuildConfig.VERSION_NAME}).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    ErrorNote(checkError)
                    Text("Current version: ${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                SectionCard {
                    Row(
                        Modifier.fillMaxWidth().clickable { haptic.nav(); nav.navigate(Routes.ABOUT) }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(Icons.Rounded.Info, null, tint = MaterialTheme.colorScheme.primary)
                        Column(Modifier.weight(1f)) {
                            Text("About ReShape", fontWeight = FontWeight.Medium)
                            Text("Developer, project & license", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }

    foundUpdate?.let { UpdateDialog(info = it, onDismiss = { foundUpdate = null }) }
}
