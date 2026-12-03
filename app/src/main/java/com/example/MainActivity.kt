package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.ui.ClipPulseViewModel
import com.example.ui.screens.PreviewPlayerScreen
import com.example.ui.screens.StudioScreen
import com.example.ui.theme.ClipPulseTheme

const val ROUTE_STUDIO = "studio"
const val ROUTE_PREVIEW = "preview/{highlightId}"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        setContent {
            ClipPulseTheme(darkTheme = true) {
                val viewModel: ClipPulseViewModel = viewModel()
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                val settings by viewModel.settings.collectAsStateWithLifecycle()
                val navController = rememberNavController()

                NavHost(
                    navController = navController,
                    startDestination = ROUTE_STUDIO,
                ) {
                    composable(ROUTE_STUDIO) {
                        StudioScreen(
                            uiState = uiState,
                            settings = settings,
                            onApiKeyChange = viewModel::updateApiKeyDraft,
                            onVerifyAndSaveKey = viewModel::saveAndVerifyApiKey,
                            onModelChange = viewModel::setModelName,
                            onCaptionStyleChange = viewModel::setCaptionStyle,
                            onLanguageChange = viewModel::setSubtitleLanguage,
                            onClipCountChange = viewModel::setClipCount,
                            onUrlChange = viewModel::updateUrlInput,
                            onLoadUrl = viewModel::loadVideoFromUrl,
                            onVideoPicked = viewModel::onVideoPicked,
                            onAnalyzeClick = viewModel::analyzeWithGemini,
                            onPreviewHighlight = { highlightId ->
                                navController.navigate("preview/$highlightId")
                            },
                            onExportHighlight = viewModel::exportHighlightToVerticalMp4,
                            onSaveToGallery = viewModel::saveExportedClipToGallery,
                            onUpdateSubtitle = viewModel::updateSubtitleText,
                            onDismissBanner = viewModel::dismissBanner,
                        )
                    }

                    composable(
                        route = ROUTE_PREVIEW,
                        arguments = listOf(navArgument("highlightId") { type = NavType.StringType }),
                    ) { backStackEntry ->
                        val highlightId = backStackEntry.arguments?.getString("highlightId").orEmpty()
                        val highlight = uiState.highlights.firstOrNull { it.id == highlightId }
                        PreviewPlayerScreen(
                            sourceUri = uiState.selectedVideo?.uri,
                            highlight = highlight,
                            captionStyle = settings.captionStyle,
                            onBack = { navController.popBackStack() },
                            onExport = { viewModel.exportHighlightToVerticalMp4(highlightId) },
                        )
                    }
                }
            }
        }
    }
}
