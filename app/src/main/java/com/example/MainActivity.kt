package com.example

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import com.crusoefoods.R
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import com.example.data.repository.TurnoLogRepository
import com.example.data.sync.isDeviceOnline
import com.example.data.sync.observeNetworkOnline
import com.example.data.update.AndroidApkDownloader
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ContasConectadasScreen
import com.example.ui.screens.CriarRegistroScreen
import com.example.ui.screens.ProdutosCatalogoScreen
import com.example.ui.screens.RegistroDetalheScreen
import com.example.ui.screens.RegistrosListScreen
import com.example.ui.theme.TurnoLogTheme
import com.example.ui.viewmodel.TurnoLogViewModel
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
                userEmail = user.email,
            )
        }
    }
}

@Composable
private fun AuthenticatedApp(
    currentUserId: String,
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

    val navController = rememberNavController()

    NavHost(
        navController = navController,
        startDestination = ROUTE_REGISTROS,
    ) {
        composable(ROUTE_REGISTROS) {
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
            )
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
    }
}
