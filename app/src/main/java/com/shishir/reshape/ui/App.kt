/*
 * ReShape — Copyright (c) 2026 Shishir (github.com/Shishir-ip). All rights reserved.
 */
package com.shishir.reshape.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.shishir.reshape.core.Prefs
import com.shishir.reshape.ui.tools.*
import com.shishir.reshape.update.UpdateInfo
import com.shishir.reshape.update.Updater
import kotlinx.coroutines.launch

object Routes {
    const val SPLASH = "splash"
    const val HOME = "home"
    const val SETTINGS = "settings"
    const val ABOUT = "about"
    const val PDF_IMAGES = "pdf_images"
    const val IMAGES_PDF = "images_pdf"
    const val RESIZE = "resize"
    const val CONVERT = "convert"
    const val DOCX_PDF = "docx_pdf"
    const val PPTX_PDF = "pptx_pdf"
    const val MERGE = "merge"
    const val ORGANIZE = "organize"
    const val SCAN = "scan"
    const val EDIT = "edit"
}

@Composable
fun ReShapeApp() {
    val nav = rememberNavController()
    val settings by Prefs.state.collectAsState()
    val scope = rememberCoroutineScope()
    val animMs = if (settings.animations) 1 else 0

    var autoUpdate by remember { mutableStateOf<UpdateInfo?>(null) }
    var autoCheckDone by remember { mutableStateOf(false) }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        NavHost(
            navController = nav,
            startDestination = Routes.SPLASH,
            enterTransition = {
                fadeIn(tween(220 * animMs)) + slideInHorizontally(tween(280 * animMs)) { it / 8 }
            },
            exitTransition = {
                fadeOut(tween(160 * animMs)) + slideOutHorizontally(tween(280 * animMs)) { -it / 8 }
            },
            popEnterTransition = {
                fadeIn(tween(220 * animMs)) + slideInHorizontally(tween(280 * animMs)) { -it / 8 }
            },
            popExitTransition = {
                fadeOut(tween(160 * animMs)) + slideOutHorizontally(tween(280 * animMs)) { it / 8 }
            },
        ) {
            composable(Routes.SPLASH) {
                SplashScreen(onDone = {
                    nav.navigate(Routes.HOME) { popUpTo(Routes.SPLASH) { inclusive = true } }
                    if (settings.autoUpdateCheck && !autoCheckDone) {
                        autoCheckDone = true
                        scope.launch {
                            runCatching { Updater.check() }.getOrNull()?.let { autoUpdate = it }
                        }
                    }
                })
            }
            composable(Routes.HOME) { HomeScreen(nav) }
            composable(Routes.SETTINGS) { SettingsScreen(nav) }
            composable(Routes.ABOUT) { AboutScreen(onBack = { nav.popBackStack() }) }
            composable(Routes.PDF_IMAGES) { PdfToImagesScreen(onBack = { nav.popBackStack() }) }
            composable(Routes.IMAGES_PDF) { ImagesToPdfScreen(onBack = { nav.popBackStack() }) }
            composable(Routes.RESIZE) { ImageResizeScreen(onBack = { nav.popBackStack() }) }
            composable(Routes.CONVERT) { ImageConvertScreen(onBack = { nav.popBackStack() }) }
            composable(Routes.DOCX_PDF) { OfficeConvertScreen(kind = OfficeKind.DOCX, onBack = { nav.popBackStack() }) }
            composable(Routes.PPTX_PDF) { OfficeConvertScreen(kind = OfficeKind.PPTX, onBack = { nav.popBackStack() }) }
            composable(Routes.MERGE) { MergePdfScreen(onBack = { nav.popBackStack() }) }
            composable(Routes.ORGANIZE) { OrganizePdfScreen(onBack = { nav.popBackStack() }) }
            composable(Routes.SCAN) { ScanDocumentScreen(onBack = { nav.popBackStack() }) }
            composable(Routes.EDIT) { EditImageScreen(onBack = { nav.popBackStack() }) }
        }
    }

    autoUpdate?.let { info ->
        UpdateDialog(info = info, onDismiss = { autoUpdate = null })
    }
}
