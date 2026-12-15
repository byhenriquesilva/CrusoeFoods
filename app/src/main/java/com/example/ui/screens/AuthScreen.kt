package com.example.ui.screens

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import com.example.auth.attemptAutoSignIn
import com.example.auth.onGoogleSignInClicked
import com.example.ui.theme.BlueAccentDark
import com.example.ui.theme.Graphite400
import com.example.ui.theme.Graphite500
import com.example.ui.theme.Graphite800
import com.example.ui.theme.Graphite850
import com.example.ui.theme.Graphite900
import com.example.ui.theme.Graphite950
import com.example.ui.theme.Ice50
import com.example.ui.theme.MinimalErrorContainerDark
import com.example.ui.theme.MinimalErrorDark

private const val AUTH_PREFS = "turnolog_auth_prefs"
private const val KEY_REMEMBER_ACCESS = "remember_access"

@Composable
fun AuthScreen(
    onAuthSuccess: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val prefs = remember(context) {
        context.getSharedPreferences(AUTH_PREFS, Context.MODE_PRIVATE)
    }

    var rememberAccess by remember {
        mutableStateOf(prefs.getBoolean(KEY_REMEMBER_ACCESS, true))
    }
    var isLoading by remember { mutableStateOf(false) }
    var isAttemptingSilent by remember { mutableStateOf(rememberAccess) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var contentVisible by remember { mutableStateOf(false) }

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val buttonScale by animateFloatAsState(
        targetValue = if (isPressed) 0.98f else 1f,
        animationSpec = spring(stiffness = 600f),
        label = "login_btn_scale",
    )

    LaunchedEffect(Unit) {
        contentVisible = true
        if (rememberAccess) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = {
                    isAttemptingSilent = false
                    onAuthSuccess()
                },
                onUnauthenticated = {
                    isAttemptingSilent = false
                },
                scope = scope,
            )
        } else {
            isAttemptingSilent = false
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Graphite950)
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        val isCompactHeight = maxHeight < 600.dp
        val isNarrowWidth = maxWidth < 360.dp

        AnimatedVisibility(
            visible = contentVisible,
            enter = fadeIn() + slideInVertically(initialOffsetY = { it / 16 }),
            modifier = Modifier
                .align(Alignment.Center)
                .widthIn(max = 420.dp)
                .fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(
                        horizontal = if (isNarrowWidth) 16.dp else 24.dp,
                        vertical = if (isCompactHeight) 16.dp else 32.dp,
                    ),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(if (isCompactHeight) 16.dp else 24.dp),
            ) {
                // Minimalist custom geometric emblem + Title + Tagline
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Surface(
                        color = Graphite900,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, Graphite800),
                        modifier = Modifier.size(64.dp),
                    ) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            AlmoxarifadoEmblem(modifier = Modifier.size(34.dp))
                        }
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "Controle de Almoxarifado",
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.4).sp,
                            ),
                            color = Ice50,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = "Gestão simples. Controle completo.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = Graphite400,
                            textAlign = TextAlign.Center,
                        )
                    }
                }

                // Minimalist Dark Graphite Auth Card
                Surface(
                    color = Graphite900,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Graphite800),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.VerifiedUser,
                                contentDescription = null,
                                tint = BlueAccentDark,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = "Acesso autenticado via Conta Google",
                                style = MaterialTheme.typography.titleSmall,
                                color = Ice50,
                            )
                        }

                        Text(
                            text = "Seus registros diários, saídas, retornos e catálogo de produtos ficam protegidos na sua conta e disponíveis offline.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Graphite400,
                        )

                        HorizontalDivider(color = Graphite800, thickness = 1.dp)

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable {
                                    val next = !rememberAccess
                                    rememberAccess = next
                                    prefs.edit().putBoolean(KEY_REMEMBER_ACCESS, next).apply()
                                },
                        ) {
                            Checkbox(
                                checked = rememberAccess,
                                onCheckedChange = { checked ->
                                    rememberAccess = checked
                                    prefs.edit().putBoolean(KEY_REMEMBER_ACCESS, checked).apply()
                                },
                                colors = CheckboxDefaults.colors(
                                    checkedColor = BlueAccentDark,
                                    uncheckedColor = Graphite500,
                                    checkmarkColor = Color.White,
                                ),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Lembrar acesso automaticamente",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Ice50,
                            )
                        }

                        if (errorMessage != null) {
                            Surface(
                                color = MinimalErrorContainerDark,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, MinimalErrorDark.copy(alpha = 0.4f)),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = errorMessage.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MinimalErrorDark,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                )
                            }
                        }

                        Button(
                            onClick = {
                                errorMessage = null
                                isLoading = true
                                onGoogleSignInClicked(
                                    context = context,
                                    credentialManager = credentialManager,
                                    onAuthSuccess = {
                                        isLoading = false
                                        onAuthSuccess()
                                    },
                                    onAuthError = { msg ->
                                        isLoading = false
                                        errorMessage = msg
                                    },
                                    scope = scope,
                                    onAuthCancelled = {
                                        isLoading = false
                                    },
                                )
                            },
                            enabled = !isLoading && !isAttemptingSilent,
                            interactionSource = interactionSource,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = BlueAccentDark,
                                contentColor = Color.White,
                                disabledContainerColor = Graphite850,
                                disabledContentColor = Graphite400,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .graphicsLayer {
                                    scaleX = buttonScale
                                    scaleY = buttonScale
                                }
                                .testTag("google_sign_in_button"),
                        ) {
                            if (isLoading || isAttemptingSilent) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = Color.White,
                                    strokeWidth = 2.dp,
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = if (isAttemptingSilent) "Verificando sessão..." else "Autenticando...",
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.Lock,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = "ENTRAR COM GOOGLE",
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }
                        }
                    }
                }

                Text(
                    text = "Crusoé Foods • Operação contínua online e offline",
                    style = MaterialTheme.typography.labelSmall,
                    color = Graphite500,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun AlmoxarifadoEmblem(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = w * 0.08f)

        // Outer precision frame
        drawRoundRect(
            color = Graphite400.copy(alpha = 0.45f),
            topLeft = Offset(w * 0.08f, h * 0.08f),
            size = Size(w * 0.84f, h * 0.84f),
            cornerRadius = CornerRadius(w * 0.16f, w * 0.16f),
            style = stroke,
        )

        // Minimalist stacked pallet bars + precision grid node
        drawRoundRect(
            color = Ice50,
            topLeft = Offset(w * 0.24f, h * 0.28f),
            size = Size(w * 0.22f, h * 0.22f),
            cornerRadius = CornerRadius(w * 0.05f, w * 0.05f),
        )
        drawRoundRect(
            color = BlueAccentDark,
            topLeft = Offset(w * 0.54f, h * 0.28f),
            size = Size(w * 0.22f, h * 0.22f),
            cornerRadius = CornerRadius(w * 0.05f, w * 0.05f),
        )
        drawRoundRect(
            color = Ice50.copy(alpha = 0.88f),
            topLeft = Offset(w * 0.24f, h * 0.58f),
            size = Size(w * 0.52f, h * 0.13f),
            cornerRadius = CornerRadius(w * 0.05f, w * 0.05f),
        )
    }
}
