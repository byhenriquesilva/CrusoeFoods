package com.example

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import com.crusoefoods.R
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.auth.authStateFlow
import com.example.auth.configureAppCheck
import com.example.auth.signOut
import com.example.data.repository.PortaPaleteRepository
import com.example.data.repository.TurnoLogRepository
import com.example.data.sync.isDeviceOnline
import com.example.data.sync.observeNetworkOnline
import com.example.data.update.AndroidApkDownloader
import com.example.ui.components.AdaptiveMainNavigationShell
import com.example.ui.components.AppNavTab
import com.example.ui.components.SmoothTabTransitionHost
import com.example.data.model.EstadoAcessoConta
import com.example.data.model.ModuloWms
import com.example.ui.screens.AccessGateScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CaixasScreen
import com.example.ui.screens.ContasConectadasScreen
import com.example.ui.screens.CriarRegistroScreen
import com.example.ui.screens.DevRecoveryScreen
import com.example.ui.screens.EmConstrucaoScreen
import com.example.ui.screens.ProdutosCatalogoScreen
import com.example.ui.screens.RegistroDetalheScreen
import com.example.ui.screens.RegistrosListScreen
import com.example.ui.screens.RuaDetalheScreen
import com.example.ui.theme.TurnoLogTheme
import com.example.ui.viewmodel.RotulosWmsViewModel
import com.example.ui.viewmodel.TurnoLogViewModel
import com.example.ui.wms.RotulosWmsScreen
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.firestoreSettings
import com.google.firebase.firestore.persistentCacheSettings

private const val ROUTE_REGISTROS = "registros"
private const val ROUTE_CRIAR_REGISTRO = "criar_registro"
private const val ROUTE_REGISTRO_DETALHE = "registro_detalhe/{ownerUserId}/{registroId}"
private const val ROUTE_RUA_DETALHE = "rua_detalhe/{ruaId}"
private const val ROUTE_PRODUTOS = "produtos"
private const val ROUTE_CONTAS_CONECTADAS = "contas_conectadas"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        setContent {
            TurnoLogTheme {
                AppNavigation()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (!intent.getStringExtra("FIREBASE_APPCHECK_DEBUG_TOKEN").isNullOrBlank()) {
            configureAppCheck(this, intent)
        }
    }
}

@Composable
fun AppNavigation(auth: FirebaseAuth = Firebase.auth) {
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        AuthScreen(onAuthSuccess = {})
    } else {
        key(user.uid) {
            AuthenticatedApp(
                currentUserId = user.uid,
                userName = user.displayName,
                userEmail = user.email,
            )
        }
    }
}

@Composable
private fun AuthenticatedApp(
    currentUserId: String,
    userName: String?,
    userEmail: String?,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: TurnoLogViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId).apply {
                    runCatching {
                        firestoreSettings = firestoreSettings {
                            setLocalCacheSettings(
                                persistentCacheSettings {
                                    setSizeBytes(FirebaseFirestoreSettings.CACHE_SIZE_UNLIMITED)
                                }
                            )
                        }
                    }
                }
                val prefs = app.getSharedPreferences("turnolog_ui_prefs", Context.MODE_PRIVATE)
                TurnoLogViewModel(
                    repository = TurnoLogRepository(
                        db = db,
                        auth = Firebase.auth,
                        isOnlineProvider = { isDeviceOnline(app) },
                    ),
                    currentUserId = currentUserId,
                    prefs = prefs,
                    isOnlineFlow = observeNetworkOnline(app),
                    currentUserEmail = userEmail,
                    apkDownloader = AndroidApkDownloader(app.cacheDir),
                )
            }
        },
    )

    val estadoAcesso by viewModel.estadoAcessoConta.collectAsStateWithLifecycle()
    val isAccessActionInProgress by viewModel.isAccessActionInProgress.collectAsStateWithLifecycle()
    val actionError by viewModel.actionError.collectAsStateWithLifecycle()

    if (estadoAcesso != EstadoAcessoConta.AUTORIZADO) {
        AccessGateScreen(
            estado = estadoAcesso,
            userName = userName,
            userEmail = userEmail,
            isActionInProgress = isAccessActionInProgress,
            errorMessage = actionError,
            onVerificarClick = { viewModel.verificarAutorizacaoConta() },
            onSolicitarNovamenteClick = { viewModel.solicitarAcessoNovamente() },
            onSignOutClick = {
                signOut(credentialManager = credentialManager, scope = scope)
            },
        )
        return
    }

    val wmsViewModel: RotulosWmsViewModel = viewModel(
        key = "wms_${currentUserId}",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                RotulosWmsViewModel(
                    repository = PortaPaleteRepository(
                        db = db,
                        auth = Firebase.auth,
                        isOnlineProvider = { isDeviceOnline(app) },
                        modulo = ModuloWms.ROTULOS,
                    ),
                )
            }
        },
    )
    val insumosWmsViewModel: RotulosWmsViewModel = viewModel(
        key = "wms_insumos_${currentUserId}",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                RotulosWmsViewModel(
                    repository = PortaPaleteRepository(
                        db = db,
                        auth = Firebase.auth,
                        isOnlineProvider = { isDeviceOnline(app) },
                        modulo = ModuloWms.INSUMOS,
                    ),
                )
            }
        },
    )
    val catalogoProdutos by viewModel.produtosCatalogo.collectAsStateWithLifecycle()
    val categoriasDisponiveis by viewModel.categoriasDisponiveis.collectAsStateWithLifecycle()
    val canManageStructures by viewModel.canManageOtherAccounts.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val pendingSyncCount by viewModel.pendingSyncCount.collectAsStateWithLifecycle()
    val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()

    val navController = rememberNavController()
    var selectedTab by rememberSaveable { mutableStateOf(AppNavTab.REGISTROS) }
    var isWmsFullscreenMapOpen by rememberSaveable { mutableStateOf(false) }

    NavHost(
        navController = navController,
        startDestination = ROUTE_REGISTROS,
    ) {
        composable(ROUTE_REGISTROS) {
            BackHandler(enabled = selectedTab != AppNavTab.REGISTROS) {
                selectedTab = AppNavTab.REGISTROS
            }

            val effectiveSelectedTab = if (selectedTab == AppNavTab.DEV && !viewModel.isDev) {
                AppNavTab.REGISTROS
            } else {
                selectedTab
            }

            AdaptiveMainNavigationShell(
                selectedTab = effectiveSelectedTab,
                onSelectTab = { tab ->
                    if (tab != AppNavTab.DEV || viewModel.isDev) {
                        if (tab != selectedTab) {
                            isWmsFullscreenMapOpen = false
                        }
                        selectedTab = tab
                    }
                },
                showDevTab = viewModel.isDev,
                hideNavigationChrome = isWmsFullscreenMapOpen,
            ) { useNavigationRail, bottomOverlayPadding ->
                SmoothTabTransitionHost(
                    selectedTab = effectiveSelectedTab,
                    registrosContent = {
                        RegistrosListScreen(
                            viewModel = viewModel,
                            userEmail = userEmail,
                            onNovoRegistroClick = {
                                navController.navigate(ROUTE_CRIAR_REGISTRO)
                            },
                            onAbrirRegistroClick = { ownerUserId, registroId ->
                                val resolvedOwner = ownerUserId.ifBlank { currentUserId }
                                navController.navigate("registro_detalhe/$resolvedOwner/$registroId")
                            },
                            onAbrirProdutosClick = {
                                navController.navigate(ROUTE_PRODUTOS)
                            },
                            onAbrirContasClick = {
                                navController.navigate(ROUTE_CONTAS_CONECTADAS)
                            },
                            onSignOutClick = {
                                signOut(credentialManager = credentialManager, scope = scope)
                            },
                            bottomOverlayPadding = bottomOverlayPadding,
                            excludeBottomWindowInsetsForFloatingBar = !useNavigationRail,
                        )
                    },
                    caixasContent = {
                        CaixasScreen(
                            viewModel = viewModel,
                            onAbrirRuaClick = { ruaId ->
                                navController.navigate("rua_detalhe/$ruaId")
                            },
                            bottomOverlayPadding = bottomOverlayPadding,
                            excludeBottomWindowInsetsForFloatingBar = !useNavigationRail,
                        )
                    },
                    rotulosContent = {
                        RotulosWmsScreen(
                            wmsViewModel = wmsViewModel,
                            catalogoProdutos = catalogoProdutos,
                            categorias = categoriasDisponiveis,
                            modulo = ModuloWms.ROTULOS,
                            canManageStructures = canManageStructures,
                            isOnline = isOnline,
                            pendingSyncCount = pendingSyncCount,
                            isSyncing = isSyncing,
                            bottomOverlayPadding = bottomOverlayPadding,
                            excludeBottomWindowInsetsForFloatingBar = !useNavigationRail,
                            onFullscreenMapChanged = { isWmsFullscreenMapOpen = it },
                        )
                    },
                    insumosContent = {
                        RotulosWmsScreen(
                            wmsViewModel = insumosWmsViewModel,
                            catalogoProdutos = catalogoProdutos,
                            categorias = categoriasDisponiveis,
                            modulo = ModuloWms.INSUMOS,
                            canManageStructures = canManageStructures,
                            isOnline = isOnline,
                            pendingSyncCount = pendingSyncCount,
                            isSyncing = isSyncing,
                            bottomOverlayPadding = bottomOverlayPadding,
                            excludeBottomWindowInsetsForFloatingBar = !useNavigationRail,
                            onFullscreenMapChanged = { isWmsFullscreenMapOpen = it },
                        )
                    },
                    devContent = if (viewModel.isDev) {
                        {
                            DevRecoveryScreen(
                                viewModel = viewModel,
                                bottomOverlayPadding = bottomOverlayPadding,
                                excludeBottomWindowInsetsForFloatingBar = !useNavigationRail,
                            )
                        }
                    } else {
                        null
                    },
                    placeholderContent = { activeTab ->
                        EmConstrucaoScreen(
                            tab = activeTab,
                            bottomOverlayPadding = bottomOverlayPadding,
                            excludeBottomWindowInsets = !useNavigationRail,
                        )
                    },
                )
            }
        }

        composable(ROUTE_CONTAS_CONECTADAS) {
            ContasConectadasScreen(
                viewModel = viewModel,
                onNavigateBack = {
                    navController.popBackStack()
                },
            )
        }

        composable(ROUTE_PRODUTOS) {
            ProdutosCatalogoScreen(
                viewModel = viewModel,
                onNavigateBack = {
                    navController.popBackStack()
                },
            )
        }

        composable(ROUTE_CRIAR_REGISTRO) {
            CriarRegistroScreen(
                viewModel = viewModel,
                onNavigateBack = {
                    navController.popBackStack()
                },
                onRegistroCriado = { newRegistroId ->
                    navController.navigate("registro_detalhe/$currentUserId/$newRegistroId") {
                        popUpTo(ROUTE_CRIAR_REGISTRO) { inclusive = true }
                    }
                },
            )
        }

        composable(
            route = ROUTE_REGISTRO_DETALHE,
            arguments = listOf(
                navArgument("ownerUserId") { type = NavType.StringType },
                navArgument("registroId") { type = NavType.StringType },
            ),
        ) { backStackEntry ->
            val ownerUserId = backStackEntry.arguments?.getString("ownerUserId").orEmpty()
            val registroId = backStackEntry.arguments?.getString("registroId").orEmpty()
            RegistroDetalheScreen(
                registroId = registroId,
                ownerUserId = ownerUserId,
                viewModel = viewModel,
                onNavigateBack = {
                    navController.popBackStack()
                },
            )
        }

        composable(
            route = ROUTE_RUA_DETALHE,
            arguments = listOf(
                navArgument("ruaId") { type = NavType.StringType },
            ),
        ) { backStackEntry ->
            val ruaId = backStackEntry.arguments?.getString("ruaId").orEmpty()
            RuaDetalheScreen(
                ruaId = ruaId,
                viewModel = viewModel,
                onNavigateBack = {
                    navController.popBackStack()
                },
            )
        }
    }
}
