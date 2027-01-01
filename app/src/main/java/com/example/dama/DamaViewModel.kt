package com.example.dama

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

enum class DamaScreen {
    HOME,
    ONLINE_SETUP,
    LOBBY,
    GAME
}

data class DamaUiState(
    val currentScreen: DamaScreen = DamaScreen.HOME,
    val prefs: LocalUserPrefs = LocalUserPrefs(),
    val signedInUid: String? = null,
    val signedInEmail: String? = null,
    val selectedTimeControl: DamaTimeControl = DamaTimeControl.FIVE_MIN,
    val selectedBotDifficulty: BotDifficulty = BotDifficulty.MEDIUM,
    val gameState: DamaGameState = DamaGameState(),
    val displayWhiteTimeMs: Long = 300_000L,
    val displayBlackTimeMs: Long = 300_000L,
    val allLegalMoves: List<DamaTurnMove> = emptyList(),
    val selectedSquare: DamaSquare? = null,
    val legalNextTargets: Set<DamaSquare> = emptySet(),
    val forcedSourceSquares: Set<DamaSquare> = emptySet(),
    val mandatoryCaptureCount: Int = 0,
    val activeChainBoard: String? = null,
    val activeChainStepIndex: Int = 0,
    val activeChainCandidates: List<DamaTurnMove> = emptyList(),
    val floatingReactions: List<EmojiReaction> = emptyList(),
    val isBusy: Boolean = false,
    val isBotThinking: Boolean = false,
    val pendingDeepLinkRoomCode: String? = null,
    val errorMessage: String? = null,
    val infoMessage: String? = null
) {
    val displayedBoard: String
        get() = activeChainBoard ?: gameState.board

    val isMidMultiCapture: Boolean
        get() = activeChainStepIndex > 0 && activeChainBoard != null
}

class DamaViewModel(
    private val prefsRepo: UserPreferencesRepository,
    private val damaRepo: DamaFirestoreRepository,
    private val userProfileRepo: FirestoreRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(DamaUiState())
    val uiState: StateFlow<DamaUiState> = _uiState.asStateFlow()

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
                    currentScreen = DamaScreen.ONLINE_SETUP,
                    pendingDeepLinkRoomCode = clean,
                    infoMessage = "Dama davet linki açıldı (Oda: $clean). Otomatik katılmak için Google ile giriş yap."
                )
            }
        }
    }

    fun navigateTo(screen: DamaScreen) {
        _uiState.update { it.copy(currentScreen = screen, errorMessage = null) }
    }

    fun navigateBack() {
        when (_uiState.value.currentScreen) {
            DamaScreen.ONLINE_SETUP -> navigateTo(DamaScreen.HOME)
            DamaScreen.LOBBY, DamaScreen.GAME -> leaveCurrentSession()
            DamaScreen.HOME -> Unit
        }
    }

    fun setTimeControl(tc: DamaTimeControl) {
        _uiState.update { it.copy(selectedTimeControl = tc) }
    }

    fun setBotDifficulty(diff: BotDifficulty) {
        _uiState.update { it.copy(selectedBotDifficulty = diff) }
    }

    fun updateBoardTheme(theme: BoardTheme) {
        viewModelScope.launch {
            prefsRepo.setSelectedTheme(theme)
            val gs = _uiState.value.gameState
            if (_uiState.value.currentScreen == DamaScreen.LOBBY || _uiState.value.currentScreen == DamaScreen.GAME) {
                when (gs.connectionMode) {
                    ConnectionMode.OFFLINE_BOT -> {
                        _uiState.update { it.copy(gameState = it.gameState.copy(theme = theme)) }
                    }
                    ConnectionMode.CLOUD_FIRESTORE -> {
                        if (gs.localRole == PlayerRole.HOST || gs.localRole == PlayerRole.GUEST) {
                            damaRepo.updateRoomTheme(gs.roomCode, theme)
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

    fun startBotGame(difficulty: BotDifficulty, timeControl: DamaTimeControl) {
        stopActiveNetworkJobs()
        val prefs = _uiState.value.prefs
        val now = System.currentTimeMillis()
        val botName = "Dama Bot (${difficulty.labelTr})"
        val initial = DamaGameState(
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
            board = DamaEngine.INITIAL_BOARD,
            currentTurn = DamaColor.WHITE,
            whiteTimeLeftMs = timeControl.millis,
            blackTimeLeftMs = timeControl.millis,
            turnStartedAtMs = now
        )
        lastDisplayedReactionId = 0L
        _uiState.update { cur ->
            applyTurnAnalysis(
                cur.copy(
                    currentScreen = DamaScreen.GAME,
                    selectedBotDifficulty = difficulty,
                    selectedTimeControl = timeControl,
                    gameState = initial,
                    displayWhiteTimeMs = initial.whiteTimeLeftMs,
                    displayBlackTimeMs = initial.blackTimeLeftMs,
                    isBotThinking = false,
                    floatingReactions = emptyList(),
                    errorMessage = null
                )
            )
        }
    }

    private fun triggerBotTurnIfNeeded() {
        val state = _uiState.value.gameState
        val botColor = if (state.hostIsWhite) DamaColor.BLACK else DamaColor.WHITE
        if (state.connectionMode != ConnectionMode.OFFLINE_BOT ||
            state.status != RoomStatus.PLAYING ||
            state.currentTurn != botColor
        ) return

        botJob?.cancel()
        botJob = viewModelScope.launch {
            _uiState.update { it.copy(isBotThinking = true) }
            delay(460L)
            val current = _uiState.value.gameState
            val activeBotColor = if (current.hostIsWhite) DamaColor.BLACK else DamaColor.WHITE
            if (current.status != RoomStatus.PLAYING || current.currentTurn != activeBotColor) {
                _uiState.update { it.copy(isBotThinking = false) }
                return@launch
            }
            val chosen = withContext(Dispatchers.Default) {
                DamaAiBot.chooseMove(current, current.botDifficulty)
            }
            val next = if (chosen != null) {
                DamaEngine.applyMove(current, chosen, System.currentTimeMillis()) ?: current
            } else {
                current
            }
            _uiState.update { cur ->
                applyTurnAnalysis(
                    cur.copy(
                        gameState = next,
                        displayWhiteTimeMs = next.whiteTimeLeftMs,
                        displayBlackTimeMs = next.blackTimeLeftMs,
                        isBotThinking = false
                    )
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
            showError("Online dama odası oluşturmak için önce Google ile giriş yapmalısın.")
            return
        }
        stopActiveNetworkJobs()
        _uiState.update { it.copy(isBusy = true, errorMessage = null) }
        viewModelScope.launch {
            val res = damaRepo.createRoom(roomCode, prefs.displayName, tc, prefs.selectedTheme)
            res.onSuccess { createdCode ->
                lastDisplayedReactionId = 0L
                val directUrl = buildCloudShareUrl(createdCode)
                val initialCloudState = DamaGameState(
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
                _uiState.update { cur ->
                    applyTurnAnalysis(
                        cur.copy(
                            isBusy = false,
                            currentScreen = DamaScreen.LOBBY,
                            gameState = initialCloudState,
                            displayWhiteTimeMs = tc.millis,
                            displayBlackTimeMs = tc.millis
                        )
                    )
                }
                observeCloudRoom(createdCode)
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isBusy = false, errorMessage = err.localizedMessage ?: "Dama odası oluşturulamadı.")
                }
            }
        }
    }

    fun joinCloudRoomByCode(codeInput: String) {
        val clean = KoridorViewModel.extractRoomCodeFromInvite(codeInput)
        if (clean.length < 4) {
            showError("Geçerli bir oda kodu bulunamadı. Örnek: D4K8NP")
            return
        }
        val uid = _uiState.value.signedInUid
        if (uid.isNullOrBlank()) {
            _uiState.update {
                it.copy(
                    pendingDeepLinkRoomCode = clean,
                    infoMessage = "Dama oda kodu ($clean) hazır. Katılmak için önce Google ile giriş yap."
                )
            }
            return
        }
        stopActiveNetworkJobs()
        _uiState.update { it.copy(isBusy = true, errorMessage = null, pendingDeepLinkRoomCode = null) }
        viewModelScope.launch {
            val res = damaRepo.joinOrSpectateRoom(clean, _uiState.value.prefs.displayName)
            res.onSuccess { doc ->
                lastDisplayedReactionId = doc.lastReactionId
                val nextScreen = if (doc.status == RoomStatus.WAITING.name) DamaScreen.LOBBY else DamaScreen.GAME
                _uiState.update { it.copy(isBusy = false, currentScreen = nextScreen) }
                observeCloudRoom(clean)
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isBusy = false, errorMessage = err.localizedMessage ?: "Dama odasına katılınamadı.")
                }
            }
        }
    }

    private fun observeCloudRoom(roomCode: String) {
        roomObserveJob?.cancel()
        roomObserveJob = viewModelScope.launch {
            damaRepo.observeRoom(roomCode)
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
                                currentScreen = DamaScreen.HOME,
                                errorMessage = "Oda ev sahibi tarafından kapatıldı."
                            )
                        }
                        stopActiveNetworkJobs()
                    } else {
                        val uid = _uiState.value.signedInUid.orEmpty()
                        val shareUrl = buildCloudShareUrl(doc.roomCode.ifBlank { roomCode })
                        applyRemoteState(doc.toDamaGameState(uid, shareUrl))
                    }
                }
        }
    }

    private fun applyRemoteState(st: DamaGameState) {
        val nextScreen = when {
            _uiState.value.currentScreen == DamaScreen.HOME -> DamaScreen.HOME
            st.status == RoomStatus.WAITING -> DamaScreen.LOBBY
            else -> DamaScreen.GAME
        }
        val reaction = st.lastReaction
        if (reaction != null && reaction.id > lastDisplayedReactionId) {
            lastDisplayedReactionId = reaction.id
            enqueueFloatingReaction(reaction)
        }
        _uiState.update { cur ->
            val boardChanged = cur.gameState.moveCount != st.moveCount ||
                cur.gameState.status != st.status ||
                cur.gameState.board != st.board
            val updated = cur.copy(
                currentScreen = nextScreen,
                gameState = st,
                displayWhiteTimeMs = st.whiteTimeLeftMs,
                displayBlackTimeMs = st.blackTimeLeftMs
            )
            if (boardChanged) applyTurnAnalysis(updated) else updated
        }
    }

    // --- Lobby & Board Interaction ---

    fun toggleReady() {
        val st = _uiState.value.gameState
        if (st.connectionMode == ConnectionMode.CLOUD_FIRESTORE) {
            viewModelScope.launch {
                damaRepo.toggleReady(st).onFailure { err ->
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

        val tapped = DamaSquare(row, col)

        // Case 1: Player is currently stepping through a mandatory multi-capture chain
        if (ui.isMidMultiCapture) {
            if (tapped !in ui.legalNextTargets) {
                showInfo("Çoklu atlama devam ediyor — işaretli kareye dokunarak zinciri tamamla.")
                return
            }
            val stepIdx = ui.activeChainStepIndex
            val matching = ui.activeChainCandidates.filter {
                stepIdx < it.steps.size && it.steps[stepIdx].to == tapped
            }
            if (matching.isEmpty()) return

            val first = matching.first()
            if (stepIdx + 1 >= first.steps.size) {
                executeMove(first)
            } else {
                val intermediateBoard = DamaEngine.applyIntermediateStep(
                    ui.displayedBoard,
                    first.steps[stepIdx]
                )
                val nextTargets = matching.mapNotNull { m ->
                    m.steps.getOrNull(stepIdx + 1)?.to
                }.toSet()
                _uiState.update {
                    it.copy(
                        selectedSquare = tapped,
                        activeChainBoard = intermediateBoard,
                        activeChainStepIndex = stepIdx + 1,
                        activeChainCandidates = matching,
                        legalNextTargets = nextTargets
                    )
                }
            }
            return
        }

        // Case 2: A piece is already selected and user tapped a legal first-hop destination
        if (ui.selectedSquare != null && tapped in ui.legalNextTargets) {
            val matching = ui.allLegalMoves.filter {
                it.from == ui.selectedSquare && it.steps.isNotEmpty() && it.steps[0].to == tapped
            }
            if (matching.isNotEmpty()) {
                val first = matching.first()
                if (first.steps.size == 1) {
                    executeMove(first)
                } else {
                    val intermediateBoard = DamaEngine.applyIntermediateStep(st.board, first.steps[0])
                    val nextTargets = matching.mapNotNull { it.steps.getOrNull(1)?.to }.toSet()
                    _uiState.update {
                        it.copy(
                            selectedSquare = tapped,
                            activeChainBoard = intermediateBoard,
                            activeChainStepIndex = 1,
                            activeChainCandidates = matching,
                            legalNextTargets = nextTargets
                        )
                    }
                }
                return
            }
        }

        // Case 3: Re-tapping selected square deselects it
        if (ui.selectedSquare == tapped) {
            _uiState.update { it.copy(selectedSquare = null, legalNextTargets = emptySet()) }
            return
        }

        // Case 4: Tapping a friendly piece
        val piece = DamaEngine.pieceAt(st.board, row, col)
        if (piece != null && piece.color == myColor) {
            val pieceMoves = ui.allLegalMoves.filter { it.from == tapped }
            if (pieceMoves.isNotEmpty()) {
                val targets = pieceMoves.mapNotNull { it.steps.firstOrNull()?.to }.toSet()
                _uiState.update {
                    it.copy(
                        selectedSquare = tapped,
                        legalNextTargets = targets
                    )
                }
            } else if (ui.mandatoryCaptureCount > 0) {
                showInfo("Zorunlu yeme var! En çok taş (${ui.mandatoryCaptureCount}) yiyebilen vurgulu taşı seç.")
            } else {
                _uiState.update { it.copy(selectedSquare = null, legalNextTargets = emptySet()) }
            }
        } else {
            _uiState.update { it.copy(selectedSquare = null, legalNextTargets = emptySet()) }
        }
    }

    fun onPieceDragStart(row: Int, col: Int): Boolean {
        val ui = _uiState.value
        val st = ui.gameState
        if (!st.isMyTurn || ui.isBotThinking) return false
        val myColor = st.myColor ?: return false
        val sq = DamaSquare(row, col)

        if (ui.isMidMultiCapture) {
            return ui.selectedSquare == sq
        }

        val piece = DamaEngine.pieceAt(ui.displayedBoard, row, col) ?: return false
        if (piece.color != myColor) return false

        val pieceMoves = ui.allLegalMoves.filter { it.from == sq }
        if (pieceMoves.isEmpty()) {
            if (ui.mandatoryCaptureCount > 0) {
                showInfo("Zorunlu yeme var! En çok taş (${ui.mandatoryCaptureCount}) yiyebilen vurgulu taşı sürükle.")
            }
            return false
        }
        val targets = pieceMoves.mapNotNull { it.steps.firstOrNull()?.to }.toSet()
        _uiState.update {
            it.copy(
                selectedSquare = sq,
                legalNextTargets = targets
            )
        }
        return true
    }

    fun onPieceDragDrop(fromRow: Int, fromCol: Int, toRow: Int, toCol: Int) {
        val ui = _uiState.value
        val st = ui.gameState
        if (!st.isMyTurn || ui.isBotThinking) return
        if (fromRow == toRow && fromCol == toCol) return

        val target = DamaSquare(toRow, toCol)
        if (target in ui.legalNextTargets) {
            onSquareTapped(toRow, toCol)
        } else if (!ui.isMidMultiCapture) {
            _uiState.update { it.copy(selectedSquare = null, legalNextTargets = emptySet()) }
        }
    }

    private fun executeMove(move: DamaTurnMove) {
        val st = _uiState.value.gameState
        val next = DamaEngine.applyMove(st, move, System.currentTimeMillis()) ?: return
        when (st.connectionMode) {
            ConnectionMode.OFFLINE_BOT -> {
                _uiState.update { cur ->
                    applyTurnAnalysis(
                        cur.copy(
                            gameState = next,
                            displayWhiteTimeMs = next.whiteTimeLeftMs,
                            displayBlackTimeMs = next.blackTimeLeftMs,
                            errorMessage = null
                        )
                    )
                }
                triggerBotTurnIfNeeded()
            }
            ConnectionMode.CLOUD_FIRESTORE -> {
                _uiState.update { cur ->
                    applyTurnAnalysis(
                        cur.copy(
                            gameState = next,
                            displayWhiteTimeMs = next.whiteTimeLeftMs,
                            displayBlackTimeMs = next.blackTimeLeftMs,
                            errorMessage = null
                        )
                    )
                }
                viewModelScope.launch {
                    damaRepo.pushGameplayState(next).onFailure { err ->
                        showError(err.localizedMessage ?: "Hamle gönderilemedi.")
                    }
                }
            }
        }
    }

    private fun applyTurnAnalysis(state: DamaUiState): DamaUiState {
        val gs = state.gameState
        val legal = if (gs.isMyTurn) DamaEngine.getLegalMoves(gs) else emptyList()
        val capCount = legal.firstOrNull()?.capturedCount ?: 0
        val forcedSources = if (capCount > 0) legal.map { it.from }.toSet() else emptySet()
        return state.copy(
            allLegalMoves = legal,
            selectedSquare = null,
            legalNextTargets = emptySet(),
            forcedSourceSquares = forcedSources,
            mandatoryCaptureCount = capCount,
            activeChainBoard = null,
            activeChainStepIndex = 0,
            activeChainCandidates = emptyList()
        )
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
                    damaRepo.sendReaction(st, emoji, sender)
                }
            }
        }
    }

    fun requestRematch() {
        val st = _uiState.value.gameState
        if (st.status != RoomStatus.FINISHED) return
        when (st.connectionMode) {
            ConnectionMode.OFFLINE_BOT -> {
                val reset = DamaEngine.resetForRematch(st, System.currentTimeMillis())
                _uiState.update { cur ->
                    applyTurnAnalysis(
                        cur.copy(
                            gameState = reset,
                            displayWhiteTimeMs = reset.whiteTimeLeftMs,
                            displayBlackTimeMs = reset.blackTimeLeftMs
                        )
                    )
                }
                triggerBotTurnIfNeeded()
            }
            ConnectionMode.CLOUD_FIRESTORE -> {
                viewModelScope.launch {
                    damaRepo.requestOrAcceptRematch(st).onFailure { err ->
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
        val winnerCode = if (myColor == DamaColor.WHITE) 2 else 1
        val finished = st.copy(
            status = RoomStatus.FINISHED,
            winner = winnerCode,
            winReason = DamaWinReason.RESIGN
        )
        when (st.connectionMode) {
            ConnectionMode.OFFLINE_BOT -> {
                botJob?.cancel()
                _uiState.update { cur ->
                    applyTurnAnalysis(cur.copy(gameState = finished, isBotThinking = false))
                }
            }
            ConnectionMode.CLOUD_FIRESTORE -> {
                _uiState.update { cur -> applyTurnAnalysis(cur.copy(gameState = finished)) }
                viewModelScope.launch { damaRepo.pushGameplayState(finished) }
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
                damaRepo.decrementSpectator(st.roomCode, st.spectatorCount)
            }
        }
        stopActiveNetworkJobs()
        _uiState.update {
            it.copy(
                currentScreen = DamaScreen.HOME,
                allLegalMoves = emptyList(),
                selectedSquare = null,
                legalNextTargets = emptySet(),
                forcedSourceSquares = emptySet(),
                mandatoryCaptureCount = 0,
                activeChainBoard = null,
                activeChainStepIndex = 0,
                activeChainCandidates = emptyList(),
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
            trimmed.contains("?") -> "$trimmed&game=dama&room=$cleanCode"
            trimmed.endsWith(".html", ignoreCase = true) -> "$trimmed?game=dama&room=$cleanCode"
            else -> "$trimmed/?game=dama&room=$cleanCode"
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
                    st.timeControl != DamaTimeControl.UNLIMITED &&
                    st.turnStartedAtMs > 0L
                ) {
                    val now = System.currentTimeMillis()
                    val (wMs, bMs) = DamaEngine.deductElapsedTime(st, now)
                    _uiState.update { it.copy(displayWhiteTimeMs = wMs, displayBlackTimeMs = bMs) }

                    if (st.currentTurn == DamaColor.WHITE && wMs <= 0L) {
                        triggerTimeout(loserColor = DamaColor.WHITE)
                    } else if (st.currentTurn == DamaColor.BLACK && bMs <= 0L) {
                        triggerTimeout(loserColor = DamaColor.BLACK)
                    }
                }
            }
        }
    }

    private fun triggerTimeout(loserColor: DamaColor) {
        val st = _uiState.value.gameState
        if (st.status != RoomStatus.PLAYING) return
        val winnerCode = if (loserColor == DamaColor.WHITE) 2 else 1
        val finished = st.copy(
            whiteTimeLeftMs = if (loserColor == DamaColor.WHITE) 0L else st.whiteTimeLeftMs,
            blackTimeLeftMs = if (loserColor == DamaColor.BLACK) 0L else st.blackTimeLeftMs,
            status = RoomStatus.FINISHED,
            winner = winnerCode,
            winReason = DamaWinReason.TIMEOUT
        )
        when (st.connectionMode) {
            ConnectionMode.OFFLINE_BOT -> {
                botJob?.cancel()
                _uiState.update { cur -> applyTurnAnalysis(cur.copy(gameState = finished, isBotThinking = false)) }
            }
            ConnectionMode.CLOUD_FIRESTORE -> {
                if (st.localRole == PlayerRole.HOST || st.localRole == PlayerRole.GUEST) {
                    _uiState.update { cur -> applyTurnAnalysis(cur.copy(gameState = finished)) }
                    viewModelScope.launch { damaRepo.pushGameplayState(finished) }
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
