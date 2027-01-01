package com.example

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.chess.ChessFirestoreRepository
import com.example.chess.ChessScreen
import com.example.chess.ChessViewModel
import com.example.dama.DamaFirestoreRepository
import com.example.dama.DamaScreen
import com.example.dama.DamaViewModel
import com.example.data.FirestoreRepository
import com.example.data.UserPreferencesRepository
import com.example.data.attemptAutoSignIn
import com.example.ui.KoridorScreen
import com.example.ui.KoridorViewModel
import com.example.ui.screens.ChessGameScreen
import com.example.ui.screens.ChessHomeScreen
import com.example.ui.screens.ChessLobbyScreen
import com.example.ui.screens.DamaGameScreen
import com.example.ui.screens.DamaHomeScreen
import com.example.ui.screens.DamaLobbyScreen
import com.example.ui.screens.GameScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LobbyScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.WorldGameHubScreen
import com.example.ui.theme.KoridorTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth

private enum class ActiveSection {
    HUB,
    KORIDOR,
    CHESS,
    DAMA,
    SETTINGS
}

private data class IncomingInvite(
    val game: String, // "koridor", "chess", or "dama"
    val roomCode: String
)

class MainActivity : ComponentActivity() {
    private var incomingInvite by mutableStateOf<IncomingInvite?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        incomingInvite = extractInviteFromIntent(intent)
        setContent {
            WorldGameRootApp(
                incomingInvite = incomingInvite,
                onConsumeInvite = { incomingInvite = null }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractInviteFromIntent(intent)?.let { invite ->
            incomingInvite = invite
        }
    }
}

private fun extractInviteFromIntent(intent: Intent?): IncomingInvite? {
    val uri: Uri = intent?.data ?: return null
    val gameParam = uri.getQueryParameter("game")?.lowercase()
    val game = when (gameParam) {
        "chess", "satranc" -> "chess"
        "dama", "checkers" -> "dama"
        else -> "koridor"
    }

    val queryRoom = uri.getQueryParameter("room")
    if (!queryRoom.isNullOrBlank()) {
        val code = queryRoom.trim().uppercase().filter { it.isLetterOrDigit() }.take(10)
        if (code.length >= 4) return IncomingInvite(game, code)
    }
    val segments = uri.pathSegments.orEmpty()
    val candidate = when {
        uri.scheme.equals("koridor", ignoreCase = true) && segments.isNotEmpty() -> segments.first()
        segments.size >= 2 && (segments[0].equals("room", ignoreCase = true) || segments[0].equals("game", ignoreCase = true)) -> segments[1]
        segments.size == 1 -> segments[0]
        else -> null
    }
    val clean = candidate?.trim()?.uppercase()?.filter { it.isLetterOrDigit() }?.take(10)
    return if (!clean.isNullOrBlank() && clean.length >= 4) IncomingInvite(game, clean) else null
}

@Composable
private fun WorldGameRootApp(
    incomingInvite: IncomingInvite?,
    onConsumeInvite: () -> Unit
) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    var activeSection by remember { mutableStateOf(ActiveSection.HUB) }
    var settingsReturnSection by remember { mutableStateOf(ActiveSection.HUB) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    LaunchedEffect(Unit) {
        attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = { currentUser = Firebase.auth.currentUser },
            onUnauthenticated = {},
            scope = scope
        )
    }

    val koridorVm: KoridorViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                KoridorViewModel(
                    prefsRepo = UserPreferencesRepository(appContext),
                    firestoreRepo = FirestoreRepository(appContext)
                )
            }
        }
    )

    val chessVm: ChessViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                ChessViewModel(
                    prefsRepo = UserPreferencesRepository(appContext),
                    chessRepo = ChessFirestoreRepository(appContext),
                    userProfileRepo = FirestoreRepository(appContext)
                )
            }
        }
    )

    val damaVm: DamaViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                DamaViewModel(
                    prefsRepo = UserPreferencesRepository(appContext),
                    damaRepo = DamaFirestoreRepository(appContext),
                    userProfileRepo = FirestoreRepository(appContext)
                )
            }
        }
    )

    LaunchedEffect(currentUser?.uid) {
        koridorVm.onAuthStateChanged(currentUser?.uid, currentUser?.email)
        chessVm.onAuthStateChanged(currentUser?.uid, currentUser?.email)
        damaVm.onAuthStateChanged(currentUser?.uid, currentUser?.email)
    }

    LaunchedEffect(incomingInvite) {
        val invite = incomingInvite ?: return@LaunchedEffect
        when (invite.game) {
            "chess" -> {
                activeSection = ActiveSection.CHESS
                chessVm.handleIncomingInviteLink(invite.roomCode)
            }
            "dama" -> {
                activeSection = ActiveSection.DAMA
                damaVm.handleIncomingInviteLink(invite.roomCode)
            }
            else -> {
                activeSection = ActiveSection.KORIDOR
                koridorVm.handleIncomingInviteLink(invite.roomCode)
            }
        }
        onConsumeInvite()
    }

    val koridorUi by koridorVm.uiState.collectAsStateWithLifecycle()
    val chessUi by chessVm.uiState.collectAsStateWithLifecycle()
    val damaUi by damaVm.uiState.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(koridorUi.errorMessage, koridorUi.infoMessage) {
        val msg = koridorUi.errorMessage ?: koridorUi.infoMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            koridorVm.clearMessages()
        }
    }

    LaunchedEffect(chessUi.errorMessage, chessUi.infoMessage) {
        val msg = chessUi.errorMessage ?: chessUi.infoMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            chessVm.clearMessages()
        }
    }

    LaunchedEffect(damaUi.errorMessage, damaUi.infoMessage) {
        val msg = damaUi.errorMessage ?: damaUi.infoMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            damaVm.clearMessages()
        }
    }

    // Single clean theme source of truth controlled exclusively from Settings
    KoridorTheme(boardTheme = koridorUi.prefs.selectedTheme) {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = innerPadding.calculateBottomPadding())
            ) {
                when (activeSection) {
                    ActiveSection.HUB -> WorldGameHubScreen(
                        displayName = koridorUi.prefs.displayName,
                        is3dBoardEnabled = koridorUi.prefs.is3dBoardEnabled,
                        onUpdateDisplayName = koridorVm::updateDisplayName,
                        onOpenKoridor = {
                            koridorVm.navigateTo(KoridorScreen.HOME)
                            activeSection = ActiveSection.KORIDOR
                        },
                        onOpenChess = {
                            chessVm.navigateTo(ChessScreen.HOME)
                            activeSection = ActiveSection.CHESS
                        },
                        onOpenDama = {
                            damaVm.navigateTo(DamaScreen.HOME)
                            activeSection = ActiveSection.DAMA
                        },
                        onOpenSettings = {
                            settingsReturnSection = ActiveSection.HUB
                            activeSection = ActiveSection.SETTINGS
                        }
                    )

                    ActiveSection.SETTINGS -> SettingsScreen(
                        uiState = koridorUi,
                        onBack = { activeSection = settingsReturnSection },
                        onSaveDisplayName = koridorVm::updateDisplayName,
                        onSelectTheme = koridorVm::updateBoardTheme,
                        onToggle3dBoard = koridorVm::updateIs3dBoardEnabled,
                        onSaveHostedWebUrl = koridorVm::updateHostedWebBaseUrl,
                        onAuthSuccess = {
                            currentUser = Firebase.auth.currentUser
                            koridorVm.showInfo("Google hesabınla giriş yapıldı.")
                        },
                        onAuthError = koridorVm::showError,
                        onSignedOut = {
                            currentUser = null
                            koridorVm.showInfo("Google oturumu kapatıldı.")
                        }
                    )

                    ActiveSection.KORIDOR -> when (koridorUi.currentScreen) {
                        KoridorScreen.HOME, KoridorScreen.ONLINE_SETUP, KoridorScreen.SETTINGS -> HomeScreen(
                            uiState = koridorUi,
                            initialOnlineTab = koridorUi.currentScreen == KoridorScreen.ONLINE_SETUP,
                            onBackToHub = { activeSection = ActiveSection.HUB },
                            onSelectTimeControl = koridorVm::setTimeControl,
                            onSelectBotDifficulty = koridorVm::setBotDifficulty,
                            onStartBotGame = koridorVm::startBotGame,
                            onCreateOnlineRoom = koridorVm::createOnlineRoom,
                            onJoinCloudRoom = koridorVm::joinCloudRoomByCode,
                            onAuthSuccess = {
                                currentUser = Firebase.auth.currentUser
                                koridorVm.showInfo("Google hesabınla giriş yapıldı.")
                            },
                            onAuthError = koridorVm::showError,
                            onOpenSettings = {
                                settingsReturnSection = ActiveSection.KORIDOR
                                activeSection = ActiveSection.SETTINGS
                            }
                        )

                        KoridorScreen.LOBBY -> LobbyScreen(
                            uiState = koridorUi,
                            onBack = koridorVm::navigateBack,
                            onToggleReady = koridorVm::toggleReady,
                            onShareWhatsApp = {
                                shareToWhatsAppOrChooser(context, koridorVm.buildWhatsAppInviteText())
                            },
                            onCopyLink = {
                                val directUrl = koridorUi.gameState.shareUrl.ifBlank {
                                    koridorVm.buildCloudShareUrl(koridorUi.gameState.roomCode)
                                }
                                val toCopy = directUrl.ifBlank { koridorUi.gameState.roomCode }
                                copyTextToClipboard(context, toCopy)
                                koridorVm.showInfo(
                                    if (directUrl.isNotBlank()) "Direkt davet linki panoya kopyalandı!"
                                    else "Oda kodu (${koridorUi.gameState.roomCode}) panoya kopyalandı!"
                                )
                            }
                        )

                        KoridorScreen.GAME -> GameScreen(
                            uiState = koridorUi,
                            onLeaveGame = koridorVm::leaveCurrentSession,
                            onCellTap = koridorVm::onCellTapped,
                            onWallIntersectionTap = koridorVm::onWallIntersectionTapped,
                            onWallSlidePreview = { r, c -> koridorVm.previewWallAt(r, c) },
                            onSelectInputMode = koridorVm::setInputMode,
                            onRotateWall = koridorVm::rotatePendingWall,
                            onConfirmWall = koridorVm::confirmPendingWall,
                            onCancelWall = koridorVm::cancelPendingWall,
                            onSendEmoji = koridorVm::sendQuickReaction,
                            onRequestRematch = koridorVm::requestRematch,
                            onResign = koridorVm::resignMatch,
                            onShareSpectatorLink = {
                                shareToWhatsAppOrChooser(context, koridorVm.buildWhatsAppInviteText())
                            }
                        )
                    }

                    ActiveSection.CHESS -> when (chessUi.currentScreen) {
                        ChessScreen.HOME, ChessScreen.ONLINE_SETUP -> ChessHomeScreen(
                            uiState = chessUi,
                            initialOnlineTab = chessUi.currentScreen == ChessScreen.ONLINE_SETUP,
                            onBackToHub = { activeSection = ActiveSection.HUB },
                            onSelectTimeControl = chessVm::setTimeControl,
                            onSelectBotDifficulty = chessVm::setBotDifficulty,
                            onStartBotGame = chessVm::startBotGame,
                            onCreateOnlineRoom = chessVm::createOnlineRoom,
                            onJoinCloudRoom = chessVm::joinCloudRoomByCode,
                            onAuthSuccess = {
                                currentUser = Firebase.auth.currentUser
                                chessVm.showInfo("Google hesabınla giriş yapıldı.")
                            },
                            onAuthError = chessVm::showError,
                            onOpenSettings = {
                                settingsReturnSection = ActiveSection.CHESS
                                activeSection = ActiveSection.SETTINGS
                            }
                        )

                        ChessScreen.LOBBY -> ChessLobbyScreen(
                            uiState = chessUi,
                            onBack = chessVm::navigateBack,
                            onToggleReady = chessVm::toggleReady,
                            onShareWhatsApp = {
                                shareToWhatsAppOrChooser(context, chessVm.buildWhatsAppInviteText())
                            },
                            onCopyLink = {
                                val directUrl = chessUi.gameState.shareUrl.ifBlank {
                                    chessVm.buildCloudShareUrl(chessUi.gameState.roomCode)
                                }
                                val toCopy = directUrl.ifBlank { chessUi.gameState.roomCode }
                                copyTextToClipboard(context, toCopy)
                                chessVm.showInfo(
                                    if (directUrl.isNotBlank()) "Satranç davet linki panoya kopyalandı!"
                                    else "Oda kodu (${chessUi.gameState.roomCode}) panoya kopyalandı!"
                                )
                            }
                        )

                        ChessScreen.GAME -> ChessGameScreen(
                            uiState = chessUi,
                            onLeaveGame = chessVm::leaveCurrentSession,
                            onSquareTap = chessVm::onSquareTapped,
                            onPieceDragStart = chessVm::onPieceDragStart,
                            onPieceDragDrop = chessVm::onPieceDragDrop,
                            onConfirmPromotion = chessVm::confirmPromotion,
                            onCancelPromotion = chessVm::cancelPromotion,
                            onSendEmoji = chessVm::sendQuickReaction,
                            onRequestRematch = chessVm::requestRematch,
                            onResign = chessVm::resignMatch,
                            onShareSpectatorLink = {
                                shareToWhatsAppOrChooser(context, chessVm.buildWhatsAppInviteText())
                            }
                        )
                    }

                    ActiveSection.DAMA -> when (damaUi.currentScreen) {
                        DamaScreen.HOME, DamaScreen.ONLINE_SETUP -> DamaHomeScreen(
                            uiState = damaUi,
                            initialOnlineTab = damaUi.currentScreen == DamaScreen.ONLINE_SETUP,
                            onBackToHub = { activeSection = ActiveSection.HUB },
                            onSelectTimeControl = damaVm::setTimeControl,
                            onSelectBotDifficulty = damaVm::setBotDifficulty,
                            onStartBotGame = damaVm::startBotGame,
                            onCreateOnlineRoom = damaVm::createOnlineRoom,
                            onJoinCloudRoom = damaVm::joinCloudRoomByCode,
                            onAuthSuccess = {
                                currentUser = Firebase.auth.currentUser
                                damaVm.showInfo("Google hesabınla giriş yapıldı.")
                            },
                            onAuthError = damaVm::showError,
                            onOpenSettings = {
                                settingsReturnSection = ActiveSection.DAMA
                                activeSection = ActiveSection.SETTINGS
                            }
                        )

                        DamaScreen.LOBBY -> DamaLobbyScreen(
                            uiState = damaUi,
                            onBack = damaVm::navigateBack,
                            onToggleReady = damaVm::toggleReady,
                            onShareWhatsApp = {
                                shareToWhatsAppOrChooser(context, damaVm.buildWhatsAppInviteText())
                            },
                            onCopyLink = {
                                val directUrl = damaUi.gameState.shareUrl.ifBlank {
                                    damaVm.buildCloudShareUrl(damaUi.gameState.roomCode)
                                }
                                val toCopy = directUrl.ifBlank { damaUi.gameState.roomCode }
                                copyTextToClipboard(context, toCopy)
                                damaVm.showInfo(
                                    if (directUrl.isNotBlank()) "Dama davet linki panoya kopyalandı!"
                                    else "Oda kodu (${damaUi.gameState.roomCode}) panoya kopyalandı!"
                                )
                            }
                        )

                        DamaScreen.GAME -> DamaGameScreen(
                            uiState = damaUi,
                            onLeaveGame = damaVm::leaveCurrentSession,
                            onSquareTap = damaVm::onSquareTapped,
                            onPieceDragStart = damaVm::onPieceDragStart,
                            onPieceDragDrop = damaVm::onPieceDragDrop,
                            onSendEmoji = damaVm::sendQuickReaction,
                            onRequestRematch = damaVm::requestRematch,
                            onResign = damaVm::resignMatch,
                            onShareSpectatorLink = {
                                shareToWhatsAppOrChooser(context, damaVm.buildWhatsAppInviteText())
                            }
                        )
                    }
                }
            }
        }
    }
}

private fun shareToWhatsAppOrChooser(context: Context, message: String) {
    if (message.isBlank()) return
    val whatsappIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        setPackage("com.whatsapp")
        putExtra(Intent.EXTRA_TEXT, message)
    }
    try {
        context.startActivity(whatsappIntent)
    } catch (_: Exception) {
        val fallback = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, message)
        }
        context.startActivity(Intent.createChooser(fallback, "WorldGame Davetini Paylaş"))
    }
}

private fun copyTextToClipboard(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText("WorldGame Davet Linki", text))
}
