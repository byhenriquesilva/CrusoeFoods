package com.example.ui.components

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageFormat
import android.net.Uri
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.outlined.PhotoLibrary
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.model.TipoMovimentacao
import com.example.data.scanner.decodeBitmapSafelyFromUri
import com.example.data.scanner.prepareBitmapForAnalysis
import com.example.data.scanner.rotateBitmapIfNeeded
import com.example.ui.theme.LocalSemanticColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.max

private const val TAG = "PalletScannerDialog"
private const val INSTANT_PREVIEW_FALLBACK_DELAY_MS = 900L

@Composable
fun PalletScannerDialog(
    selectedTab: TipoMovimentacao,
    onSelectTab: (TipoMovimentacao) -> Unit,
    isScanning: Boolean,
    scanError: String?,
    onClearError: () -> Unit,
    onBitmapCaptured: (Bitmap) -> Unit,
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
    var permissionRequestedOnce by remember { mutableStateOf(false) }
    var flashEnabled by remember { mutableStateOf(false) }
    var cameraAvailable by remember { mutableStateOf(true) }
    var cameraInitError by remember { mutableStateOf<String?>(null) }
    var capturedPreviewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isCapturingPhoto by remember { mutableStateOf(false) }
    var pendingCaptureFile by remember { mutableStateOf<File?>(null) }
    var cameraControlRef by remember { mutableStateOf<Camera?>(null) }
    var imageCaptureRef by remember { mutableStateOf<ImageCapture?>(null) }
    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }
    val shutterFlashAlpha = remember { Animatable(0f) }
    val isBusy = isCapturingPhoto || isScanning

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

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri: Uri? ->
        if (uri != null) {
            onClearError()
            isCapturingPhoto = true
            scope.launch {
                try {
                    val decoded = withContext(Dispatchers.IO) {
                        decodeBitmapSafelyFromUri(context, uri)
                    }
                    if (decoded != null) {
                        capturedPreviewBitmap = decoded
                        onBitmapCaptured(decoded)
                    }
                } finally {
                    isCapturingPhoto = false
                }
            }
        }
    }

    val systemCameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture(),
    ) { success ->
        val file = pendingCaptureFile
        if (success && file != null && file.exists()) {
            onClearError()
            isCapturingPhoto = true
            scope.launch {
                try {
                    val uri = Uri.fromFile(file)
                    val decoded = withContext(Dispatchers.IO) {
                        decodeBitmapSafelyFromUri(context, uri)
                    }
                    file.delete()
                    if (decoded != null) {
                        capturedPreviewBitmap = decoded
                        onBitmapCaptured(decoded)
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
        }
    }

    Dialog(
        onDismissRequest = {
            if (!isBusy) onDismiss()
        },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = !isBusy,
            dismissOnClickOutside = false,
        ),
    ) {
        BackHandler(enabled = !isBusy) {
            onDismiss()
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF0B1018))
                .testTag("pallet_scanner_dialog"),
        ) {
            // Camera preview OR captured preview OR permission fallback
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
                ScannerViewfinderOverlay(accentColor = accentColor)
            } else {
                PermissionOrFallbackCard(
                    hasPermission = hasCameraPermission,
                    cameraError = cameraInitError,
                    onRequestPermission = {
                        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                    },
                    onPickFromGallery = {
                        galleryLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onOpenSystemCamera = { launchSystemCamera() },
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp),
                )
            }

            // Top bar overlay
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(Color.Black.copy(alpha = 0.58f))
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    IconButton(
                        onClick = { if (!isBusy) onDismiss() },
                        enabled = !isBusy,
                        modifier = Modifier.testTag("fechar_scanner_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Fechar scanner",
                            tint = Color.White,
                        )
                    }

                    Text(
                        text = "Escanear Folha de Palete",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = Color.White,
                    )

                    if (hasCameraPermission && cameraAvailable && cameraControlRef?.cameraInfo?.hasFlashUnit() == true) {
                        IconButton(
                            onClick = {
                                flashEnabled = !flashEnabled
                                cameraControlRef?.cameraControl?.enableTorch(flashEnabled)
                            },
                            enabled = !isBusy,
                            modifier = Modifier.testTag("scanner_flash_button"),
                        ) {
                            Icon(
                                imageVector = if (flashEnabled) Icons.Filled.FlashOn else Icons.Filled.FlashOff,
                                contentDescription = if (flashEnabled) "Desligar flash" else "Ligar flash",
                                tint = if (flashEnabled) Color(0xFFFACC15) else Color.White,
                            )
                        }
                    } else {
                        Spacer(modifier = Modifier.size(48.dp))
                    }
                }

                // Quick tab switch so user knows if pallet will be saved as Saída or Retorno
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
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
                                .padding(horizontal = 4.dp)
                                .testTag("scanner_tipo_${tipo.code}"),
                        )
                    }
                }
            }

            // Bottom action bar & error feedback
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .background(Color.Black.copy(alpha = 0.68f))
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (scanError != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("scanner_error_banner"),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = scanError,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                            OutlinedButton(
                                onClick = {
                                    capturedPreviewBitmap = null
                                    onClearError()
                                },
                                modifier = Modifier.align(Alignment.End),
                            ) {
                                Text("Tentar novamente")
                            }
                        }
                    }
                }

                if (!isBusy) {
                    Text(
                        text = "Enquadre toda a tabela e o código de barras com boa iluminação",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.85f),
                        textAlign = TextAlign.Center,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    // Pick from gallery (Play Policy zero-permission Photo Picker)
                    OutlinedButton(
                        onClick = {
                            galleryLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        enabled = !isBusy,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.45f)),
                        modifier = Modifier.testTag("scanner_galeria_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PhotoLibrary,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Galeria")
                    }

                    // Primary capture shutter button
                    Button(
                        onClick = {
                            if (isBusy) return@Button
                            val capture = imageCaptureRef
                            if (hasCameraPermission && cameraAvailable && capture != null) {
                                onClearError()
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
                                    shutterFlashAlpha.animateTo(0f, animationSpec = tween(durationMillis = 180))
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
                                        onBitmapCaptured(scaled)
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
                                            onBitmapCaptured(bmp)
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
                                                onBitmapCaptured(scaled)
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
                        },
                        enabled = !isBusy,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accentColor,
                            contentColor = Color.White,
                        ),
                        modifier = Modifier
                            .size(72.dp)
                            .testTag("capturar_folha_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DocumentScanner,
                            contentDescription = "Capturar folha de palete",
                            modifier = Modifier.size(30.dp),
                        )
                    }

                    // System camera fallback button
                    OutlinedButton(
                        onClick = { launchSystemCamera() },
                        enabled = !isBusy,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.45f)),
                        modifier = Modifier.testTag("scanner_camera_sistema_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CameraAlt,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Câmera")
                    }
                }
            }

            // Instant shutter flash feedback
            if (shutterFlashAlpha.value > 0.01f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.White.copy(alpha = shutterFlashAlpha.value)),
                )
            }

            // Immediate confirmation & processing loading overlay (shown at 0ms on tap)
            if (isBusy) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.56f))
                        .testTag("scanner_analisando_overlay"),
                    contentAlignment = Alignment.Center,
                ) {
                    ScannerLaserSweepOverlay(accentColor = accentColor)
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(16.dp),
                        tonalElevation = 6.dp,
                        modifier = Modifier.padding(24.dp),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 28.dp, vertical = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            CircularProgressIndicator(color = accentColor)
                            Text(
                                text = if (isCapturingPhoto && !isScanning) {
                                    "Foto capturada! Lendo folha..."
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

@Composable
private fun CameraXPreviewLayer(
    flashEnabled: Boolean,
    onCameraReady: (Camera, ImageCapture, PreviewView) -> Unit,
    onCameraError: (String) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }

    DisposableEffect(lifecycleOwner) {
        val providerFuture = ProcessCameraProvider.getInstance(context)
        val mainExecutor = ContextCompat.getMainExecutor(context)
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
        }
    }

    AndroidView(
        factory = { previewView },
        modifier = Modifier.fillMaxSize(),
    )
}

@Composable
private fun ScannerViewfinderOverlay(accentColor: Color) {
    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen },
    ) {
        val boxWidth = size.width * 0.86f
        val boxHeight = size.height * 0.48f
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
    modifier: Modifier = Modifier,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(16.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.DocumentScanner,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(44.dp),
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
                    "Autorize o uso da câmera para escanear folhas de palete diretamente, ou escolha uma foto já salva na galeria."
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
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Permitir câmera")
                }
            } else {
                Button(
                    onClick = onOpenSystemCamera,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Abrir câmera do aparelho")
                }
            }
            OutlinedButton(
                onClick = onPickFromGallery,
                modifier = Modifier.fillMaxWidth(),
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
