/*
 * ReShape — PDF & Image Toolkit
 * Copyright (c) 2026 Shishir (github.com/Shishir-ip). All rights reserved.
 */
package com.shishir.reshape

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.lifecycleScope
import com.shishir.reshape.core.Prefs
import com.shishir.reshape.ui.ReShapeApp
import com.shishir.reshape.ui.theme.ReShapeTheme
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        PDFBoxResourceLoader.init(applicationContext)
        lifecycleScope.launch { Prefs.load(this@MainActivity) }
        setContent {
            val settings by Prefs.state.collectAsState()
            val dark = when (settings.themeMode) {
                1 -> false
                2 -> true
                else -> isSystemInDarkTheme()
            }
            ReShapeTheme(darkTheme = dark) {
                ReShapeApp()
            }
        }
    }
}
