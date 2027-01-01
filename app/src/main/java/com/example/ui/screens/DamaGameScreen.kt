package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.dama.DamaColor
import com.example.dama.DamaEngine
import com.example.dama.DamaGameState
import com.example.dama.DamaTimeControl
import com.example.dama.DamaUiState
import com.example.engine.ConnectionMode
import com.example.engine.PlayerRole
import com.example.engine.RoomStatus
import com.example.ui.components.DamaBoardCanvas
import com.example.ui.components.QuickEmojiReactionBar
import com.example.ui.components.SpectatorCountPill
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalBoardPalette

@Composable
fun DamaGameScreen(
    uiState: DamaUiState,
    onLeaveGame: () -> Unit,
    onSquareTap: (Int, Int) -> Unit,
    onPieceDragStart: (Int, Int) -> Boolean,
    onPieceDragDrop: (Int, Int, Int, Int) -> Unit,
    onSendEmoji: (String) -> Unit,
    onRequestRematch: () -> Unit,
    onResign: () -> Unit,
    onShareSpectatorLink: () -> Unit
) {
    val palette = LocalBoardPalette.current
    val st = uiState.gameState
    val is3d = uiState.prefs.is3dBoardEnabled
    var showExitConfirm by remember { mutableStateOf(false) }
    var showResignConfirm by remember { mutableStateOf(false) }

    BackHandler {
        if (st.status == RoomStatus.PLAYING && st.localRole != PlayerRole.SPECTATOR) {
            showExitConfirm = true
        } else {
            onLeaveGame()
        }
    }

    val flip = st.myColor == DamaColor.BLACK
    val topColor = if (flip) DamaColor.WHITE else DamaColor.BLACK
    val bottomColor = if (flip) DamaColor.BLACK else DamaColor.WHITE

    val summary = remember(uiState.displayedBoard) { DamaEngine.countPieces(uiState.displayedBoard) }
    val topTotal = if (topColor == DamaColor.WHITE) summary.whiteTotal else summary.blackTotal
    val topKings = if (topColor == DamaColor.WHITE) summary.whiteKings else summary.blackKings
    val botTotal = if (bottomColor == DamaColor.WHITE) summary.whiteTotal else summary.blackTotal
    val botKings = if (bottomColor == DamaColor.WHITE) summary.whiteKings else summary.blackKings

    val topName = if (topColor == DamaColor.WHITE) st.whitePlayerName else st.blackPlayerName
    val botName = if (bottomColor == DamaColor.WHITE) st.whitePlayerName else st.blackPlayerName
    val topTime = if (topColor == DamaColor.WHITE) uiState.displayWhiteTimeMs else uiState.displayBlackTimeMs
    val botTime = if (bottomColor == DamaColor.WHITE) uiState.displayWhiteTimeMs else uiState.displayBlackTimeMs

    val topActive = st.status == RoomStatus.PLAYING && st.currentTurn == topColor
    val botActive = st.status == RoomStatus.PLAYING && st.currentTurn == bottomColor

    val isForcedCapture = st.isMyTurn && uiState.mandatoryCaptureCount > 0
    val turnBannerText = when {
        st.status == RoomStatus.FINISHED -> ""
        uiState.isBotThinking -> "Dama botu düşünüyor..."
        st.localRole == PlayerRole.SPECTATOR -> "Canlı İzleme • Sıra: ${st.currentTurn.labelTr}"
        uiState.isMidMultiCapture -> "Çoklu Atlama Devam Ediyor — İşaretli kareye sürükle veya dokun!"
        isForcedCapture -> "Zorunlu Yeme! En fazla (${uiState.mandatoryCaptureCount}) taş yiyen hamleyi yap."
        st.isMyTurn -> "Sıra Sende (${st.currentTurn.labelTr}) — Taşı sürükle veya dokun."
        else -> "Rakibin hamlesi bekleniyor..."
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(palette.screenBgTop, palette.screenBgBottom)))
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            val isWideLayout = maxWidth >= 680.dp || (maxWidth > maxHeight && maxWidth >= 560.dp)

            if (isWideLayout) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier.weight(1.15f).fillMaxHeight(),
                        contentAlignment = Alignment.Center
                    ) {
                        DamaBoardCanvas(
                            gameState = st,
                            displayedBoard = uiState.displayedBoard,
                            selectedSquare = uiState.selectedSquare,
                            legalNextTargets = uiState.legalNextTargets,
                            forcedSourceSquares = if (uiState.isMidMultiCapture) emptySet() else uiState.forcedSourceSquares,
                            isMandatoryCapture = uiState.mandatoryCaptureCount > 0,
                            floatingReactions = uiState.floatingReactions,
                            is3dEnabled = is3d,
                            onSquareTap = onSquareTap,
                            onPieceDragStart = onPieceDragStart,
                            onPieceDragDrop = onPieceDragDrop,
                            modifier = Modifier.padding(4.dp)
                        )
                    }

                    Column(
                        modifier = Modifier
                            .weight(0.85f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                            .padding(vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        DamaTopActionBar(
                            connectionMode = st.connectionMode,
                            spectatorCount = st.spectatorCount,
                            is3dEnabled = is3d,
                            onBack = {
                                if (st.status == RoomStatus.PLAYING && st.localRole != PlayerRole.SPECTATOR) showExitConfirm = true
                                else onLeaveGame()
                            },
                            onShareLink = onShareSpectatorLink
                        )

                        DamaPlayerHudCard(
                            name = topName,
                            color = topColor,
                            subtitle = "(${topColor.labelTr})",
                            totalPieces = topTotal,
                            kingCount = topKings,
                            timeLeftMs = topTime,
                            timeControl = st.timeControl,
                            isActiveTurn = topActive
                        )

                        DamaPlayerHudCard(
                            name = botName,
                            color = bottomColor,
                            subtitle = if (st.localRole == PlayerRole.SPECTATOR) "(${bottomColor.labelTr})" else "(Sen • ${bottomColor.labelTr})",
                            totalPieces = botTotal,
                            kingCount = botKings,
                            timeLeftMs = botTime,
                            timeControl = st.timeControl,
                            isActiveTurn = botActive
                        )

                        if (turnBannerText.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = palette.accentSoft
                            ) {
                                Text(
                                    text = turnBannerText,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = palette.accent,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                        }

                        if (st.status == RoomStatus.FINISHED) {
                            DamaVictoryRematchCard(
                                gameState = st,
                                onRequestRematch = onRequestRematch,
                                onBackHome = onLeaveGame
                            )
                        } else if (st.localRole != PlayerRole.SPECTATOR) {
                            OutlinedButton(
                                onClick = { showResignConfirm = true },
                                border = BorderStroke(1.dp, palette.previewInvalid.copy(alpha = 0.55f)),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("dama_resign_button")
                            ) {
                                Icon(Icons.Filled.Flag, contentDescription = null, tint = palette.previewInvalid, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Oyundan Çekil", color = palette.previewInvalid)
                            }
                        }

                        Text("Hızlı Emoji Tepkisi", style = MaterialTheme.typography.labelMedium, color = palette.textSecondary)
                        QuickEmojiReactionBar(onEmojiTap = onSendEmoji)
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    DamaTopActionBar(
                        connectionMode = st.connectionMode,
                        spectatorCount = st.spectatorCount,
                        is3dEnabled = is3d,
                        onBack = {
                            if (st.status == RoomStatus.PLAYING && st.localRole != PlayerRole.SPECTATOR) showExitConfirm = true
                            else onLeaveGame()
                        },
                        onShareLink = onShareSpectatorLink
                    )

                    DamaPlayerHudCard(
                        name = topName,
                        color = topColor,
                        subtitle = "(${topColor.labelTr})",
                        totalPieces = topTotal,
                        kingCount = topKings,
                        timeLeftMs = topTime,
                        timeControl = st.timeControl,
                        isActiveTurn = topActive
                    )

                    DamaBoardCanvas(
                        gameState = st,
                        displayedBoard = uiState.displayedBoard,
                        selectedSquare = uiState.selectedSquare,
                        legalNextTargets = uiState.legalNextTargets,
                        forcedSourceSquares = if (uiState.isMidMultiCapture) emptySet() else uiState.forcedSourceSquares,
                        isMandatoryCapture = uiState.mandatoryCaptureCount > 0,
                        floatingReactions = uiState.floatingReactions,
                        is3dEnabled = is3d,
                        onSquareTap = onSquareTap,
                        onPieceDragStart = onPieceDragStart,
                        onPieceDragDrop = onPieceDragDrop,
                        modifier = Modifier.fillMaxWidth()
                    )

                    DamaPlayerHudCard(
                        name = botName,
                        color = bottomColor,
                        subtitle = if (st.localRole == PlayerRole.SPECTATOR) "(${bottomColor.labelTr})" else "(Sen • ${bottomColor.labelTr})",
                        totalPieces = botTotal,
                        kingCount = botKings,
                        timeLeftMs = botTime,
                        timeControl = st.timeControl,
                        isActiveTurn = botActive
                    )

                    if (turnBannerText.isNotBlank()) {
                        Text(
                            text = turnBannerText,
                            style = MaterialTheme.typography.labelLarge,
                            color = palette.accent,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)
                        )
                    }

                    if (st.status == RoomStatus.FINISHED) {
                        DamaVictoryRematchCard(
                            gameState = st,
                            onRequestRematch = onRequestRematch,
                            onBackHome = onLeaveGame
                        )
                    }

                    QuickEmojiReactionBar(onEmojiTap = onSendEmoji)

                    if (st.status == RoomStatus.PLAYING && st.localRole != PlayerRole.SPECTATOR) {
                        TextButton(
                            onClick = { showResignConfirm = true },
                            modifier = Modifier.testTag("dama_resign_button")
                        ) {
                            Icon(Icons.Filled.Flag, contentDescription = null, tint = palette.previewInvalid, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Oyundan Çekil", color = palette.previewInvalid)
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }

    if (showExitConfirm) {
        AlertDialog(
            onDismissRequest = { showExitConfirm = false },
            title = { Text("Maçtan Çıkılsın mı?") },
            text = { Text("Devam eden dama maçından ayrılmak istediğine emin misin?") },
            confirmButton = {
                Button(
                    onClick = {
                        showExitConfirm = false
                        onLeaveGame()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.previewInvalid, contentColor = Color.White)
                ) { Text("Evet, Çık") }
            },
            dismissButton = {
                TextButton(onClick = { showExitConfirm = false }) { Text("Devam Et") }
            }
        )
    }

    if (showResignConfirm) {
        AlertDialog(
            onDismissRequest = { showResignConfirm = false },
            title = { Text("Oyundan Çekil") },
            text = { Text("Teslim olmak istediğine emin misin? Rakibin galip sayılacak.") },
            confirmButton = {
                Button(
                    onClick = {
                        showResignConfirm = false
                        onResign()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.previewInvalid, contentColor = Color.White)
                ) { Text("Çekil") }
            },
            dismissButton = {
                TextButton(onClick = { showResignConfirm = false }) { Text("Vazgeç") }
            }
        )
    }
}

@Composable
private fun DamaTopActionBar(
    connectionMode: ConnectionMode,
    spectatorCount: Int,
    is3dEnabled: Boolean,
    onBack: () -> Unit,
    onShareLink: () -> Unit
) {
    val palette = LocalBoardPalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, modifier = Modifier.size(48.dp).testTag("dama_game_back_button")) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Çık", tint = palette.textPrimary)
            }
            if (connectionMode != ConnectionMode.OFFLINE_BOT) {
                SpectatorCountPill(count = spectatorCount)
            } else {
                Text(
                    "Türk Daması • Yapay Zeka",
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.textPrimary,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (is3dEnabled) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = palette.accentSoft
                ) {
                    Text(
                        text = "3B",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = palette.accent,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
            if (connectionMode != ConnectionMode.OFFLINE_BOT) {
                IconButton(
                    onClick = onShareLink,
                    modifier = Modifier.size(48.dp).testTag("dama_share_live_spectator_button")
                ) {
                    Icon(Icons.Filled.Share, contentDescription = "Canlı izleme linki paylaş", tint = palette.accent)
                }
            }
        }
    }
}

@Composable
private fun DamaPlayerHudCard(
    name: String,
    color: DamaColor,
    subtitle: String,
    totalPieces: Int,
    kingCount: Int,
    timeLeftMs: Long,
    timeControl: DamaTimeControl,
    isActiveTurn: Boolean
) {
    val palette = LocalBoardPalette.current
    val isLowTime = timeControl != DamaTimeControl.UNLIMITED && timeLeftMs <= 20_000L

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = if (isActiveTurn) palette.cardSurfaceElevated else palette.cardSurface,
        border = BorderStroke(
            width = if (isActiveTurn) 2.dp else 1.dp,
            color = if (isActiveTurn) palette.accent else palette.cardBorder
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(if (color == DamaColor.WHITE) palette.chessWhiteFill else palette.chessBlackFill)
                        .border(
                            1.8.dp,
                            if (color == DamaColor.WHITE) palette.chessWhiteStroke else palette.chessBlackStroke,
                            CircleShape
                        )
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = name,
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.textSecondary,
                            maxLines = 1
                        )
                    }
                    val pieceSummary = buildString {
                        append("$totalPieces Taş")
                        if (kingCount > 0) append(" • $kingCount Dama")
                    }
                    Text(
                        text = pieceSummary,
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textSecondary,
                        maxLines = 1
                    )
                }
            }

            Spacer(Modifier.width(8.dp))

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (isLowTime) palette.previewInvalid.copy(alpha = 0.22f)
                else palette.screenBgBottom.copy(alpha = 0.65f)
            ) {
                Text(
                    text = formatDamaClock(timeLeftMs, timeControl),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isLowTime) palette.previewInvalid else palette.textPrimary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
    }
}

@Composable
private fun DamaVictoryRematchCard(
    gameState: DamaGameState,
    onRequestRematch: () -> Unit,
    onBackHome: () -> Unit
) {
    val palette = LocalBoardPalette.current
    val headline = when (gameState.winner) {
        1 -> "${gameState.whitePlayerName} (Beyaz) Kazandı!"
        2 -> "${gameState.blackPlayerName} (Siyah) Kazandı!"
        3 -> "Beraberlik!"
        else -> "Maç Bitti"
    }
    val iRequested = when (gameState.localRole) {
        PlayerRole.HOST -> gameState.rematchHostRequested
        PlayerRole.GUEST -> gameState.rematchGuestRequested
        PlayerRole.SPECTATOR -> false
    }
    val oppRequested = when (gameState.localRole) {
        PlayerRole.HOST -> gameState.rematchGuestRequested
        PlayerRole.GUEST -> gameState.rematchHostRequested
        PlayerRole.SPECTATOR -> false
    }

    Surface(
        modifier = Modifier.fillMaxWidth().testTag("dama_victory_rematch_card"),
        shape = RoundedCornerShape(18.dp),
        color = palette.cardSurfaceElevated,
        border = BorderStroke(2.dp, palette.accent)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.EmojiEvents,
                contentDescription = "Maç Sonucu",
                tint = palette.accent,
                modifier = Modifier.size(34.dp)
            )
            Text(
                text = headline,
                style = MaterialTheme.typography.headlineSmall,
                color = palette.textPrimary,
                textAlign = TextAlign.Center
            )
            Text(
                text = "${gameState.winReason.labelTr} • ${gameState.moveCount} hamle",
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textSecondary
            )

            if (gameState.localRole != PlayerRole.SPECTATOR) {
                if (oppRequested && !iRequested) {
                    Text(
                        text = "Rakibin rövanş istiyor!",
                        style = MaterialTheme.typography.labelLarge,
                        color = palette.accent
                    )
                }
                Button(
                    onClick = onRequestRematch,
                    enabled = !iRequested,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("dama_rematch_button")
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        when {
                            iRequested -> "Rakibin Rövanş Onayı Bekleniyor..."
                            oppRequested -> "Rövanşı Kabul Et! (Renkler Değişir)"
                            else -> "Tekrar Oyna (Rövanş)"
                        }
                    )
                }
            } else {
                Text(
                    text = "Oyuncular rövanş başlatırsa canlı yayın otomatik devam eder.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary,
                    textAlign = TextAlign.Center
                )
            }

            OutlinedButton(
                onClick = onBackHome,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("dama_finish_back_home_button")
            ) {
                Text("Dama Menüsüne Dön")
            }
        }
    }
}

private fun formatDamaClock(ms: Long, timeControl: DamaTimeControl): String {
    if (timeControl == DamaTimeControl.UNLIMITED) return "∞"
    val totalSeconds = ((ms.coerceAtLeast(0L) + 999L) / 1000L).toInt()
    val min = totalSeconds / 60
    val sec = totalSeconds % 60
    return "%02d:%02d".format(min, sec)
}
