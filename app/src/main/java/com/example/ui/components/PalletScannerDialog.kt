package com.example.ui.components

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageFormat
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.model.Movimentacao
import com.example.data.model.ProdutoCatalogo
import com.example.data.model.TipoMovimentacao
import com.example.data.model.encontrarMovimentacaoDuplicadaParaLancamento
import com.example.data.model.encontrarPaleteConhecidoPorSscc
import com.example.data.scanner.OfflineMlKitScanner
import com.example.data.scanner.ParsedGs1Barcode
import com.example.data.scanner.ScannedPalletData
import com.example.data.scanner.decodeBitmapResultFromUri
import com.example.data.scanner.mergeScannedPalletWithHints
import com.example.data.scanner.prepareBitmapForAnalysis
import com.example.data.scanner.rotateBitmapIfNeeded
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalSemanticColors
import com.google.mlkit.vision.common.InputImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.max

private const val TAG = "PalletScannerDialog"
private const val INSTANT_PREVIEW_FALLBACK_DELAY_MS = 900L
private const val LIVE_BARCODE_THROTTLE_MS = 160L

@kotlin.OptIn(ExperimentalLayoutApi::class)
@Composable
fun PalletScannerDialog(
    selectedTab: TipoMovimentacao,
    onSelectTab: (TipoMovimentacao) -> Unit,
    isScanning: Boolean,
    scanError: String?,
    movimentacoesMesmoTipo: List<Movimentacao> = emptyList(),
    movimentacoesConhecidas: List<Movimentacao> = emptyList(),
    catalogoProdutos: List<ProdutoCatalogo> = emptyList(),
    isOnline: Boolean = true,
    continuousModeEnabled: Boolean = false,
    onToggleContinuousMode: (Boolean) -> Unit = {},
    continuousQueueCount: Int = 0,
    lastContinuousFeedback: String? = null,
    onOpenContinuousReview: () -> Unit = {},
    initialDetectedBarcode: ParsedGs1Barcode? = null,
    onClearError: () -> Unit,
    onBitmapCaptured: (Bitmap, ParsedGs1Barcode?) -> Unit,
    onQuickSaveFromBarcode: (ParsedGs1Barcode, Movimentacao?) -> Unit = { _, _ -> },
    onReviewFromBarcode: (ParsedGs1Barcode, Movimentacao?) -> Unit = { _, _ -> },
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val hapticFeedback = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val semantic = LocalSemanticColors.current
    val accentColor = if (selectedTab == TipoMovimentacao.SAIDA) {
        semantic.saidaAccent
    } else {
        semantic.retornoAccent
    }

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var permissionRequestedOnce by rememberSaveable { mutableStateOf(false) }
    var flashEnabled by rememberSaveable { mutableStateOf(false) }
    var cameraAvailable by remember { mutableStateOf(true) }
    var cameraInitError by remember { mutableStateOf<String?>(null) }
    var capturedPreviewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isCapturingPhoto by remember { mutableStateOf(false) }
    var pendingCaptureFile by remember { mutableStateOf<File?>(null) }
    var cameraControlRef by remember { mutableStateOf<Camera?>(null) }
    var imageCaptureRef by remember { mutableStateOf<ImageCapture?>(null) }
    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }
    var detectedBarcode by remember { mutableStateOf(initialDetectedBarcode) }
    var showDiscardQueueDialog by remember { mutableStateOf(false) }
    var localCaptureError by remember { mutableStateOf<String?>(null) }
    val shutterFlashAlpha = remember { Animatable(0f) }
    val isBusy = isCapturingPhoto || isScanning
    val isBusyState by rememberUpdatedState(isBusy)
    val displayedScanError = localCaptureError ?: scanError

    LaunchedEffect(isScanning, continuousQueueCount) {
        if (!isScanning && displayedScanError == null && continuousModeEnabled) {
            capturedPreviewBitmap = null
        }
    }

    LaunchedEffect(continuousQueueCount) {
        if (continuousQueueCount > 0 && displayedScanError == null) {
            capturedPreviewBitmap = null
            if (initialDetectedBarcode == null) {
                detectedBarcode = null
            }
        }
    }

    fun requestCloseScanner() {
        if (isBusy) return
        if (continuousQueueCount > 0) {
            showDiscardQueueDialog = true
        } else {
            onDismiss()
        }
    }

    val duplicateBySscc = remember(detectedBarcode, selectedTab, movimentacoesMesmoTipo) {
        val barcode = detectedBarcode ?: return@remember null
        encontrarMovimentacaoDuplicadaParaLancamento(
            existentes = movimentacoesMesmoTipo,
            tipo = selectedTab,
            descricao = "",
            lote = "",
            numeroOrdem = "",
            sscc = barcode.sscc,
            codigoBarras = barcode.displayCode,
        )
    }

    val matchedKnownPallet = remember(
        detectedBarcode,
        selectedTab,
        duplicateBySscc,
        movimentacoesConhecidas,
    ) {
        if (duplicateBySscc != null) return@remember null
        val barcode = detectedBarcode ?: return@remember null
        encontrarPaleteConhecidoPorSscc(
            existentes = movimentacoesConhecidas,
            sscc = barcode.sscc,
            codigoBarras = barcode.displayCode,
            preferenciaTipoOpostoDe = selectedTab,
        )
    }

    val gs1CompletePreview = remember(
        detectedBarcode,
        duplicateBySscc,
        matchedKnownPallet,
        catalogoProdutos,
    ) {
        if (duplicateBySscc != null || matchedKnownPallet != null) return@remember null
        val barcode = detectedBarcode ?: return@remember null
        val merged = mergeScannedPalletWithHints(
            base = ScannedPalletData(),
            barcode = barcode,
            catalogoProdutos = catalogoProdutos,
        )
        merged.takeIf { it.hasRequiredFields() }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasCameraPermission = granted
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission && !permissionRequestedOnce) {
            permissionRequestedOnce = true
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    fun clearAllScanErrors() {
        localCaptureError = null
        onClearError()
    }

    fun processSelectedImageUri(uri: Uri?, clearDetectedLiveBarcode: Boolean) {
        if (uri == null) return
        clearAllScanErrors()
        if (clearDetectedLiveBarcode) {
            detectedBarcode = null
        }
        isCapturingPhoto = true
        scope.launch {
            try {
                val decodedResult = withContext(Dispatchers.IO) {
                    decodeBitmapResultFromUri(context, uri)
                }
                decodedResult.onSuccess { decoded ->
                    capturedPreviewBitmap = decoded
                    isCapturingPhoto = false
                    onBitmapCaptured(decoded, if (clearDetectedLiveBarcode) null else detectedBarcode)
                }.onFailure { err ->
                    Log.w(TAG, "Failed to decode selected image URI: $uri", err)
                    capturedPreviewBitmap = null
                    localCaptureError = err.localizedMessage
                        ?: "Não foi possível ler a foto selecionada. Tente outra imagem ou use a câmera."
                }
            } finally {
                isCapturingPhoto = false
            }
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri: Uri? ->
        processSelectedImageUri(uri, clearDetectedLiveBarcode = true)
    }

    val legacyGalleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
    ) { uri: Uri? ->
        processSelectedImageUri(uri, clearDetectedLiveBarcode = true)
    }

    fun launchGalleryPicker() {
        if (isBusy) return
        clearAllScanErrors()
        try {
            galleryLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
        } catch (err: Exception) {
            Log.w(TAG, "PickVisualMedia unavailable, falling back to GetContent", err)
            runCatching {
                legacyGalleryLauncher.launch("image/*")
            }.onFailure { fallbackErr ->
                Log.e(TAG, "Unable to open gallery picker", fallbackErr)
                localCaptureError = "Não foi possível abrir a galeria de fotos neste aparelho."
            }
        }
    }

    val systemCameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture(),
    ) { success ->
        val file = pendingCaptureFile
        pendingCaptureFile = null
        if (success && file != null && file.exists()) {
            clearAllScanErrors()
            isCapturingPhoto = true
            scope.launch {
                try {
                    val uri = Uri.fromFile(file)
                    val decodedResult = withContext(Dispatchers.IO) {
                        decodeBitmapResultFromUri(context, uri)
                    }
                    file.delete()
                    decodedResult.onSuccess { decoded ->
                        capturedPreviewBitmap = decoded
                        isCapturingPhoto = false
                        onBitmapCaptured(decoded, detectedBarcode)
                    }.onFailure { err ->
                        Log.w(TAG, "Failed to decode captured system camera photo", err)
                        capturedPreviewBitmap = null
                        localCaptureError = err.localizedMessage
                            ?: "Não foi possível ler a foto capturada. Tente novamente."
                    }
                } finally {
                    isCapturingPhoto = false
                }
            }
        } else {
            file?.delete()
        }
    }

    fun launchSystemCamera() {
        clearAllScanErrors()
        runCatching {
            val scansDir = File(context.cacheDir, "scans").apply { mkdirs() }
            val photoFile = File.createTempFile("pallet_sheet_", ".jpg", scansDir)
            pendingCaptureFile = photoFile
            val contentUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                photoFile,
            )
            systemCameraLauncher.launch(contentUri)
        }.onFailure { err ->
            Log.e(TAG, "Unable to open system camera fallback", err)
            localCaptureError = "Não foi possível abrir a câmera padrão do aparelho."
        }
    }

    Dialog(
        onDismissRequest = { requestCloseScanner() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnBackPress = !isBusy,
            dismissOnClickOutside = false,
        ),
    ) {
        BackHandler(enabled = !isBusy) {
            requestCloseScanner()
        }

        if (showDiscardQueueDialog) {
            AlertDialog(
                onDismissRequest = { showDiscardQueueDialog = false },
                title = { Text("Leituras pendentes na fila") },
                text = {
                    Text(
                        "Você escaneou $continuousQueueCount palete(s) que ainda não foram confirmados no registro. Deseja revisar antes de sair?"
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            showDiscardQueueDialog = false
                            onOpenContinuousReview()
                        }
                    ) {
                        Text("Revisar agora")
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = {
                            showDiscardQueueDialog = false
                            onDismiss()
                        }
                    ) {
                        Text("Descartar e sair", color = MaterialTheme.colorScheme.error)
                    }
                },
                modifier = Modifier.testTag("confirmar_descartar_fila_dialog"),
            )
        }

        val performPhotoCapture: () -> Unit = {
            if (!isBusy) {
                val capture = imageCaptureRef
                if (hasCameraPermission && cameraAvailable && capture != null) {
                    clearAllScanErrors()
                    hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                    val instantSnapshot = runCatching { previewViewRef?.bitmap }
                        .getOrNull()
                        ?.takeIf { !it.isRecycled && it.width > 0 && it.height > 0 }
                    if (instantSnapshot != null) {
                        capturedPreviewBitmap = instantSnapshot
                    }
                    isCapturingPhoto = true
                    scope.launch {
                        shutterFlashAlpha.snapTo(0.75f)
                        shutterFlashAlpha.animateTo(
                            0f,
                            animationSpec = tween(durationMillis = 180),
                        )
                    }

                    val dispatched = AtomicBoolean(false)
                    val fallbackJob = scope.launch {
                        delay(INSTANT_PREVIEW_FALLBACK_DELAY_MS)
                        if (
                            instantSnapshot != null &&
                            instantSnapshot.width >= 480 &&
                            instantSnapshot.height >= 480 &&
                            dispatched.compareAndSet(false, true)
                        ) {
                            val scaled = withContext(Dispatchers.Default) {
                                prepareBitmapForAnalysis(instantSnapshot)
                            }
                            onBitmapCaptured(scaled, detectedBarcode)
                            isCapturingPhoto = false
                        }
                    }

                    capturePalletPhoto(
                        context = context,
                        imageCapture = capture,
                        onCaptured = { bmp ->
                            fallbackJob.cancel()
                            if (dispatched.compareAndSet(false, true)) {
                                capturedPreviewBitmap = bmp
                                onBitmapCaptured(bmp, detectedBarcode)
                                isCapturingPhoto = false
                            } else if (bmp !== instantSnapshot && !bmp.isRecycled) {
                                bmp.recycle()
                            }
                        },
                        onError = { err ->
                            fallbackJob.cancel()
                            if (
                                instantSnapshot != null &&
                                instantSnapshot.width >= 480 &&
                                instantSnapshot.height >= 480 &&
                                dispatched.compareAndSet(false, true)
                            ) {
                                scope.launch {
                                    val scaled = withContext(Dispatchers.Default) {
                                        prepareBitmapForAnalysis(instantSnapshot)
                                    }
                                    onBitmapCaptured(scaled, detectedBarcode)
                                    isCapturingPhoto = false
                                }
                            } else if (dispatched.compareAndSet(false, true)) {
                                isCapturingPhoto = false
                                capturedPreviewBitmap = null
                                Log.e(TAG, "Capture error", err)
                                launchSystemCamera()
                            }
                        },
                    )
                } else {
                    launchSystemCamera()
                }
            }
        }

        val cameraSurfaceContent = remember {
            movableContentOf {
                val previewBmp = capturedPreviewBitmap
                if (previewBmp != null) {
                    Image(
                        bitmap = previewBmp.asImageBitmap(),
                        contentDescription = "Folha capturada",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else if (hasCameraPermission && cameraAvailable) {
                    CameraXPreviewLayer(
                        flashEnabled = flashEnabled,
                        onBarcodeDetected = { parsed ->
                            if (isBusyState) return@CameraXPreviewLayer
                            val previousKey = detectedBarcode?.sscc?.ifBlank { detectedBarcode?.displayCode }
                            val nextKey = parsed.sscc.ifBlank { parsed.displayCode }
                            val isNew = nextKey.isNotBlank() && nextKey != previousKey
                            if (isNew || detectedBarcode == null) {
                                detectedBarcode = OfflineMlKitScanner.mergeBarcodeCandidates(
                                    primary = parsed,
                                    secondary = detectedBarcode,
                                )
                                if (isNew) {
                                    hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                                }
                            }
                        },
                        onCameraReady = { cam, capture, pv ->
                            cameraControlRef = cam
                            imageCaptureRef = capture
                            previewViewRef = pv
                            cameraAvailable = true
                            cameraInitError = null
                        },
                        onCameraError = { errMsg ->
                            cameraAvailable = false
                            cameraInitError = errMsg
                        },
                    )
                }
            }
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF0B1018))
                .testTag("pallet_scanner_dialog"),
        ) {
            val availableHeight = maxHeight
            val availableWidth = maxWidth
            val isLandscape = availableWidth > availableHeight
            val isCompactHeight = availableHeight < 660.dp
            val isVeryCompactHeight = availableHeight < 520.dp
            val isUltraCompactHeight = availableHeight < 430.dp
            val isNarrowWidth = availableWidth < 360.dp

            if (isLandscape) {
                val rightPanelWidth = (availableWidth * 0.40f).coerceIn(248.dp, 340.dp)
                val landscapeCaptureSize = if (availableHeight < 400.dp) 58.dp else 66.dp
                val landscapeCaptureIconSize = if (availableHeight < 400.dp) 24.dp else 28.dp

                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.safeDrawing),
                ) {
                    // Left: Framing square kept strictly proportional (1:1) with zero deformation
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .testTag("scanner_landscape_left_pane"),
                    ) {
                        cameraSurfaceContent()

                        val previewBmp = capturedPreviewBitmap
                        if (previewBmp == null) {
                            if (hasCameraPermission && cameraAvailable) {
                                ScannerViewfinderOverlay(
                                    accentColor = accentColor,
                                    isLandscape = true,
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .verticalScroll(rememberScrollState())
                                        .padding(16.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    PermissionOrFallbackCard(
                                        hasPermission = hasCameraPermission,
                                        cameraError = cameraInitError,
                                        onRequestPermission = {
                                            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                        },
                                        onPickFromGallery = { launchGalleryPicker() },
                                        onOpenSystemCamera = { launchSystemCamera() },
                                        isCompact = true,
                                        modifier = Modifier.widthIn(max = 420.dp),
                                    )
                                }
                            }
                        }
                    }

                    // Right: Controls, tipo chips, banners, and Capture + icon-only Gallery buttons
                    Surface(
                        color = Color.Black.copy(alpha = 0.86f),
                        modifier = Modifier
                            .width(rightPanelWidth)
                            .fillMaxHeight()
                            .testTag("scanner_landscape_right_pane"),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                IconButton(
                                    onClick = { requestCloseScanner() },
                                    enabled = !isBusy,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("fechar_scanner_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = "Fechar scanner",
                                        tint = Color.White,
                                    )
                                }

                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(horizontal = 2.dp),
                                    horizontalAlignment = Alignment.Start,
                                ) {
                                    Text(
                                        text = "Escanear",
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = FontWeight.SemiBold,
                                        ),
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (!isOnline) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                                            modifier = Modifier.testTag("scanner_offline_badge"),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.CloudOff,
                                                contentDescription = null,
                                                tint = Color(0xFFFBBF24),
                                                modifier = Modifier.size(11.dp),
                                            )
                                            Text(
                                                text = "Offline",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color(0xFFFDE68A),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }

                                ScannerModeAndFlashButtons(
                                    accentColor = accentColor,
                                    continuousModeEnabled = continuousModeEnabled,
                                    onToggleContinuousMode = onToggleContinuousMode,
                                    showFlash = hasCameraPermission &&
                                        cameraAvailable &&
                                        cameraControlRef?.cameraInfo?.hasFlashUnit() == true,
                                    flashEnabled = flashEnabled,
                                    onToggleFlash = {
                                        flashEnabled = !flashEnabled
                                        cameraControlRef?.cameraControl?.enableTorch(flashEnabled)
                                    },
                                    isBusy = isBusy,
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                TipoMovimentacao.entries.forEach { tipo ->
                                    val isSelected = selectedTab == tipo
                                    val chipAccent = if (tipo == TipoMovimentacao.SAIDA) {
                                        semantic.saidaAccent
                                    } else {
                                        semantic.retornoAccent
                                    }
                                    FilterChip(
                                        selected = isSelected,
                                        onClick = { if (!isBusy) onSelectTab(tipo) },
                                        label = {
                                            Text(
                                                text = if (tipo == TipoMovimentacao.SAIDA) "SAÍDAS" else "RETORNOS",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontWeight = FontWeight.SemiBold,
                                                ),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            containerColor = Color.White.copy(alpha = 0.12f),
                                            labelColor = Color.White.copy(alpha = 0.85f),
                                            selectedContainerColor = chipAccent,
                                            selectedLabelColor = Color.White,
                                        ),
                                        border = BorderStroke(
                                            1.dp,
                                            if (isSelected) chipAccent else Color.White.copy(alpha = 0.25f),
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("scanner_tipo_${tipo.code}"),
                                    )
                                }
                            }

                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .verticalScroll(rememberScrollState()),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
                            ) {
                                ScannerStatusAndBanners(
                                    selectedTab = selectedTab,
                                    continuousModeEnabled = continuousModeEnabled,
                                    lastContinuousFeedback = lastContinuousFeedback,
                                    activeBarcode = detectedBarcode,
                                    duplicateBySscc = duplicateBySscc,
                                    matchedKnownPallet = matchedKnownPallet,
                                    gs1CompletePreview = gs1CompletePreview,
                                    displayedScanError = displayedScanError,
                                    isBusy = isBusy,
                                    isOnline = isOnline,
                                    isLandscape = true,
                                    isVeryCompactHeight = true,
                                    onQuickSave = { barcode, matched ->
                                        clearAllScanErrors()
                                        onQuickSaveFromBarcode(barcode, matched)
                                    },
                                    onReview = { barcode, matched ->
                                        clearAllScanErrors()
                                        onReviewFromBarcode(barcode, matched)
                                    },
                                    onDismissBarcode = { detectedBarcode = null },
                                    onRetryAfterError = {
                                        capturedPreviewBitmap = null
                                        clearAllScanErrors()
                                    },
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                            ) {
                                ScannerGalleryButton(
                                    iconOnly = true,
                                    enabled = !isBusy,
                                    isNarrowWidth = false,
                                    isVeryCompactHeight = true,
                                    onClick = { launchGalleryPicker() },
                                )

                                ScannerCaptureButton(
                                    size = landscapeCaptureSize,
                                    iconSize = landscapeCaptureIconSize,
                                    accentColor = accentColor,
                                    enabled = !isBusy,
                                    onClick = performPhotoCapture,
                                )
                            }

                            if (continuousModeEnabled || continuousQueueCount > 0) {
                                ScannerContinuousReviewButton(
                                    compact = true,
                                    isBusy = isBusy,
                                    continuousQueueCount = continuousQueueCount,
                                    onClick = onOpenContinuousReview,
                                )
                            }
                        }
                    }
                }
            } else {
                cameraSurfaceContent()

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.safeDrawing),
                ) {
                    // Top bar overlay (Portrait)
                    Surface(
                        color = Color.Black.copy(alpha = 0.62f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(
                                modifier = Modifier
                                    .widthIn(max = 720.dp)
                                    .fillMaxWidth()
                                    .padding(
                                        horizontal = if (isNarrowWidth) 8.dp else 12.dp,
                                        vertical = if (isCompactHeight) 4.dp else 8.dp,
                                    ),
                                verticalArrangement = Arrangement.spacedBy(if (isCompactHeight) 4.dp else 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    IconButton(
                                        onClick = { requestCloseScanner() },
                                        enabled = !isBusy,
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("fechar_scanner_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Close,
                                            contentDescription = "Fechar scanner",
                                            tint = Color.White,
                                        )
                                    }

                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(horizontal = 6.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        Text(
                                            text = "Escanear",
                                            style = MaterialTheme.typography.titleMedium.copy(
                                                fontWeight = FontWeight.SemiBold,
                                            ),
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (!isOnline) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                modifier = Modifier.testTag("scanner_offline_badge"),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.CloudOff,
                                                    contentDescription = null,
                                                    tint = Color(0xFFFBBF24),
                                                    modifier = Modifier.size(12.dp),
                                                )
                                                Text(
                                                    text = "Modo Offline • SSCC e OCR local",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = Color(0xFFFDE68A),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                    }

                                    ScannerModeAndFlashButtons(
                                        accentColor = accentColor,
                                        continuousModeEnabled = continuousModeEnabled,
                                        onToggleContinuousMode = onToggleContinuousMode,
                                        showFlash = hasCameraPermission &&
                                            cameraAvailable &&
                                            cameraControlRef?.cameraInfo?.hasFlashUnit() == true,
                                        flashEnabled = flashEnabled,
                                        onToggleFlash = {
                                            flashEnabled = !flashEnabled
                                            cameraControlRef?.cameraControl?.enableTorch(flashEnabled)
                                        },
                                        isBusy = isBusy,
                                    )
                                }

                                // Quick tab switch so user knows if pallet will be saved as Saída or Retorno
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    TipoMovimentacao.entries.forEach { tipo ->
                                        val isSelected = selectedTab == tipo
                                        val chipAccent = if (tipo == TipoMovimentacao.SAIDA) {
                                            semantic.saidaAccent
                                        } else {
                                            semantic.retornoAccent
                                        }
                                        FilterChip(
                                            selected = isSelected,
                                            onClick = { if (!isBusy) onSelectTab(tipo) },
                                            label = {
                                                Text(
                                                    text = if (tipo == TipoMovimentacao.SAIDA) "Salvar em SAÍDAS" else "Salvar em RETORNOS",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            },
                                            colors = FilterChipDefaults.filterChipColors(
                                                containerColor = Color.White.copy(alpha = 0.12f),
                                                labelColor = Color.White.copy(alpha = 0.85f),
                                                selectedContainerColor = chipAccent,
                                                selectedLabelColor = Color.White,
                                            ),
                                            border = BorderStroke(
                                                1.dp,
                                                if (isSelected) chipAccent else Color.White.copy(alpha = 0.25f),
                                            ),
                                            modifier = Modifier.testTag("scanner_tipo_${tipo.code}"),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Middle flexible viewfinder / fallback zone
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    ) {
                        if (capturedPreviewBitmap == null) {
                            if (hasCameraPermission && cameraAvailable) {
                                ScannerViewfinderOverlay(
                                    accentColor = accentColor,
                                    isLandscape = false,
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .verticalScroll(rememberScrollState())
                                        .padding(
                                            horizontal = if (isNarrowWidth) 12.dp else 20.dp,
                                            vertical = 12.dp,
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    PermissionOrFallbackCard(
                                        hasPermission = hasCameraPermission,
                                        cameraError = cameraInitError,
                                        onRequestPermission = {
                                            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                        },
                                        onPickFromGallery = { launchGalleryPicker() },
                                        onOpenSystemCamera = { launchSystemCamera() },
                                        isCompact = isCompactHeight,
                                        modifier = Modifier.widthIn(max = 460.dp),
                                    )
                                }
                            }
                        }
                    }

                    // Bottom pinned action bar, live barcode card & error feedback
                    Surface(
                        color = Color.Black.copy(alpha = 0.78f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(
                                modifier = Modifier
                                    .widthIn(max = 640.dp)
                                    .fillMaxWidth()
                                    .padding(
                                        horizontal = if (isNarrowWidth) 12.dp else 18.dp,
                                        vertical = if (isCompactHeight) 8.dp else 12.dp,
                                    ),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(if (isCompactHeight) 6.dp else 10.dp),
                            ) {
                                val activeBarcode = detectedBarcode
                                val showContinuousPill = !lastContinuousFeedback.isNullOrBlank() && !isBusy
                                val showLiveBanner = activeBarcode != null && !isBusy
                                val showErrorBanner = displayedScanError != null
                                val showHelperText = !isBusy && activeBarcode == null

                                if (showContinuousPill || showLiveBanner || showErrorBanner || showHelperText) {
                                    val maxBannerHeight = when {
                                        isUltraCompactHeight -> (availableHeight * 0.36f).coerceIn(84.dp, 150.dp)
                                        isVeryCompactHeight -> (availableHeight - 236.dp).coerceIn(140.dp, 220.dp)
                                        isCompactHeight -> (availableHeight - 280.dp).coerceIn(180.dp, 280.dp)
                                        else -> (availableHeight * 0.38f).coerceIn(220.dp, 320.dp)
                                    }
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(max = maxBannerHeight)
                                            .verticalScroll(rememberScrollState()),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(if (isCompactHeight) 6.dp else 8.dp),
                                    ) {
                                        ScannerStatusAndBanners(
                                            selectedTab = selectedTab,
                                            continuousModeEnabled = continuousModeEnabled,
                                            lastContinuousFeedback = lastContinuousFeedback,
                                            activeBarcode = activeBarcode,
                                            duplicateBySscc = duplicateBySscc,
                                            matchedKnownPallet = matchedKnownPallet,
                                            gs1CompletePreview = gs1CompletePreview,
                                            displayedScanError = displayedScanError,
                                            isBusy = isBusy,
                                            isOnline = isOnline,
                                            isLandscape = false,
                                            isVeryCompactHeight = isVeryCompactHeight,
                                            onQuickSave = { barcode, matched ->
                                                clearAllScanErrors()
                                                onQuickSaveFromBarcode(barcode, matched)
                                            },
                                            onReview = { barcode, matched ->
                                                clearAllScanErrors()
                                                onReviewFromBarcode(barcode, matched)
                                            },
                                            onDismissBarcode = { detectedBarcode = null },
                                            onRetryAfterError = {
                                                capturedPreviewBitmap = null
                                                clearAllScanErrors()
                                            },
                                        )
                                    }
                                }

                                val captureButtonSize = when {
                                    isVeryCompactHeight -> 54.dp
                                    isCompactHeight -> 62.dp
                                    else -> 72.dp
                                }
                                val captureIconSize = when {
                                    isVeryCompactHeight -> 24.dp
                                    isCompactHeight -> 26.dp
                                    else -> 30.dp
                                }
                                val showInlineReviewInRow =
                                    (continuousModeEnabled || continuousQueueCount > 0) && isUltraCompactHeight

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Box(
                                        modifier = Modifier.weight(1f),
                                        contentAlignment = Alignment.CenterStart,
                                    ) {
                                        ScannerGalleryButton(
                                            iconOnly = false,
                                            enabled = !isBusy,
                                            isNarrowWidth = isNarrowWidth,
                                            isVeryCompactHeight = isVeryCompactHeight,
                                            onClick = { launchGalleryPicker() },
                                        )
                                    }

                                    ScannerCaptureButton(
                                        size = captureButtonSize,
                                        iconSize = captureIconSize,
                                        accentColor = accentColor,
                                        enabled = !isBusy,
                                        onClick = performPhotoCapture,
                                    )

                                    Box(
                                        modifier = Modifier.weight(1f),
                                        contentAlignment = Alignment.CenterEnd,
                                    ) {
                                        if (showInlineReviewInRow) {
                                            ScannerContinuousReviewButton(
                                                compact = true,
                                                isBusy = isBusy,
                                                continuousQueueCount = continuousQueueCount,
                                                onClick = onOpenContinuousReview,
                                            )
                                        }
                                    }
                                }

                                if ((continuousModeEnabled || continuousQueueCount > 0) && !showInlineReviewInRow) {
                                    ScannerContinuousReviewButton(
                                        compact = false,
                                        isBusy = isBusy,
                                        continuousQueueCount = continuousQueueCount,
                                        isVeryCompactHeight = isVeryCompactHeight,
                                        onClick = onOpenContinuousReview,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (shutterFlashAlpha.value > 0.01f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.White.copy(alpha = shutterFlashAlpha.value)),
                )
            }

            if (isBusy) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.56f))
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .testTag("scanner_analisando_overlay"),
                    contentAlignment = Alignment.Center,
                ) {
                    ScannerLaserSweepOverlay(accentColor = accentColor)
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(20.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(16.dp),
                            tonalElevation = 6.dp,
                            modifier = Modifier.widthIn(max = 420.dp),
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 24.dp, vertical = 20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                CircularProgressIndicator(color = accentColor)
                                Text(
                                    text = if (isCapturingPhoto && !isScanning) {
                                        "Foto capturada! Lendo folha..."
                                    } else if (!isOnline) {
                                        "Lendo offline (Barcode + OCR)..."
                                    } else {
                                        "Identificando dados da folha..."
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center,
                                )
                                Text(
                                    text = "Extraindo referência, lote, ordem, datas, MP, SSCC e quantidade.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScannerModeAndFlashButtons(
    accentColor: Color,
    continuousModeEnabled: Boolean,
    onToggleContinuousMode: (Boolean) -> Unit,
    showFlash: Boolean,
    flashEnabled: Boolean,
    onToggleFlash: () -> Unit,
    isBusy: Boolean,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        val continuousTint by animateColorAsState(
            targetValue = if (continuousModeEnabled) accentColor else Color.White,
            animationSpec = tween(durationMillis = 220),
            label = "continuous_tint",
        )
        val continuousBgColor by animateColorAsState(
            targetValue = if (continuousModeEnabled) {
                accentColor.copy(alpha = 0.22f)
            } else {
                Color.White.copy(alpha = 0.08f)
            },
            animationSpec = tween(durationMillis = 220),
            label = "continuous_bg",
        )
        val continuousScale by animateFloatAsState(
            targetValue = if (continuousModeEnabled) 1.08f else 1f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMedium,
            ),
            label = "continuous_scale",
        )
        val continuousRotation by animateFloatAsState(
            targetValue = if (continuousModeEnabled) 180f else 0f,
            animationSpec = tween(durationMillis = 320),
            label = "continuous_rotation",
        )
        val continuousSlashAlpha by animateFloatAsState(
            targetValue = if (continuousModeEnabled) 0f else 1f,
            animationSpec = tween(durationMillis = 200),
            label = "continuous_slash",
        )

        IconButton(
            onClick = { if (!isBusy) onToggleContinuousMode(!continuousModeEnabled) },
            enabled = !isBusy,
            modifier = Modifier
                .size(48.dp)
                .background(continuousBgColor, CircleShape)
                .semantics {
                    role = Role.Switch
                    toggleableState = if (continuousModeEnabled) {
                        ToggleableState.On
                    } else {
                        ToggleableState.Off
                    }
                }
                .testTag("scanner_modo_continuo_switch"),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(24.dp)
                    .graphicsLayer {
                        scaleX = continuousScale
                        scaleY = continuousScale
                    }
                    .drawWithContent {
                        drawContent()
                        if (continuousSlashAlpha > 0.01f) {
                            val inset = size.minDimension * 0.16f
                            val start = Offset(inset, inset)
                            val end = Offset(size.width - inset, size.height - inset)
                            drawLine(
                                color = Color(0xFF0B1018).copy(alpha = 0.85f * continuousSlashAlpha),
                                start = start,
                                end = end,
                                strokeWidth = 4.2.dp.toPx(),
                                cap = StrokeCap.Round,
                            )
                            drawLine(
                                color = Color.White.copy(alpha = continuousSlashAlpha),
                                start = start,
                                end = end,
                                strokeWidth = 2.dp.toPx(),
                                cap = StrokeCap.Round,
                            )
                        }
                    },
            ) {
                Icon(
                    imageVector = Icons.Filled.Autorenew,
                    contentDescription = if (continuousModeEnabled) {
                        "Modo contínuo ativado"
                    } else {
                        "Modo contínuo desativado"
                    },
                    tint = continuousTint,
                    modifier = Modifier
                        .size(24.dp)
                        .graphicsLayer { rotationZ = continuousRotation },
                )
            }
        }

        if (showFlash) {
            val flashTint by animateColorAsState(
                targetValue = if (flashEnabled) Color(0xFFFACC15) else Color.White,
                animationSpec = tween(durationMillis = 220),
                label = "flash_tint",
            )
            val flashBgColor by animateColorAsState(
                targetValue = if (flashEnabled) {
                    Color(0xFFFACC15).copy(alpha = 0.22f)
                } else {
                    Color.White.copy(alpha = 0.08f)
                },
                animationSpec = tween(durationMillis = 220),
                label = "flash_bg",
            )
            val flashScale by animateFloatAsState(
                targetValue = if (flashEnabled) 1.08f else 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium,
                ),
                label = "flash_scale",
            )

            IconButton(
                onClick = onToggleFlash,
                enabled = !isBusy,
                modifier = Modifier
                    .size(48.dp)
                    .background(flashBgColor, CircleShape)
                    .testTag("scanner_flash_button"),
            ) {
                AnimatedContent(
                    targetState = flashEnabled,
                    transitionSpec = {
                        (fadeIn(tween(180)) + scaleIn(initialScale = 0.8f, animationSpec = tween(180)))
                            .togetherWith(fadeOut(tween(150)) + scaleOut(targetScale = 0.8f, animationSpec = tween(150)))
                    },
                    label = "flash_icon_anim",
                ) { active ->
                    Icon(
                        imageVector = if (active) Icons.Filled.FlashOn else Icons.Filled.FlashOff,
                        contentDescription = if (active) "Desligar flash" else "Ligar flash",
                        tint = flashTint,
                        modifier = Modifier
                            .size(24.dp)
                            .graphicsLayer {
                                scaleX = flashScale
                                scaleY = flashScale
                            },
                    )
                }
            }
        }
    }
}

@Composable
private fun ScannerStatusAndBanners(
    selectedTab: TipoMovimentacao,
    continuousModeEnabled: Boolean,
    lastContinuousFeedback: String?,
    activeBarcode: ParsedGs1Barcode?,
    duplicateBySscc: Movimentacao?,
    matchedKnownPallet: Movimentacao?,
    gs1CompletePreview: ScannedPalletData?,
    displayedScanError: String?,
    isBusy: Boolean,
    isOnline: Boolean,
    isLandscape: Boolean,
    isVeryCompactHeight: Boolean,
    onQuickSave: (ParsedGs1Barcode, Movimentacao?) -> Unit,
    onReview: (ParsedGs1Barcode, Movimentacao?) -> Unit,
    onDismissBarcode: () -> Unit,
    onRetryAfterError: () -> Unit,
) {
    if (!lastContinuousFeedback.isNullOrBlank() && !isBusy) {
        Surface(
            color = MaterialTheme.colorScheme.primaryContainer,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(
                1.dp,
                MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("scanner_continuo_feedback_pill"),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = lastContinuousFeedback,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = if (isLandscape) 2 else 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }

    if (activeBarcode != null && !isBusy) {
        LiveBarcodeBanner(
            barcode = activeBarcode,
            selectedTab = selectedTab,
            continuousModeEnabled = continuousModeEnabled,
            duplicateMovement = duplicateBySscc,
            matchedMovement = matchedKnownPallet,
            gs1CompletePreview = gs1CompletePreview,
            onQuickSave = { onQuickSave(activeBarcode, matchedKnownPallet) },
            onReview = { onReview(activeBarcode, matchedKnownPallet) },
            onDismissBarcode = onDismissBarcode,
        )
    }

    if (displayedScanError != null) {
        Surface(
            color = Color(0xE61E2430),
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("scanner_error_banner"),
        ) {
            Column(
                modifier = Modifier.padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = displayedScanError,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.92f),
                )
                OutlinedButton(
                    onClick = onRetryAfterError,
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = Color.White,
                    ),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .align(Alignment.End),
                ) {
                    Text("Tentar novamente")
                }
            }
        }
    }

    if (!isBusy && activeBarcode == null) {
        Text(
            text = when {
                isLandscape && isOnline -> "Enquadre a folha no quadrado à esquerda ou aponte para o SSCC"
                isLandscape -> "Offline: enquadre no quadrado à esquerda para OCR ou SSCC"
                isOnline -> "Aponte para o código de barras SSCC ou enquadre a folha inteira"
                else -> "Offline: aponte para o SSCC para validar na hora ou capture a folha via OCR"
            },
            style = MaterialTheme.typography.bodySmall,
            color = Color.White.copy(alpha = 0.85f),
            textAlign = TextAlign.Center,
            maxLines = if (isVeryCompactHeight && !isLandscape) 1 else 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ScannerGalleryButton(
    iconOnly: Boolean,
    enabled: Boolean,
    isNarrowWidth: Boolean,
    isVeryCompactHeight: Boolean,
    onClick: () -> Unit,
) {
    if (iconOnly) {
        OutlinedButton(
            onClick = onClick,
            enabled = enabled,
            shape = CircleShape,
            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.45f)),
            contentPadding = PaddingValues(0.dp),
            modifier = Modifier
                .size(52.dp)
                .testTag("scanner_galeria_button"),
        ) {
            Icon(
                imageVector = Icons.Outlined.PhotoLibrary,
                contentDescription = "Selecionar foto da galeria",
                modifier = Modifier.size(22.dp),
            )
        }
    } else {
        OutlinedButton(
            onClick = onClick,
            enabled = enabled,
            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.45f)),
            contentPadding = PaddingValues(
                horizontal = if (isNarrowWidth) 10.dp else 14.dp,
                vertical = if (isVeryCompactHeight) 6.dp else 10.dp,
            ),
            modifier = Modifier
                .defaultMinSize(minHeight = 48.dp)
                .testTag("scanner_galeria_button"),
        ) {
            Icon(
                imageVector = Icons.Outlined.PhotoLibrary,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "Galeria",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ScannerCaptureButton(
    size: androidx.compose.ui.unit.Dp,
    iconSize: androidx.compose.ui.unit.Dp,
    accentColor: Color,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        contentPadding = PaddingValues(0.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = accentColor,
            contentColor = Color.White,
        ),
        modifier = Modifier
            .size(size)
            .testTag("capturar_folha_button"),
    ) {
        Icon(
            imageVector = Icons.Filled.DocumentScanner,
            contentDescription = "Capturar folha de palete",
            modifier = Modifier.size(iconSize),
        )
    }
}

@Composable
private fun ScannerContinuousReviewButton(
    compact: Boolean,
    isBusy: Boolean,
    continuousQueueCount: Int,
    isVeryCompactHeight: Boolean = false,
    onClick: () -> Unit,
) {
    Button(
        onClick = onClick,
        enabled = !isBusy && continuousQueueCount > 0,
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            disabledContainerColor = Color.White.copy(alpha = 0.16f),
            disabledContentColor = Color.White.copy(alpha = 0.55f),
        ),
        shape = RoundedCornerShape(12.dp),
        contentPadding = if (compact) {
            PaddingValues(horizontal = 10.dp, vertical = 8.dp)
        } else {
            ButtonDefaults.ContentPadding
        },
        modifier = if (compact) {
            Modifier
                .defaultMinSize(minHeight = 48.dp)
                .testTag("concluir_escaneamento_continuo_button")
        } else {
            Modifier
                .fillMaxWidth()
                .heightIn(min = if (isVeryCompactHeight) 44.dp else 48.dp)
                .testTag("concluir_escaneamento_continuo_button")
        },
    ) {
        Icon(
            imageVector = Icons.Filled.Checklist,
            contentDescription = null,
            modifier = Modifier.size(if (compact) 16.dp else 18.dp),
        )
        Spacer(modifier = Modifier.width(if (compact) 6.dp else 8.dp))
        Text(
            text = when {
                compact && continuousQueueCount > 0 -> "Revisar ($continuousQueueCount)"
                compact -> "Fila (0)"
                continuousQueueCount > 0 -> "Concluir e Revisar ($continuousQueueCount)"
                else -> "Escaneie os paletes para revisar"
            },
            style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ScannerModeAndFlashButtons(
    accentColor: Color,
    continuousModeEnabled: Boolean,
    onToggleContinuousMode: (Boolean) -> Unit,
    showFlash: Boolean,
    flashEnabled: Boolean,
    onToggleFlash: () -> Unit,
    isBusy: Boolean,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        val continuousTint by animateColorAsState(
            targetValue = if (continuousModeEnabled) accentColor else Color.White,
            animationSpec = tween(durationMillis = 220),
            label = "continuous_tint",
        )
        val continuousBgColor by animateColorAsState(
            targetValue = if (continuousModeEnabled) {
                accentColor.copy(alpha = 0.22f)
            } else {
                Color.White.copy(alpha = 0.08f)
            },
            animationSpec = tween(durationMillis = 220),
            label = "continuous_bg",
        )
        val continuousScale by animateFloatAsState(
            targetValue = if (continuousModeEnabled) 1.08f else 1f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMedium,
            ),
            label = "continuous_scale",
        )
        val continuousRotation by animateFloatAsState(
            targetValue = if (continuousModeEnabled) 180f else 0f,
            animationSpec = tween(durationMillis = 320),
            label = "continuous_rotation",
        )
        val continuousSlashAlpha by animateFloatAsState(
            targetValue = if (continuousModeEnabled) 0f else 1f,
            animationSpec = tween(durationMillis = 200),
            label = "continuous_slash",
        )

        IconButton(
            onClick = { if (!isBusy) onToggleContinuousMode(!continuousModeEnabled) },
            enabled = !isBusy,
            modifier = Modifier
                .size(48.dp)
                .background(continuousBgColor, CircleShape)
                .semantics {
                    role = Role.Switch
                    toggleableState = if (continuousModeEnabled) {
                        ToggleableState.On
                    } else {
                        ToggleableState.Off
                    }
                }
                .testTag("scanner_modo_continuo_switch"),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(24.dp)
                    .graphicsLayer {
                        scaleX = continuousScale
                        scaleY = continuousScale
                    }
                    .drawWithContent {
                        drawContent()
                        if (continuousSlashAlpha > 0.01f) {
                            val inset = size.minDimension * 0.16f
                            val start = Offset(inset, inset)
                            val end = Offset(size.width - inset, size.height - inset)
                            drawLine(
                                color = Color(0xFF0B1018).copy(alpha = 0.85f * continuousSlashAlpha),
                                start = start,
                                end = end,
                                strokeWidth = 4.2.dp.toPx(),
                                cap = StrokeCap.Round,
                            )
                            drawLine(
                                color = Color.White.copy(alpha = continuousSlashAlpha),
                                start = start,
                                end = end,
                                strokeWidth = 2.dp.toPx(),
                                cap = StrokeCap.Round,
                            )
                        }
                    },
            ) {
                Icon(
                    imageVector = Icons.Filled.Autorenew,
                    contentDescription = if (continuousModeEnabled) {
                        "Modo contínuo ativado"
                    } else {
                        "Modo contínuo desativado"
                    },
                    tint = continuousTint,
                    modifier = Modifier
                        .size(24.dp)
                        .graphicsLayer { rotationZ = continuousRotation },
                )
            }
        }

        if (showFlash) {
            val flashTint by animateColorAsState(
                targetValue = if (flashEnabled) Color(0xFFFACC15) else Color.White,
                animationSpec = tween(durationMillis = 220),
                label = "flash_tint",
            )
            val flashBgColor by animateColorAsState(
                targetValue = if (flashEnabled) {
                    Color(0xFFFACC15).copy(alpha = 0.22f)
                } else {
                    Color.White.copy(alpha = 0.08f)
                },
                animationSpec = tween(durationMillis = 220),
                label = "flash_bg",
            )
            val flashScale by animateFloatAsState(
                targetValue = if (flashEnabled) 1.08f else 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium,
                ),
                label = "flash_scale",
            )

            IconButton(
                onClick = onToggleFlash,
                enabled = !isBusy,
                modifier = Modifier
                    .size(48.dp)
                    .background(flashBgColor, CircleShape)
                    .testTag("scanner_flash_button"),
            ) {
                AnimatedContent(
                    targetState = flashEnabled,
                    transitionSpec = {
                        (fadeIn(tween(180)) + scaleIn(initialScale = 0.8f, animationSpec = tween(180)))
                            .togetherWith(fadeOut(tween(150)) + scaleOut(targetScale = 0.8f, animationSpec = tween(150)))
                    },
                    label = "flash_icon_anim",
                ) { active ->
                    Icon(
                        imageVector = if (active) Icons.Filled.FlashOn else Icons.Filled.FlashOff,
                        contentDescription = if (active) "Desligar flash" else "Ligar flash",
                        tint = flashTint,
                        modifier = Modifier
                            .size(24.dp)
                            .graphicsLayer {
                                scaleX = flashScale
                                scaleY = flashScale
                            },
                    )
                }
            }
        }
    }
}

@Composable
private fun ScannerStatusAndBanners(
    selectedTab: TipoMovimentacao,
    continuousModeEnabled: Boolean,
    lastContinuousFeedback: String?,
    activeBarcode: ParsedGs1Barcode?,
    duplicateBySscc: Movimentacao?,
    matchedKnownPallet: Movimentacao?,
    gs1CompletePreview: ScannedPalletData?,
    displayedScanError: String?,
    isBusy: Boolean,
    isOnline: Boolean,
    isLandscape: Boolean,
    isVeryCompactHeight: Boolean,
    onQuickSave: (ParsedGs1Barcode, Movimentacao?) -> Unit,
    onReview: (ParsedGs1Barcode, Movimentacao?) -> Unit,
    onDismissBarcode: () -> Unit,
    onRetryAfterError: () -> Unit,
) {
    if (!lastContinuousFeedback.isNullOrBlank() && !isBusy) {
        Surface(
            color = MaterialTheme.colorScheme.primaryContainer,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(
                1.dp,
                MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("scanner_continuo_feedback_pill"),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = lastContinuousFeedback,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = if (isLandscape) 2 else 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }

    if (activeBarcode != null && !isBusy) {
        LiveBarcodeBanner(
            barcode = activeBarcode,
            selectedTab = selectedTab,
            continuousModeEnabled = continuousModeEnabled,
            duplicateMovement = duplicateBySscc,
            matchedMovement = matchedKnownPallet,
            gs1CompletePreview = gs1CompletePreview,
            onQuickSave = { onQuickSave(activeBarcode, matchedKnownPallet) },
            onReview = { onReview(activeBarcode, matchedKnownPallet) },
            onDismissBarcode = onDismissBarcode,
        )
    }

    if (displayedScanError != null) {
        Surface(
            color = Color(0xE61E2430),
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("scanner_error_banner"),
        ) {
            Column(
                modifier = Modifier.padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = displayedScanError,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.92f),
                )
                OutlinedButton(
                    onClick = onRetryAfterError,
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = Color.White,
                    ),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .align(Alignment.End),
                ) {
                    Text("Tentar novamente")
                }
            }
        }
    }

    if (!isBusy && activeBarcode == null) {
        Text(
            text = when {
                isLandscape && isOnline -> "Enquadre a folha no quadrado à esquerda ou aponte para o SSCC"
                isLandscape -> "Offline: enquadre no quadrado à esquerda para OCR ou SSCC"
                isOnline -> "Aponte para o código de barras SSCC ou enquadre a folha inteira"
                else -> "Offline: aponte para o SSCC para validar na hora ou capture a folha via OCR"
            },
            style = MaterialTheme.typography.bodySmall,
            color = Color.White.copy(alpha = 0.85f),
            textAlign = TextAlign.Center,
            maxLines = if (isVeryCompactHeight && !isLandscape) 1 else 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ScannerGalleryButton(
    iconOnly: Boolean,
    enabled: Boolean,
    isNarrowWidth: Boolean,
    isVeryCompactHeight: Boolean,
    onClick: () -> Unit,
) {
    if (iconOnly) {
        OutlinedButton(
            onClick = onClick,
            enabled = enabled,
            shape = CircleShape,
            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.45f)),
            contentPadding = PaddingValues(0.dp),
            modifier = Modifier
                .size(52.dp)
                .testTag("scanner_galeria_button"),
        ) {
            Icon(
                imageVector = Icons.Outlined.PhotoLibrary,
                contentDescription = "Selecionar foto da galeria",
                modifier = Modifier.size(22.dp),
            )
        }
    } else {
        OutlinedButton(
            onClick = onClick,
            enabled = enabled,
            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.45f)),
            contentPadding = PaddingValues(
                horizontal = if (isNarrowWidth) 10.dp else 14.dp,
                vertical = if (isVeryCompactHeight) 6.dp else 10.dp,
            ),
            modifier = Modifier
                .defaultMinSize(minHeight = 48.dp)
                .testTag("scanner_galeria_button"),
        ) {
            Icon(
                imageVector = Icons.Outlined.PhotoLibrary,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "Galeria",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ScannerCaptureButton(
    size: androidx.compose.ui.unit.Dp,
    iconSize: androidx.compose.ui.unit.Dp,
    accentColor: Color,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        contentPadding = PaddingValues(0.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = accentColor,
            contentColor = Color.White,
        ),
        modifier = Modifier
            .size(size)
            .testTag("capturar_folha_button"),
    ) {
        Icon(
            imageVector = Icons.Filled.DocumentScanner,
            contentDescription = "Capturar folha de palete",
            modifier = Modifier.size(iconSize),
        )
    }
}

@Composable
private fun ScannerContinuousReviewButton(
    compact: Boolean,
    isBusy: Boolean,
    continuousQueueCount: Int,
    isVeryCompactHeight: Boolean = false,
    onClick: () -> Unit,
) {
    Button(
        onClick = onClick,
        enabled = !isBusy && continuousQueueCount > 0,
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            disabledContainerColor = Color.White.copy(alpha = 0.16f),
            disabledContentColor = Color.White.copy(alpha = 0.55f),
        ),
        shape = RoundedCornerShape(12.dp),
        contentPadding = if (compact) {
            PaddingValues(horizontal = 10.dp, vertical = 8.dp)
        } else {
            ButtonDefaults.ContentPadding
        },
        modifier = if (compact) {
            Modifier
                .defaultMinSize(minHeight = 48.dp)
                .testTag("concluir_escaneamento_continuo_button")
        } else {
            Modifier
                .fillMaxWidth()
                .heightIn(min = if (isVeryCompactHeight) 44.dp else 48.dp)
                .testTag("concluir_escaneamento_continuo_button")
        },
    ) {
        Icon(
            imageVector = Icons.Filled.Checklist,
            contentDescription = null,
            modifier = Modifier.size(if (compact) 16.dp else 18.dp),
        )
        Spacer(modifier = Modifier.width(if (compact) 6.dp else 8.dp))
        Text(
            text = when {
                compact && continuousQueueCount > 0 -> "Revisar ($continuousQueueCount)"
                compact -> "Fila (0)"
                continuousQueueCount > 0 -> "Concluir e Revisar ($continuousQueueCount)"
                else -> "Escaneie os paletes para revisar"
            },
            style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun LiveBarcodeBanner(
    barcode: ParsedGs1Barcode,
    selectedTab: TipoMovimentacao,
    continuousModeEnabled: Boolean,
    duplicateMovement: Movimentacao?,
    matchedMovement: Movimentacao?,
    gs1CompletePreview: ScannedPalletData?,
    onQuickSave: () -> Unit,
    onReview: () -> Unit,
    onDismissBarcode: () -> Unit,
) {
    val ssccDisplay = barcode.sscc.ifBlank { barcode.displayCode }

    when {
        duplicateMovement != null -> {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.65f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("scanner_sscc_duplicado_banner"),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.WarningAmber,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = "SSCC já lançado em ${selectedTab.tabLabel}",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                        Text(
                            text = "SSCC $ssccDisplay • SKU ${duplicateMovement.sku} • Lote ${duplicateMovement.lote.ifBlank { "Sem lote" }}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(onClick = onDismissBarcode) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Limpar código detectado",
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                        )
                    }
                }
            }
        }

        matchedMovement != null -> {
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.6f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("scanner_sscc_match_card"),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (selectedTab == TipoMovimentacao.RETORNO) {
                                    "Palete encontrado • Retorno rápido offline"
                                } else {
                                    "Palete encontrado pelo SSCC"
                                },
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                            Text(
                                text = "SKU ${matchedMovement.sku} • ${matchedMovement.descricao}",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "Lote ${matchedMovement.lote.ifBlank { "Sem lote" }} • ${formatCount(matchedMovement.quantidade)} un • SSCC $ssccDisplay",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(onClick = onDismissBarcode) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Limpar código detectado",
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                        }
                    }

                    LiveBarcodeActionsRow(
                        continuousModeEnabled = continuousModeEnabled,
                        onReview = onReview,
                        onQuickSave = onQuickSave,
                    )
                }
            }
        }

        gs1CompletePreview != null -> {
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("scanner_sscc_match_card"),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.QrCodeScanner,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "GS1-128 completo lido offline",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                            Text(
                                text = "SKU ${gs1CompletePreview.referencia} • ${gs1CompletePreview.descricao}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "Lote ${gs1CompletePreview.lote.ifBlank { "Sem lote" }} • ${formatCount(gs1CompletePreview.quantidade)} un • SSCC $ssccDisplay",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(onClick = onDismissBarcode) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Limpar código detectado",
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                        }
                    }
                    LiveBarcodeActionsRow(
                        continuousModeEnabled = continuousModeEnabled,
                        onReview = onReview,
                        onQuickSave = onQuickSave,
                    )
                }
            }
        }

        else -> {
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("scanner_sscc_detectado_pill"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.QrCodeScanner,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${barcode.formatLabel.ifBlank { "Código" }}: $ssccDisplay",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "SSCC validado! Capture a folha para preencher SKU, lote e qtd.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(onClick = onDismissBarcode) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Limpar código detectado",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveBarcodeActionsRow(
    continuousModeEnabled: Boolean,
    onReview: () -> Unit,
    onQuickSave: () -> Unit,
) {
    val quickSaveLabel = if (continuousModeEnabled) "Adicionar à fila" else "Salvar agora"
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        if (!continuousModeEnabled && maxWidth < 290.dp) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onReview,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("revisar_palete_sscc_button"),
                ) {
                    Text("Revisar", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Button(
                    onClick = onQuickSave,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("usar_palete_sscc_button"),
                ) {
                    Text(quickSaveLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (!continuousModeEnabled) {
                    OutlinedButton(
                        onClick = onReview,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("revisar_palete_sscc_button"),
                    ) {
                        Text("Revisar", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Button(
                    onClick = onQuickSave,
                    modifier = Modifier
                        .weight(1.2f)
                        .heightIn(min = 48.dp)
                        .testTag("usar_palete_sscc_button"),
                ) {
                    Text(quickSaveLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun ScannerLaserSweepOverlay(accentColor: Color) {
    val transition = rememberInfiniteTransition(label = "scanner_laser_transition")
    val progress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "scanner_laser_progress",
    )

    Canvas(modifier = Modifier.fillMaxSize()) {
        val topBound = size.height * 0.22f
        val bottomBound = size.height * 0.78f
        val lineY = topBound + (bottomBound - topBound) * progress
        val bandHeight = 48.dp.toPx()

        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.Transparent,
                    accentColor.copy(alpha = 0.28f),
                    accentColor.copy(alpha = 0.05f),
                ),
                startY = lineY - bandHeight,
                endY = lineY,
            ),
            topLeft = Offset(0f, lineY - bandHeight),
            size = Size(size.width, bandHeight),
        )
        drawLine(
            color = accentColor.copy(alpha = 0.9f),
            start = Offset(size.width * 0.08f, lineY),
            end = Offset(size.width * 0.92f, lineY),
            strokeWidth = 3.dp.toPx(),
        )
    }
}

@OptIn(ExperimentalGetImage::class)
@Composable
private fun CameraXPreviewLayer(
    flashEnabled: Boolean,
    onBarcodeDetected: (ParsedGs1Barcode) -> Unit,
    onCameraReady: (Camera, ImageCapture, PreviewView) -> Unit,
    onCameraError: (String) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val onBarcodeState by rememberUpdatedState(onBarcodeDetected)
    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }

    DisposableEffect(lifecycleOwner) {
        val providerFuture = ProcessCameraProvider.getInstance(context)
        val mainExecutor = ContextCompat.getMainExecutor(context)
        val analysisExecutor = Executors.newSingleThreadExecutor()
        val barcodeScanner = OfflineMlKitScanner.createLiveBarcodeScanner()
        val isProcessingFrame = AtomicBoolean(false)
        val lastAnalysisAtMs = AtomicLong(0L)
        var boundProvider: ProcessCameraProvider? = null

        val listener = Runnable {
            runCatching {
                val cameraProvider = providerFuture.get()
                boundProvider = cameraProvider
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }
                val resolutionSelector = ResolutionSelector.Builder()
                    .setResolutionStrategy(
                        ResolutionStrategy(
                            android.util.Size(1280, 960),
                            ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER,
                        )
                    )
                    .build()
                val imageCapture = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                    .setFlashMode(ImageCapture.FLASH_MODE_OFF)
                    .setResolutionSelector(resolutionSelector)
                    .build()

                val imageAnalysis = ImageAnalysis.Builder()
                    .setResolutionSelector(resolutionSelector)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()

                imageAnalysis.setAnalyzer(analysisExecutor) { imageProxy ->
                    val now = SystemClock.elapsedRealtime()
                    val mediaImage = imageProxy.image
                    if (mediaImage == null ||
                        now - lastAnalysisAtMs.get() < LIVE_BARCODE_THROTTLE_MS ||
                        !isProcessingFrame.compareAndSet(false, true)
                    ) {
                        imageProxy.close()
                        return@setAnalyzer
                    }
                    lastAnalysisAtMs.set(now)
                    val inputImage = InputImage.fromMediaImage(
                        mediaImage,
                        imageProxy.imageInfo.rotationDegrees,
                    )
                    barcodeScanner.process(inputImage)
                        .addOnSuccessListener { barcodes ->
                            val parsed = OfflineMlKitScanner.selectBestGs1Barcode(barcodes)
                            if (parsed != null) {
                                mainExecutor.execute { onBarcodeState(parsed) }
                            }
                        }
                        .addOnCompleteListener {
                            isProcessingFrame.set(false)
                            imageProxy.close()
                        }
                }

                val selector = when {
                    cameraProvider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) ->
                        CameraSelector.DEFAULT_BACK_CAMERA
                    cameraProvider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) ->
                        CameraSelector.DEFAULT_FRONT_CAMERA
                    else -> throw IllegalStateException("Nenhuma câmera disponível neste dispositivo.")
                }

                cameraProvider.unbindAll()
                val camera = cameraProvider.bindToLifecycle(
                    lifecycleOwner,
                    selector,
                    preview,
                    imageCapture,
                    imageAnalysis,
                )
                camera.cameraControl.enableTorch(flashEnabled)
                onCameraReady(camera, imageCapture, previewView)
            }.onFailure { err ->
                Log.w(TAG, "CameraX initialization failed", err)
                onCameraError(err.localizedMessage ?: "Não foi possível abrir a câmera ao vivo.")
            }
        }

        providerFuture.addListener(listener, mainExecutor)

        onDispose {
            runCatching { boundProvider?.unbindAll() }
            runCatching { barcodeScanner.close() }
            runCatching { analysisExecutor.shutdown() }
        }
    }

    AndroidView(
        factory = { previewView },
        modifier = Modifier.fillMaxSize(),
    )
}

internal fun calcularDimensoesEnquadramentoScanner(
    widthPx: Float,
    heightPx: Float,
    isLandscape: Boolean,
    maxPortraitWidthPx: Float,
    minPortraitHeightPx: Float,
): Pair<Float, Float> {
    if (isLandscape) {
        val side = minOf(widthPx * 0.86f, heightPx * 0.86f)
            .coerceAtLeast(minOf(widthPx, heightPx) * 0.5f)
        return side to side
    }
    val boxWidth = (widthPx * 0.86f).coerceAtMost(maxPortraitWidthPx)
    val minBoxHeight = minOf(heightPx * 0.88f, minPortraitHeightPx)
    val boxHeight = (heightPx * 0.72f).coerceIn(minBoxHeight, heightPx * 0.88f)
    return boxWidth to boxHeight
}

@Composable
private fun ScannerViewfinderOverlay(
    accentColor: Color,
    isLandscape: Boolean,
) {
    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .testTag("scanner_viewfinder_overlay"),
    ) {
        val (boxWidth, boxHeight) = calcularDimensoesEnquadramentoScanner(
            widthPx = size.width,
            heightPx = size.height,
            isLandscape = isLandscape,
            maxPortraitWidthPx = 520.dp.toPx(),
            minPortraitHeightPx = 88.dp.toPx(),
        )
        val left = (size.width - boxWidth) / 2f
        val top = (size.height - boxHeight) / 2f

        drawRect(color = Color.Black.copy(alpha = 0.45f))
        drawRoundRect(
            color = Color.Transparent,
            topLeft = Offset(left, top),
            size = Size(boxWidth, boxHeight),
            cornerRadius = CornerRadius(18.dp.toPx(), 18.dp.toPx()),
            blendMode = BlendMode.Clear,
        )
        drawRoundRect(
            color = accentColor,
            topLeft = Offset(left, top),
            size = Size(boxWidth, boxHeight),
            cornerRadius = CornerRadius(18.dp.toPx(), 18.dp.toPx()),
            style = Stroke(width = 2.5.dp.toPx()),
        )
    }
}

@Composable
private fun PermissionOrFallbackCard(
    hasPermission: Boolean,
    cameraError: String?,
    onRequestPermission: () -> Unit,
    onPickFromGallery: () -> Unit,
    onOpenSystemCamera: () -> Unit,
    isCompact: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(16.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(if (isCompact) 16.dp else 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (isCompact) 10.dp else 12.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.DocumentScanner,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(if (isCompact) 36.dp else 44.dp),
            )
            Text(
                text = if (!hasPermission) {
                    "Permissão de câmera necessária"
                } else {
                    "Visualização ao vivo indisponível"
                },
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
            )
            Text(
                text = if (!hasPermission) {
                    "Autorize o uso da câmera para escanear códigos SSCC e folhas de palete diretamente, ou escolha uma foto da galeria."
                } else {
                    cameraError ?: "Você ainda pode tirar uma foto pela câmera padrão do aparelho ou selecionar da galeria."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            if (!hasPermission) {
                Button(
                    onClick = onRequestPermission,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                ) {
                    Text("Permitir câmera")
                }
            } else {
                Button(
                    onClick = onOpenSystemCamera,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                ) {
                    Text("Abrir câmera do aparelho")
                }
            }
            OutlinedButton(
                onClick = onPickFromGallery,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
            ) {
                Text("Escolher foto da galeria")
            }
        }
    }
}

private fun capturePalletPhoto(
    context: Context,
    imageCapture: ImageCapture,
    onCaptured: (Bitmap) -> Unit,
    onError: (Throwable) -> Unit,
) {
    val mainExecutor = ContextCompat.getMainExecutor(context)
    val workerExecutor = Dispatchers.Default.asExecutor()
    imageCapture.takePicture(
        workerExecutor,
        object : ImageCapture.OnImageCapturedCallback() {
            override fun onCaptureSuccess(imageProxy: ImageProxy) {
                try {
                    val bitmap = imageProxyToBitmap(imageProxy)
                    if (bitmap != null) {
                        val scaled = prepareBitmapForAnalysis(bitmap)
                        if (scaled !== bitmap && !bitmap.isRecycled) {
                            bitmap.recycle()
                        }
                        mainExecutor.execute { onCaptured(scaled) }
                    } else {
                        mainExecutor.execute { onError(IllegalStateException("Imagem capturada inválida.")) }
                    }
                } finally {
                    imageProxy.close()
                }
            }

            override fun onError(exception: ImageCaptureException) {
                mainExecutor.execute { onError(exception) }
            }
        },
    )
}

private fun imageProxyToBitmap(imageProxy: ImageProxy): Bitmap? {
    val rawBitmap = if (imageProxy.format == ImageFormat.JPEG && imageProxy.planes.isNotEmpty()) {
        val buffer = imageProxy.planes[0].buffer
        val bytes = ByteArray(buffer.remaining())
        buffer.get(bytes)
        decodeSampledJpegBytes(bytes, maxDimension = 1400)
    } else {
        null
    } ?: runCatching { imageProxy.toBitmap() }.getOrElse {
        val plane = imageProxy.planes.firstOrNull() ?: return null
        val buffer = plane.buffer
        val bytes = ByteArray(buffer.remaining())
        buffer.get(bytes)
        decodeSampledJpegBytes(bytes, maxDimension = 1400)
    } ?: return null

    val rotation = imageProxy.imageInfo.rotationDegrees.toFloat()
    return rotateBitmapIfNeeded(rawBitmap, rotation)
}

private fun decodeSampledJpegBytes(bytes: ByteArray, maxDimension: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    }

    var sampleSize = 1
    while (max(bounds.outWidth / sampleSize, bounds.outHeight / sampleSize) > maxDimension) {
        sampleSize *= 2
    }
    val decodeOpts = BitmapFactory.Options().apply {
        inSampleSize = sampleSize
        inPreferredConfig = Bitmap.Config.ARGB_8888
    }
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
}
