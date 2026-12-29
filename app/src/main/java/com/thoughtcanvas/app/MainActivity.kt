package com.thoughtcanvas.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.thoughtcanvas.app.engine.DrawingCanvasView
import com.thoughtcanvas.app.model.ActiveSheet
import com.thoughtcanvas.app.ui.GalleryScreen
import com.thoughtcanvas.app.ui.components.BottomToolDock
import com.thoughtcanvas.app.ui.components.BrushStudioSheet
import com.thoughtcanvas.app.ui.components.CanvasSettingsSheet
import com.thoughtcanvas.app.ui.components.ColorStudioSheet
import com.thoughtcanvas.app.ui.components.EraserSheet
import com.thoughtcanvas.app.ui.components.FillSheet
import com.thoughtcanvas.app.ui.components.LayersSheet
import com.thoughtcanvas.app.ui.components.ShapesSheet
import com.thoughtcanvas.app.ui.components.TopFloatingBar
import com.thoughtcanvas.app.ui.theme.ThoughtCanvasTheme

class MainActivity : ComponentActivity() {

    private val viewModel: DrawingViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ThoughtCanvasTheme {
                ThoughtCanvasApp(viewModel = viewModel)
            }
        }
    }

    override fun onPause() {
        super.onPause()
        viewModel.saveCurrentSketchNow()
    }
}

@Composable
private fun ThoughtCanvasApp(viewModel: DrawingViewModel) {
    val state by viewModel.uiState.collectAsState()
    val layerPreviews by viewModel.layerPreviews.collectAsState()
    val shareIntent by viewModel.shareIntentEvent.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    var pendingExportIncludeBg by remember { mutableStateOf(true) }
    val storagePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.exportToGallery(pendingExportIncludeBg)
        } else {
            viewModel.showStatus("Storage permission is needed to save PNGs on this Android version")
        }
    }

    fun triggerExport(includeBg: Boolean) {
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
        ) {
            pendingExportIncludeBg = includeBg
            storagePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else {
            viewModel.exportToGallery(includeBg)
        }
    }

    // Show toast-like snackbar notifications cleanly above the dock
    LaunchedEffect(state.statusMessage) {
        state.statusMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatus()
        }
    }

    // Trigger Android Share Sheet chooser when prepared
    LaunchedEffect(shareIntent) {
        shareIntent?.let { intent ->
            val chooser = Intent.createChooser(intent, "Share your thought")
            context.startActivity(chooser)
            viewModel.consumeShareIntent()
        }
    }

    // Back button closes Gallery or active sheet before exiting
    BackHandler(enabled = state.showGallery || state.activeSheet != ActiveSheet.NONE) {
        if (state.activeSheet != ActiveSheet.NONE) {
            viewModel.dismissSheet()
        } else if (state.showGallery) {
            viewModel.closeGallery()
        }
    }

    val canvasView = remember { DrawingCanvasView(context) }
    DisposableEffect(canvasView) {
        viewModel.attachCanvasView(canvasView)
        onDispose { viewModel.detachCanvasView() }
    }

    Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        // Keep the drawing surface alive beneath the gallery overlay so bitmaps aren't recreated.
        AndroidView(
            factory = { canvasView },
            modifier = Modifier.fillMaxSize()
        )

        // Subtle focus fade when the user is actively stroking across the canvas
        val chromeAlpha by animateFloatAsState(
            targetValue = if (state.isDrawing) 0.18f else 1f,
            label = "chromeFade"
        )

        if (!state.showGallery) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
            ) {
                TopFloatingBar(
                    canUndo = state.canUndo,
                    canRedo = state.canRedo,
                    zoomScale = state.zoomScale,
                    layerCount = state.layers.size,
                    onGalleryClick = viewModel::openGallery,
                    onUndoClick = viewModel::undo,
                    onRedoClick = viewModel::redo,
                    onResetZoomClick = viewModel::resetZoom,
                    onLayersClick = { viewModel.openSheet(ActiveSheet.LAYERS) },
                    onCanvasSettingsClick = { viewModel.openSheet(ActiveSheet.CANVAS) },
                    onShareClick = { viewModel.shareCurrentSketch(includeBackground = true) },
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .alpha(chromeAlpha)
                )

                BottomToolDock(
                    state = state,
                    onToolClick = viewModel::selectTool,
                    onColorClick = { viewModel.openSheet(ActiveSheet.COLOR) },
                    onSizeChange = viewModel::updateActiveSize,
                    onOpenOpacitySheet = { viewModel.openSheet(ActiveSheet.BRUSH) },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .alpha(chromeAlpha)
                )

                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 68.dp, start = 16.dp, end = 16.dp)
                )
            }
        }

        // Gallery overlay
        AnimatedVisibility(
            visible = state.showGallery,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            GalleryScreen(
                sketches = state.savedSketches,
                currentSketchId = state.sketchId,
                onBackClick = viewModel::closeGallery,
                onOpenSketch = viewModel::openSketch,
                onNewSketch = { viewModel.createNewSketch() },
                onRenameSketch = viewModel::renameSavedSketch,
                onDeleteSketch = viewModel::deleteSavedSketch
            )
        }

        // Modal Bottom Sheets
        when (state.activeSheet) {
            ActiveSheet.BRUSH -> BrushStudioSheet(
                state = state,
                onSelectBrush = viewModel::selectBrush,
                onSizeChange = viewModel::setBrushSize,
                onOpacityChange = viewModel::setBrushOpacity,
                onSmoothingChange = viewModel::setBrushSmoothing,
                onDismiss = viewModel::dismissSheet
            )
            ActiveSheet.ERASER -> EraserSheet(
                eraserSize = state.eraserSize,
                onSizeChange = viewModel::setEraserSize,
                onClearLayer = viewModel::clearActiveLayer,
                onDismiss = viewModel::dismissSheet
            )
            ActiveSheet.FILL -> FillSheet(
                tolerance = state.fillTolerance,
                opacity = state.brushOpacity,
                onToleranceChange = viewModel::setFillTolerance,
                onOpacityChange = viewModel::setBrushOpacity,
                onDismiss = viewModel::dismissSheet
            )
            ActiveSheet.SHAPES -> ShapesSheet(
                selectedShape = state.shapeType,
                filled = state.shapeFilled,
                strokeWidth = state.shapeStrokeWidth,
                onSelectShape = viewModel::selectShape,
                onFilledChange = viewModel::setShapeFilled,
                onStrokeWidthChange = viewModel::setShapeStrokeWidth,
                onDismiss = viewModel::dismissSheet
            )
            ActiveSheet.COLOR -> ColorStudioSheet(
                selectedColor = state.selectedColor,
                recentColors = state.recentColors,
                opacity = state.brushOpacity,
                onColorSelected = viewModel::selectColor,
                onOpacityChange = viewModel::setBrushOpacity,
                onDismiss = viewModel::dismissSheet
            )
            ActiveSheet.LAYERS -> LayersSheet(
                layers = state.layers,
                activeLayerId = state.activeLayerId,
                previews = layerPreviews,
                onSelectLayer = viewModel::selectLayer,
                onAddLayer = viewModel::addLayer,
                onToggleVisibility = viewModel::toggleLayerVisibility,
                onOpacityChange = viewModel::updateLayerOpacity,
                onMergeDown = viewModel::mergeLayerDown,
                onDeleteLayer = viewModel::deleteLayer,
                onDismiss = viewModel::dismissSheet
            )
            ActiveSheet.CANVAS -> CanvasSettingsSheet(
                state = state,
                onRenameTitle = viewModel::renameCurrentSketch,
                onSelectPaper = viewModel::setPaper,
                onExportPng = ::triggerExport,
                onShare = { viewModel.shareCurrentSketch(includeBackground = true) },
                onClearLayer = viewModel::clearActiveLayer,
                onNewSketch = { viewModel.createNewSketch() },
                onDismiss = viewModel::dismissSheet
            )
            ActiveSheet.NONE -> Unit
        }

        // Brief progress spinner for flood fill / PNG export
        if (state.isBusy) {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                shadowElevation = 6.dp,
                modifier = Modifier.align(Alignment.Center)
            ) {
                CircularProgressIndicator(modifier = Modifier.padding(18.dp))
            }
        }
    }
}
