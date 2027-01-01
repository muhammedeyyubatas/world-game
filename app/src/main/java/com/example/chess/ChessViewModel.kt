package com.example.chess

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.FirestoreRepository
import com.example.data.LocalUserPrefs
import com.example.data.UserPreferencesRepository
import com.example.engine.BoardTheme
import com.example.engine.BotDifficulty
import com.example.engine.ConnectionMode
import com.example.engine.EmojiReaction
import com.example.engine.PlayerRole
import com.example.engine.RoomStatus
import com.example.ui.KoridorViewModel
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.random.Random

enum class ChessScreen {
    HOME,
    ONLINE_SETUP,
    LOBBY,
    GAME
}

data class ChessUiState(
    val currentScreen: ChessScreen = ChessScreen.HOME,
    val prefs: LocalUserPrefs = LocalUserPrefs(),
    val signedInUid: String? = null,
    val signedInEmail: String? = null,
    val selectedTimeControl: ChessTimeControl = ChessTimeControl.FIVE_MIN,
    val selectedBotDifficulty: BotDifficulty = BotDifficulty.MEDIUM,
    val gameState: ChessGameState = ChessGameState(),
    val displayWhiteTimeMs: Long = 300_000L,
    val displayBlackTimeMs: Long = 300_000L,
    val selectedSquare: ChessSquare? = null,
    val legalMovesForSelection: List<ChessMove> = emptyList(),
    val pendingPromotionMoves: List<ChessMove> = emptyList(),
    val floatingReactions: List<EmojiReaction> = emptyList(),
    val isBusy: Boolean = false,
    val isBotThinking: Boolean = false,
    val pendingDeepLinkRoomCode: String? = null,
    val errorMessage: String? = null,
    val infoMessage: String? = null
)

class ChessViewModel(
    private val prefsRepo: UserPreferencesRepository,
    private val chessRepo: ChessFirestoreRepository,
    private val userProfileRepo: FirestoreRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(ChessUiState())
    val uiState: StateFlow<ChessUiState> = _uiState.asStateFlow()

    private var roomObserveJob: Job? = null
    private var clockJob: Job? = null
    private var botJob: Job? = null
    private var lastDisplayedReactionId: Long = 0L
    private var localReactionCounter: Long = 0L

    init {
        viewModelScope.launch {
            prefsRepo.prefsFlow.collect { prefs ->
                _uiState.update { it.copy(prefs = prefs) }
            }
        }
        startClockTicker()
    }

    fun onAuthStateChanged(uid: String?, email: String?) {
        val prevUid = _uiState.value.signedInUid
        _uiState.update { it.copy(signedInUid = uid, signedInEmail = email) }
        if (uid != null && uid.isNotBlank() && uid != prevUid) {
            val pendingCode = _uiState.value.pendingDeepLinkRoomCode
            if (!pendingCode.isNullOrBlank()) {
                _uiState.update { it.copy(pendingDeepLinkRoomCode = null) }
                joinCloudRoomByCode(pendingCode)
            }
        } else if (uid == null && _uiState.value.gameState.connectionMode == ConnectionMode.CLOUD_FIRESTORE) {
            leaveCurrentSession()
        }
    }

    fun handleIncomingInviteLink(rawRoomCode: String) {
        val clean = rawRoomCode.trim().uppercase().filter { it.isLetterOrDigit() }.take(10)
        if (clean.length < 4) return
        if (!_uiState.value.signedInUid.isNullOrBlank()) {
            _uiState.update { it.copy(pendingDeepLinkRoomCode = null) }
            joinCloudRoomByCode(clean)
        } else {
            _uiState.update {
                it.copy(
                    currentScreen = ChessScreen.ONLINE_SETUP,
                    pendingDeepLinkRoomCode = clean,
                    infoMessage = "Satranç davet linki açıldı (Oda: $clean). Otomatik katılmak için Google ile giriş yap."
                )
            }
        }
    }

    fun navigateTo(screen: ChessScreen) {
        _uiState.update { it.copy(currentScreen = screen, errorMessage = null) }
    }

    fun navigateBack() {
        when (_uiState.value.currentScreen) {
            ChessScreen.ONLINE_SETUP -> navigateTo(ChessScreen.HOME)
            ChessScreen.LOBBY, ChessScreen.GAME -> leaveCurrentSession()
            ChessScreen.HOME -> Unit
        }
    }

    fun setTimeControl(tc: ChessTimeControl) {
        _uiState.update { it.copy(selectedTimeControl = tc) }
    }

    fun setBotDifficulty(diff: BotDifficulty) {
        _uiState.update { it.copy(selectedBotDifficulty = diff) }
    }

    fun updateBoardTheme(theme: BoardTheme) {
        viewModelScope.launch {
            prefsRepo.setSelectedTheme(theme)
            val gs = _uiState.value.gameState
            if (_uiState.value.currentScreen == ChessScreen.LOBBY || _uiState.value.currentScreen == ChessScreen.GAME) {
                when (gs.connectionMode) {
                    ConnectionMode.OFFLINE_BOT -> {
                        _uiState.update { it.copy(gameState = it.gameState.copy(theme = theme)) }
                    }
                    ConnectionMode.CLOUD_FIRESTORE -> {
                        if (gs.localRole == PlayerRole.HOST || gs.localRole == PlayerRole.GUEST) {
                            chessRepo.updateRoomTheme(gs.roomCode, theme)
                        }
                    }
                }
            }
            if (!_uiState.value.signedInUid.isNullOrBlank()) {
                userProfileRepo.updateUserProfile(selectedTheme = theme)
            }
        }
    }

    fun clearMessages() {
        _uiState.update { it.copy(errorMessage = null, infoMessage = null) }
    }

    fun showInfo(msg: String) {
        _uiState.update { it.copy(infoMessage = msg) }
    }

    fun showError(msg: String) {
        _uiState.update { it.copy(errorMessage = msg) }
    }

    // --- Offline AI Bot Game ---

    fun startBotGame(difficulty: BotDifficulty, timeControl: ChessTimeControl) {
        stopActiveNetworkJobs()
        val prefs = _uiState.value.prefs
        val now = System.currentTimeMillis()
        val botName = "Satranç Bot (${difficulty.labelTr})"
        val initial = ChessGameState(
            roomCode = "BOT",
            connectionMode = ConnectionMode.OFFLINE_BOT,
            localRole = PlayerRole.HOST,
            status = RoomStatus.PLAYING,
            timeControl = timeControl,
            theme = prefs.selectedTheme,
            botDifficulty = difficulty,
            hostId = "local",
            hostName = prefs.displayName,
            hostReady = true,
            guestId = "bot",
            guestName = botName,
            guestReady = true,
            hostIsWhite = true,
            board = ChessEngine.INITIAL_BOARD,
            currentTurn = ChessColor.WHITE,
            castling = "KQkq",
            enPassant = "",
            halfMoveClock = 0,
            whiteTimeLeftMs = timeControl.millis,
            blackTimeLeftMs = timeControl.millis,
            turnStartedAtMs = now
        )
        lastDisplayedReactionId = 0L
        _uiState.update {
            it.copy(
                currentScreen = ChessScreen.GAME,
                selectedBotDifficulty = difficulty,
                selectedTimeControl = timeControl,
                gameState = initial,
                displayWhiteTimeMs = initial.whiteTimeLeftMs,
                displayBlackTimeMs = initial.blackTimeLeftMs,
                selectedSquare = null,
                legalMovesForSelection = emptyList(),
                pendingPromotionMoves = emptyList(),
                isBotThinking = false,
                floatingReactions = emptyList(),
                errorMessage = null
            )
        }
    }

    private fun triggerBotTurnIfNeeded() {
        val state = _uiState.value.gameState
        val botColor = if (state.hostIsWhite) ChessColor.BLACK else ChessColor.WHITE
        if (state.connectionMode != ConnectionMode.OFFLINE_BOT ||
            state.status != RoomStatus.PLAYING ||
            state.currentTurn != botColor
        ) return

        botJob?.cancel()
        botJob = viewModelScope.launch {
            _uiState.update { it.copy(isBotThinking = true) }
            delay(480L)
            val current = _uiState.value.gameState
            val activeBotColor = if (current.hostIsWhite) ChessColor.BLACK else ChessColor.WHITE
            if (current.status != RoomStatus.PLAYING || current.currentTurn != activeBotColor) {
                _uiState.update { it.copy(isBotThinking = false) }
                return@launch
            }
            val chosen = withContext(Dispatchers.Default) {
                ChessAiBot.chooseMove(current, current.botDifficulty)
            }
            val next = if (chosen != null) {
                ChessEngine.applyMove(current, chosen, System.currentTimeMillis()) ?: current
            } else {
                current
            }
            _uiState.update {
                it.copy(
                    gameState = next,
                    displayWhiteTimeMs = next.whiteTimeLeftMs,
                    displayBlackTimeMs = next.blackTimeLeftMs,
                    isBotThinking = false
                )
            }
        }
    }

    // --- Online Multiplayer ---

    fun createOnlineRoom() {
        val tc = _uiState.value.selectedTimeControl
        val prefs = _uiState.value.prefs
        val roomCode = generateRoomCode()
        val uid = _uiState.value.signedInUid
        if (uid.isNullOrBlank()) {
            showError("Online satranç odası oluşturmak için önce Google ile giriş yapmalısın.")
            return
        }
        stopActiveNetworkJobs()
        _uiState.update { it.copy(isBusy = true, errorMessage = null) }
        viewModelScope.launch {
            val res = chessRepo.createRoom(roomCode, prefs.displayName, tc, prefs.selectedTheme)
            res.onSuccess { createdCode ->
                lastDisplayedReactionId = 0L
                val directUrl = buildCloudShareUrl(createdCode)
                val initialCloudState = ChessGameState(
                    roomCode = createdCode,
                    connectionMode = ConnectionMode.CLOUD_FIRESTORE,
                    localRole = PlayerRole.HOST,
                    status = RoomStatus.WAITING,
                    timeControl = tc,
                    theme = prefs.selectedTheme,
                    hostId = uid,
                    hostName = prefs.displayName,
                    hostIsWhite = true,
                    whiteTimeLeftMs = tc.millis,
                    blackTimeLeftMs = tc.millis,
                    shareUrl = directUrl
                )
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        currentScreen = ChessScreen.LOBBY,
                        gameState = initialCloudState,
                        displayWhiteTimeMs = tc.millis,
                        displayBlackTimeMs = tc.millis,
                        selectedSquare = null,
                        legalMovesForSelection = emptyList(),
                        pendingPromotionMoves = emptyList()
                    )
                }
                observeCloudRoom(createdCode)
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isBusy = false, errorMessage = err.localizedMessage ?: "Satranç odası oluşturulamadı.")
                }
            }
        }
    }

    fun joinCloudRoomByCode(codeInput: String) {
        val clean = KoridorViewModel.extractRoomCodeFromInvite(codeInput)
        if (clean.length < 4) {
            showError("Geçerli bir oda kodu bulunamadı. Örnek: S4K8NP")
            return
        }
        val uid = _uiState.value.signedInUid
        if (uid.isNullOrBlank()) {
            _uiState.update {
                it.copy(
                    pendingDeepLinkRoomCode = clean,
                    infoMessage = "Satranç oda kodu ($clean) hazır. Katılmak için önce Google ile giriş yap."
                )
            }
            return
        }
        stopActiveNetworkJobs()
        _uiState.update { it.copy(isBusy = true, errorMessage = null, pendingDeepLinkRoomCode = null) }
        viewModelScope.launch {
            val res = chessRepo.joinOrSpectateRoom(clean, _uiState.value.prefs.displayName)
            res.onSuccess { doc ->
                lastDisplayedReactionId = doc.lastReactionId
                val nextScreen = if (doc.status == RoomStatus.WAITING.name) ChessScreen.LOBBY else ChessScreen.GAME
                _uiState.update { it.copy(isBusy = false, currentScreen = nextScreen) }
                observeCloudRoom(clean)
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isBusy = false, errorMessage = err.localizedMessage ?: "Satranç odasına katılınamadı.")
                }
            }
        }
    }

    private fun observeCloudRoom(roomCode: String) {
        roomObserveJob?.cancel()
        roomObserveJob = viewModelScope.launch {
            chessRepo.observeRoom(roomCode)
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val msg = firestoreError?.localizedMessage ?: error.localizedMessage ?: "Bağlantı hatası"
                    _uiState.update { it.copy(errorMessage = "Canlı bağlantı kesildi: $msg") }
                }
                .collect { doc ->
                    if (doc == null) {
                        _uiState.update {
                            it.copy(
                                currentScreen = ChessScreen.HOME,
                                errorMessage = "Oda ev sahibi tarafından kapatıldı."
                            )
                        }
                        stopActiveNetworkJobs()
                    } else {
                        val uid = _uiState.value.signedInUid.orEmpty()
                        val shareUrl = buildCloudShareUrl(doc.roomCode.ifBlank { roomCode })
                        applyRemoteState(doc.toChessGameState(uid, shareUrl))
                    }
                }
        }
    }

    private fun applyRemoteState(st: ChessGameState) {
        val nextScreen = when {
            _uiState.value.currentScreen == ChessScreen.HOME -> ChessScreen.HOME
            st.status == RoomStatus.WAITING -> ChessScreen.LOBBY
            else -> ChessScreen.GAME
        }
        val reaction = st.lastReaction
        if (reaction != null && reaction.id > lastDisplayedReactionId) {
            lastDisplayedReactionId = reaction.id
            enqueueFloatingReaction(reaction)
        }
        _uiState.update { cur ->
            val clearSelection = cur.gameState.moveCount != st.moveCount || st.status != RoomStatus.PLAYING
            cur.copy(
                currentScreen = nextScreen,
                gameState = st,
                displayWhiteTimeMs = st.whiteTimeLeftMs,
                displayBlackTimeMs = st.blackTimeLeftMs,
                selectedSquare = if (clearSelection) null else cur.selectedSquare,
                legalMovesForSelection = if (clearSelection) emptyList() else cur.legalMovesForSelection,
                pendingPromotionMoves = if (clearSelection) emptyList() else cur.pendingPromotionMoves
            )
        }
    }

    // --- Lobby & Board Interaction ---

    fun toggleReady() {
        val st = _uiState.value.gameState
        if (st.connectionMode == ConnectionMode.CLOUD_FIRESTORE) {
            viewModelScope.launch {
                chessRepo.toggleReady(st).onFailure { err ->
                    showError(err.localizedMessage ?: "Hazır durumu güncellenemedi.")
                }
            }
        }
    }

    fun onSquareTapped(row: Int, col: Int) {
        val ui = _uiState.value
        val st = ui.gameState
        if (!st.isMyTurn || ui.isBotThinking) return
        val myColor = st.myColor ?: return

        val tapped = ChessSquare(row, col)

        // Check if tapped square is a legal destination for the currently selected piece
        if (ui.selectedSquare != null) {
            val matchingMoves = ui.legalMovesForSelection.filter { it.toRow == row && it.toCol == col }
            if (matchingMoves.isNotEmpty()) {
                if (matchingMoves.size > 1 && matchingMoves.any { it.promotion != null }) {
                    // Open pawn promotion picker
                    _uiState.update { it.copy(pendingPromotionMoves = matchingMoves) }
                } else {
                    executeMove(matchingMoves.first())
                }
                return
            }
            if (ui.selectedSquare == tapped) {
                _uiState.update { it.copy(selectedSquare = null, legalMovesForSelection = emptyList()) }
                return
            }
        }

        // Otherwise try selecting a friendly piece on tapped square
        val piece = ChessEngine.pieceAt(st.board, row, col)
        if (piece != null && piece.color == myColor) {
            val moves = ChessEngine.getLegalMovesFrom(st, row, col)
            _uiState.update {
                it.copy(
                    selectedSquare = tapped,
                    legalMovesForSelection = moves,
                    pendingPromotionMoves = emptyList()
                )
            }
        } else {
            _uiState.update {
                it.copy(selectedSquare = null, legalMovesForSelection = emptyList())
            }
        }
    }

    fun onPieceDragStart(row: Int, col: Int): Boolean {
        val ui = _uiState.value
        val st = ui.gameState
        if (!st.isMyTurn || ui.isBotThinking) return false
        val myColor = st.myColor ?: return false
        val piece = ChessEngine.pieceAt(st.board, row, col) ?: return false
        if (piece.color != myColor) return false
        val moves = ChessEngine.getLegalMovesFrom(st, row, col)
        _uiState.update {
            it.copy(
                selectedSquare = ChessSquare(row, col),
                legalMovesForSelection = moves,
                pendingPromotionMoves = emptyList()
            )
        }
        return true
    }

    fun onPieceDragDrop(fromRow: Int, fromCol: Int, toRow: Int, toCol: Int) {
        val ui = _uiState.value
        val st = ui.gameState
        if (!st.isMyTurn || ui.isBotThinking) return
        if (fromRow == toRow && fromCol == toCol) return

        val moves = ChessEngine.getLegalMovesFrom(st, fromRow, fromCol)
        val matching = moves.filter { it.toRow == toRow && it.toCol == toCol }
        if (matching.isNotEmpty()) {
            if (matching.size > 1 && matching.any { it.promotion != null }) {
                _uiState.update { it.copy(pendingPromotionMoves = matching) }
            } else {
                executeMove(matching.first())
            }
        } else {
            _uiState.update { it.copy(selectedSquare = null, legalMovesForSelection = emptyList()) }
        }
    }

    fun confirmPromotion(pieceType: ChessPieceType) {
        val chosen = _uiState.value.pendingPromotionMoves.firstOrNull { it.promotion == pieceType }
            ?: _uiState.value.pendingPromotionMoves.firstOrNull()
            ?: return
        _uiState.update { it.copy(pendingPromotionMoves = emptyList()) }
        executeMove(chosen)
    }

    fun cancelPromotion() {
        _uiState.update { it.copy(pendingPromotionMoves = emptyList()) }
    }

    private fun executeMove(move: ChessMove) {
        val st = _uiState.value.gameState
        val next = ChessEngine.applyMove(st, move, System.currentTimeMillis()) ?: return
        when (st.connectionMode) {
            ConnectionMode.OFFLINE_BOT -> {
                _uiState.update {
                    it.copy(
                        gameState = next,
                        displayWhiteTimeMs = next.whiteTimeLeftMs,
                        displayBlackTimeMs = next.blackTimeLeftMs,
                        selectedSquare = null,
                        legalMovesForSelection = emptyList(),
                        pendingPromotionMoves = emptyList(),
                        errorMessage = null
                    )
                }
                triggerBotTurnIfNeeded()
            }
            ConnectionMode.CLOUD_FIRESTORE -> {
                _uiState.update {
                    it.copy(
                        gameState = next,
                        displayWhiteTimeMs = next.whiteTimeLeftMs,
                        displayBlackTimeMs = next.blackTimeLeftMs,
                        selectedSquare = null,
                        legalMovesForSelection = emptyList(),
                        pendingPromotionMoves = emptyList(),
                        errorMessage = null
                    )
                }
                viewModelScope.launch {
                    chessRepo.pushGameplayState(next).onFailure { err ->
                        showError(err.localizedMessage ?: "Hamle gönderilemedi.")
                    }
                }
            }
        }
    }

    fun sendQuickReaction(emoji: String) {
        val st = _uiState.value.gameState
        val sender = _uiState.value.prefs.displayName
        when (st.connectionMode) {
            ConnectionMode.OFFLINE_BOT -> {
                localReactionCounter++
                enqueueFloatingReaction(EmojiReaction(localReactionCounter, emoji, sender))
            }
            ConnectionMode.CLOUD_FIRESTORE -> {
                viewModelScope.launch {
                    chessRepo.sendReaction(st, emoji, sender)
                }
            }
        }
    }

    fun requestRematch() {
        val st = _uiState.value.gameState
        if (st.status != RoomStatus.FINISHED) return
        when (st.connectionMode) {
            ConnectionMode.OFFLINE_BOT -> {
                val reset = ChessEngine.resetForRematch(st, System.currentTimeMillis())
                _uiState.update {
                    it.copy(
                        gameState = reset,
                        displayWhiteTimeMs = reset.whiteTimeLeftMs,
                        displayBlackTimeMs = reset.blackTimeLeftMs,
                        selectedSquare = null,
                        legalMovesForSelection = emptyList(),
                        pendingPromotionMoves = emptyList()
                    )
                }
                triggerBotTurnIfNeeded()
            }
            ConnectionMode.CLOUD_FIRESTORE -> {
                viewModelScope.launch {
                    chessRepo.requestOrAcceptRematch(st).onFailure { err ->
                        showError(err.localizedMessage ?: "Rövanş isteği gönderilemedi.")
                    }
                }
            }
        }
    }

    fun resignMatch() {
        val st = _uiState.value.gameState
        if (st.status != RoomStatus.PLAYING || st.localRole == PlayerRole.SPECTATOR) return
        val myColor = st.myColor ?: return
        val winnerCode = if (myColor == ChessColor.WHITE) 2 else 1
        val finished = st.copy(
            status = RoomStatus.FINISHED,
            winner = winnerCode,
            winReason = ChessWinReason.RESIGN
        )
        when (st.connectionMode) {
            ConnectionMode.OFFLINE_BOT -> {
                botJob?.cancel()
                _uiState.update {
                    it.copy(
                        gameState = finished,
                        selectedSquare = null,
                        legalMovesForSelection = emptyList(),
                        pendingPromotionMoves = emptyList(),
                        isBotThinking = false
                    )
                }
            }
            ConnectionMode.CLOUD_FIRESTORE -> {
                _uiState.update {
                    it.copy(
                        gameState = finished,
                        selectedSquare = null,
                        legalMovesForSelection = emptyList(),
                        pendingPromotionMoves = emptyList()
                    )
                }
                viewModelScope.launch {
                    chessRepo.pushGameplayState(finished)
                }
            }
        }
    }

    fun leaveCurrentSession() {
        val st = _uiState.value.gameState
        if (st.connectionMode == ConnectionMode.CLOUD_FIRESTORE &&
            st.localRole == PlayerRole.SPECTATOR &&
            st.roomCode.isNotBlank() &&
            !_uiState.value.signedInUid.isNullOrBlank()
        ) {
            viewModelScope.launch {
                chessRepo.decrementSpectator(st.roomCode, st.spectatorCount)
            }
        }
        stopActiveNetworkJobs()
        _uiState.update {
            it.copy(
                currentScreen = ChessScreen.HOME,
                selectedSquare = null,
                legalMovesForSelection = emptyList(),
                pendingPromotionMoves = emptyList(),
                isBotThinking = false,
                floatingReactions = emptyList(),
                errorMessage = null
            )
        }
    }

    fun buildWhatsAppInviteText(): String {
        val st = _uiState.value.gameState
        return when (st.connectionMode) {
            ConnectionMode.CLOUD_FIRESTORE -> {
                st.shareUrl.ifBlank { buildCloudShareUrl(st.roomCode) }.trim()
            }
            ConnectionMode.OFFLINE_BOT -> ""
        }
    }

    fun buildCloudShareUrl(roomCode: String): String {
        val cleanCode = roomCode.trim().uppercase()
        if (cleanCode.isBlank()) return ""
        val effectiveBase = normalizeWebUrl(_uiState.value.prefs.hostedWebBaseUrl)
            .ifBlank { KoridorViewModel.DEFAULT_CLOUD_WEB_BASE_URL }
        val trimmed = effectiveBase.trim().trimEnd('/')
        return when {
            trimmed.contains("?") -> "$trimmed&game=chess&room=$cleanCode"
            trimmed.endsWith(".html", ignoreCase = true) -> "$trimmed?game=chess&room=$cleanCode"
            else -> "$trimmed/?game=chess&room=$cleanCode"
        }
    }

    private fun normalizeWebUrl(raw: String): String {
        val trimmed = raw.trim().trimEnd('/').take(300)
        if (trimmed.isBlank()) return ""
        return if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) trimmed
        else "https://$trimmed"
    }

    // --- Internals ---

    private fun enqueueFloatingReaction(reaction: EmojiReaction) {
        _uiState.update { it.copy(floatingReactions = (it.floatingReactions + reaction).takeLast(5)) }
        viewModelScope.launch {
            delay(2600L)
            _uiState.update { cur ->
                cur.copy(floatingReactions = cur.floatingReactions.filterNot { it.id == reaction.id })
            }
        }
    }

    private fun startClockTicker() {
        clockJob?.cancel()
        clockJob = viewModelScope.launch {
            while (isActive) {
                delay(250L)
                val st = _uiState.value.gameState
                if (st.status == RoomStatus.PLAYING &&
                    st.timeControl != ChessTimeControl.UNLIMITED &&
                    st.turnStartedAtMs > 0L
                ) {
                    val now = System.currentTimeMillis()
                    val (wMs, bMs) = ChessEngine.deductElapsedTime(st, now)
                    _uiState.update { it.copy(displayWhiteTimeMs = wMs, displayBlackTimeMs = bMs) }

                    if (st.currentTurn == ChessColor.WHITE && wMs <= 0L) {
                        triggerTimeout(loserColor = ChessColor.WHITE)
                    } else if (st.currentTurn == ChessColor.BLACK && bMs <= 0L) {
                        triggerTimeout(loserColor = ChessColor.BLACK)
                    }
                }
            }
        }
    }

    private fun triggerTimeout(loserColor: ChessColor) {
        val st = _uiState.value.gameState
        if (st.status != RoomStatus.PLAYING) return
        val winnerCode = if (loserColor == ChessColor.WHITE) 2 else 1
        val finished = st.copy(
            whiteTimeLeftMs = if (loserColor == ChessColor.WHITE) 0L else st.whiteTimeLeftMs,
            blackTimeLeftMs = if (loserColor == ChessColor.BLACK) 0L else st.blackTimeLeftMs,
            status = RoomStatus.FINISHED,
            winner = winnerCode,
            winReason = ChessWinReason.TIMEOUT
        )
        when (st.connectionMode) {
            ConnectionMode.OFFLINE_BOT -> {
                botJob?.cancel()
                _uiState.update {
                    it.copy(
                        gameState = finished,
                        selectedSquare = null,
                        legalMovesForSelection = emptyList(),
                        pendingPromotionMoves = emptyList(),
                        isBotThinking = false
                    )
                }
            }
            ConnectionMode.CLOUD_FIRESTORE -> {
                if (st.localRole == PlayerRole.HOST || st.localRole == PlayerRole.GUEST) {
                    _uiState.update {
                        it.copy(
                            gameState = finished,
                            selectedSquare = null,
                            legalMovesForSelection = emptyList(),
                            pendingPromotionMoves = emptyList()
                        )
                    }
                    viewModelScope.launch { chessRepo.pushGameplayState(finished) }
                }
            }
        }
    }

    private fun stopActiveNetworkJobs() {
        roomObserveJob?.cancel()
        roomObserveJob = null
        botJob?.cancel()
        botJob = null
    }

    override fun onCleared() {
        super.onCleared()
        clockJob?.cancel()
        stopActiveNetworkJobs()
    }

    companion object {
        private const val CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        private fun generateRoomCode(): String =
            (1..6).map { CODE_CHARS[Random.nextInt(CODE_CHARS.length)] }.joinToString("")
    }
}
