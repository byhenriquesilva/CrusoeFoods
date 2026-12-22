package com.example.ui.wms

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.view.Gravity
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.example.data.model.FiltroStatusVaga
import com.example.data.model.ModoDensidadeWms
import com.example.data.model.PortaPaleteEstrutura
import com.example.data.model.ResumoOcupacaoWms
import com.example.data.model.VagaPortaPalete

private fun Context?.findActivity(): Activity? {
    var current = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}

/**
 * Pure map-only full-screen landscape viewer for a pallet rack.
 * Displays ONLY the rack grid edge-to-edge with a single minimal floating exit button.
 * Tapping any address opens the slot detail sheet inside the same Dialog window.
 * Exiting always returns the activity to portrait (vertical) orientation.
 */
@Composable
fun PortaPaleteFullscreenMapDialog(
    estrutura: PortaPaleteEstrutura,
    vagas: List<VagaPortaPalete>,
    resumo: ResumoOcupacaoWms,
    filtroStatus: FiltroStatusVaga,
    modoDensidade: ModoDensidadeWms,
    selectedVagaEndereco: String?,
    pendingScrollColumnY: Int?,
    @Suppress("UNUSED_PARAMETER") previousOrientation: Int = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED,
    onFiltroStatusChange: (FiltroStatusVaga) -> Unit,
    onModoDensidadeChange: (ModoDensidadeWms) -> Unit,
    onScrollColumnConsumed: () -> Unit,
    onVagaClick: (VagaPortaPalete) -> Unit,
    onFocusColumnInDetailed: (Int) -> Unit,
    onDismiss: () -> Unit,
    overlayContent: @Composable () -> Unit = {},
    useWindowDialog: Boolean = true,
) {
    val context = LocalContext.current
    val activity = context.findActivity()
    val backgroundColor = MaterialTheme.colorScheme.background
    val backgroundArgb = backgroundColor.toArgb()

    val exitFullscreen: () -> Unit = {
        if (activity != null) {
            WindowCompat.getInsetsController(activity.window, activity.window.decorView)
                .show(WindowInsetsCompat.Type.systemBars())
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
        onDismiss()
    }

    DisposableEffect(activity) {
        if (activity != null) {
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            WindowCompat.getInsetsController(activity.window, activity.window.decorView).apply {
                systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                hide(WindowInsetsCompat.Type.systemBars())
            }
        }
        onDispose {
            if (activity != null && !activity.isChangingConfigurations) {
                WindowCompat.getInsetsController(activity.window, activity.window.decorView)
                    .show(WindowInsetsCompat.Type.systemBars())
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            }
        }
    }

    val content: @Composable () -> Unit = {
        BackHandler(onBack = exitFullscreen)

        Surface(
            color = backgroundColor,
            modifier = Modifier
                .fillMaxSize()
                .testTag("wms_fullscreen_map_root"),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing),
            ) {
                // Only the rack map fills the landscape screen
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                ) {
                    PortaPaleteElevationGrid(
                        estrutura = estrutura,
                        vagas = vagas,
                        filtroStatus = filtroStatus,
                        modoDensidade = modoDensidade,
                        selectedVagaEndereco = selectedVagaEndereco,
                        pendingScrollColumnY = pendingScrollColumnY,
                        onScrollColumnConsumed = onScrollColumnConsumed,
                        onVagaClick = onVagaClick,
                        onFocusColumnInDetailed = onFocusColumnInDetailed,
                        isFullscreen = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                // Minimal floating exit button in the top-end corner
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.8f)),
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp),
                ) {
                    IconButton(
                        onClick = exitFullscreen,
                        modifier = Modifier.testTag("wms_fullscreen_close_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.FullscreenExit,
                            contentDescription = "Sair da tela cheia",
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }

                // Slot detail bottom sheet floats cleanly on top of the fullscreen map
                overlayContent()
            }
        }
    }

    if (useWindowDialog) {
        Dialog(
            onDismissRequest = exitFullscreen,
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
                dismissOnBackPress = false,
                dismissOnClickOutside = false,
            ),
        ) {
            val dialogView = LocalView.current
            val dialogWindow = (dialogView.parent as? DialogWindowProvider)?.window
            SideEffect {
                if (dialogWindow != null) {
                    WindowCompat.setDecorFitsSystemWindows(dialogWindow, false)
                    dialogWindow.setBackgroundDrawable(ColorDrawable(backgroundArgb))
                    dialogWindow.decorView.setBackgroundColor(backgroundArgb)
                    dialogWindow.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
                    dialogWindow.addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN)
                    dialogWindow.setGravity(Gravity.FILL)
                    dialogWindow.setLayout(
                        WindowManager.LayoutParams.MATCH_PARENT,
                        WindowManager.LayoutParams.MATCH_PARENT,
                    )
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        dialogWindow.isStatusBarContrastEnforced = false
                        dialogWindow.isNavigationBarContrastEnforced = false
                    }
                    dialogWindow.attributes = dialogWindow.attributes.apply {
                        layoutInDisplayCutoutMode =
                            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                    }
                    WindowCompat.getInsetsController(dialogWindow, dialogView).apply {
                        systemBarsBehavior =
                            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                        hide(WindowInsetsCompat.Type.systemBars())
                    }
                }
            }
            DisposableEffect(dialogWindow) {
                onDispose {
                    if (dialogWindow != null) {
                        WindowCompat.getInsetsController(dialogWindow, dialogView)
                            .show(WindowInsetsCompat.Type.systemBars())
                    }
                }
            }
            content()
        }
    } else {
        content()
    }
}
