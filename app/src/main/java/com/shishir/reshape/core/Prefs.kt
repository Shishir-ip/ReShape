/*
 * ReShape — Copyright (c) 2026 Shishir (github.com/Shishir-ip). All rights reserved.
 */
package com.shishir.reshape.core

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first

private val Context.dataStore by preferencesDataStore("reshape_settings")

data class AppSettings(
    val themeMode: Int = 0,          // 0 system, 1 light, 2 dark
    val haptics: Boolean = true,
    val animations: Boolean = true,
    val autoUpdateCheck: Boolean = true,
    val defaultFormat: String = "PNG",
    val defaultQuality: Int = 90,
    val loaded: Boolean = false,
)

object Prefs {
    val state = MutableStateFlow(AppSettings())
    private lateinit var appContext: Context

    private val THEME = intPreferencesKey("theme_mode")
    private val HAPTICS = booleanPreferencesKey("haptics")
    private val ANIM = booleanPreferencesKey("animations")
    private val AUTO_UPD = booleanPreferencesKey("auto_update")
    private val FORMAT = stringPreferencesKey("default_format")
    private val QUALITY = intPreferencesKey("default_quality")

    suspend fun load(context: Context) {
        appContext = context.applicationContext
        val p = appContext.dataStore.data.first()
        state.value = AppSettings(
            themeMode = p[THEME] ?: 0,
            haptics = p[HAPTICS] ?: true,
            animations = p[ANIM] ?: true,
            autoUpdateCheck = p[AUTO_UPD] ?: true,
            defaultFormat = p[FORMAT] ?: "PNG",
            defaultQuality = p[QUALITY] ?: 90,
            loaded = true,
        )
        Haptics.enabled = state.value.haptics
    }

    private suspend fun put(block: suspend (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        appContext.dataStore.edit { block(it) }
    }

    suspend fun setTheme(mode: Int) { put { it[THEME] = mode }; state.value = state.value.copy(themeMode = mode) }
    suspend fun setHaptics(on: Boolean) { put { it[HAPTICS] = on }; Haptics.enabled = on; state.value = state.value.copy(haptics = on) }
    suspend fun setAnimations(on: Boolean) { put { it[ANIM] = on }; state.value = state.value.copy(animations = on) }
    suspend fun setAutoUpdate(on: Boolean) { put { it[AUTO_UPD] = on }; state.value = state.value.copy(autoUpdateCheck = on) }
    suspend fun setDefaultFormat(f: String) { put { it[FORMAT] = f }; state.value = state.value.copy(defaultFormat = f) }
    suspend fun setDefaultQuality(q: Int) { put { it[QUALITY] = q }; state.value = state.value.copy(defaultQuality = q) }
}
