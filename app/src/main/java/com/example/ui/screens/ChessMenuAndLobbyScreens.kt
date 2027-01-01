package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.HourglassEmpty
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.chess.ChessTimeControl
import com.example.chess.ChessUiState
import com.example.engine.BotDifficulty
import com.example.engine.PlayerRole
import com.example.ui.components.SpectatorCountPill
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalBoardPalette

@Composable
fun ChessHomeScreen(
    uiState: ChessUiState,
    initialOnlineTab: Boolean = false,
    onBackToHub: () -> Unit,
    onSelectTimeControl: (ChessTimeControl) -> Unit,
    onSelectBotDifficulty: (BotDifficulty) -> Unit,
    onStartBotGame: (BotDifficulty, ChessTimeControl) -> Unit,
    onCreateOnlineRoom: () -> Unit,
    onJoinCloudRoom: (String) -> Unit,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    onOpenSettings: () -> Unit
) {
    BackHandler(onBack = onBackToHub)
    val palette = LocalBoardPalette.current
    var selectedTab by remember(initialOnlineTab) {
        mutableStateOf(
            if (initialOnlineTab || !uiState.pendingDeepLinkRoomCode.isNullOrBlank()) GameMenuTab.ONLINE
            else GameMenuTab.BOT
        )
    }

    LaunchedEffect(uiState.pendingDeepLinkRoomCode) {
        if (!uiState.pendingDeepLinkRoomCode.isNullOrBlank()) {
            selectedTab = GameMenuTab.ONLINE
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(palette.screenBgTop, palette.screenBgBottom)))
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Clean Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    IconButton(
                        onClick = onBackToHub,
                        modifier = Modifier.size(48.dp).testTag("chess_back_to_hub_button")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "WorldGame ana menüye dön",
                            tint = palette.textPrimary
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                    Column {
                        Text(
                            text = "Satranç",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = palette.textPrimary,
                            maxLines = 1
                        )
                        Text(
                            text = "8×8 Klasik Strateji & Zeka Düellosu",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary
                        )
                    }
                }

                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.size(48.dp).testTag("chess_open_settings_button")
                ) {
                    Icon(
                        Icons.Filled.Settings,
                        contentDescription = "Ayarlar",
                        tint = palette.textPrimary
                    )
                }
            }

            // Crisp 2-Tab Mode Switcher: Yapay Zeka | Online
            GameModeSegmentedTabs(
                selectedTab = selectedTab,
                onSelectTab = { selectedTab = it },
                tagPrefix = "chess"
            )

            if (selectedTab == GameMenuTab.BOT) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = palette.cardSurface,
                    border = BorderStroke(1.dp, palette.cardBorder)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text(
                            text = "Zorluk Seviyesi",
                            style = MaterialTheme.typography.titleSmall,
                            color = palette.textPrimary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            BotDifficulty.entries.forEach { diff ->
                                FilterChip(
                                    selected = diff == uiState.selectedBotDifficulty,
                                    onClick = { onSelectBotDifficulty(diff) },
                                    label = { Text(diff.labelTr) },
                                    modifier = Modifier.weight(1f).testTag("chess_bot_diff_${diff.name.lowercase()}")
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Filled.Timer, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
                            Text(
                                text = "Oyun Süresi",
                                style = MaterialTheme.typography.titleSmall,
                                color = palette.textPrimary
                            )
                        }
                        ChessTimeControlChipGrid(
                            selected = uiState.selectedTimeControl,
                            onSelect = onSelectTimeControl,
                            tagPrefix = "chess_bot_time"
                        )

                        Spacer(Modifier.height(2.dp))
                        Button(
                            onClick = { onStartBotGame(uiState.selectedBotDifficulty, uiState.selectedTimeControl) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.accent,
                                contentColor = palette.onAccent
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("chess_start_bot_button")
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Maça Başla", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            } else {
                SharedOnlineModeContent(
                    gameLabel = "Satranç",
                    sampleCode = "S4K8NP",
                    displayName = uiState.prefs.displayName,
                    signedInUid = uiState.signedInUid,
                    pendingDeepLinkRoomCode = uiState.pendingDeepLinkRoomCode,
                    isBusy = uiState.isBusy,
                    tagPrefix = "chess",
                    timeSelectorContent = {
                        ChessTimeControlChipGrid(
                            selected = uiState.selectedTimeControl,
                            onSelect = onSelectTimeControl,
                            tagPrefix = "chess_online_time"
                        )
                    },
                    onCreateRoom = onCreateOnlineRoom,
                    onJoinCloudRoom = onJoinCloudRoom,
                    onAuthSuccess = onAuthSuccess,
                    onAuthError = onAuthError
                )
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun ChessTimeControlChipGrid(
    selected: ChessTimeControl,
    onSelect: (ChessTimeControl) -> Unit,
    tagPrefix: String
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(ChessTimeControl.THREE_MIN, ChessTimeControl.FIVE_MIN).forEach { tc ->
                FilterChip(
                    selected = tc == selected,
                    onClick = { onSelect(tc) },
                    label = { Text(tc.labelTr) },
                    modifier = Modifier.weight(1f).testTag("${tagPrefix}_${tc.seconds}")
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(ChessTimeControl.TEN_MIN, ChessTimeControl.UNLIMITED).forEach { tc ->
                FilterChip(
                    selected = tc == selected,
                    onClick = { onSelect(tc) },
                    label = { Text(tc.labelTr) },
                    modifier = Modifier.weight(1f).testTag("${tagPrefix}_${tc.seconds}")
                )
            }
        }
    }
}

@Composable
fun ChessLobbyScreen(
    uiState: ChessUiState,
    onBack: () -> Unit,
    onToggleReady: () -> Unit,
    onShareWhatsApp: () -> Unit,
    onCopyLink: () -> Unit
) {
    BackHandler(onBack = onBack)
    val palette = LocalBoardPalette.current
    val st = uiState.gameState
    val myReady = if (st.localRole == PlayerRole.HOST) st.hostReady else st.guestReady

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(palette.screenBgTop, palette.screenBgBottom)))
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack, modifier = Modifier.size(48.dp).testTag("chess_lobby_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Odadan çık", tint = palette.textPrimary)
                    }
                    Column {
                        Text("Satranç Bekleme Odası", style = MaterialTheme.typography.headlineSmall, color = palette.textPrimary)
                        Text(
                            "${st.connectionMode.labelTr} • ${st.timeControl.labelTr}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary
                        )
                    }
                }
                SpectatorCountPill(count = st.spectatorCount)
            }

            if (st.localRole != PlayerRole.SPECTATOR) {
                Button(
                    onClick = onToggleReady,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (myReady) palette.cardSurfaceElevated else palette.accent,
                        contentColor = if (myReady) palette.textPrimary else palette.onAccent
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp).testTag("chess_lobby_ready_button")
                ) {
                    Text(
                        text = if (myReady) "Hazırsın ✓ (İptal Etmek İçin Dokun)" else "Hazırım! Maçı Başlat",
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Invite & WhatsApp Share Card (100% preserved WhatsApp link format)
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = palette.cardSurfaceElevated,
                border = BorderStroke(1.5.dp, palette.accent.copy(alpha = 0.7f))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Arkadaşını Davet Et", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = palette.screenBgBottom
                        ) {
                            Text(
                                text = "KOD: ${st.roomCode}",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                color = palette.accent,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = palette.screenBgBottom.copy(alpha = 0.7f)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = st.shareUrl,
                                fontFamily = JetBrainsMonoFontFamily,
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Arkadaşın bu linke tıkladığında oda kodu girmeden tarayıcıda doğrudan satranç masasına katılır.",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textSecondary
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onShareWhatsApp,
                            enabled = !uiState.isBusy,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF25D366),
                                contentColor = Color(0xFF0A2414)
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("chess_share_whatsapp_button")
                        ) {
                            Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("WhatsApp'tan Link Gönder", fontWeight = FontWeight.Bold)
                        }

                        OutlinedButton(
                            onClick = onCopyLink,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.heightIn(min = 48.dp).testTag("chess_copy_link_button")
                        ) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = "Kopyala", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = palette.cardSurface,
                border = BorderStroke(1.dp, palette.cardBorder)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Masadaki Oyuncular (2 Kişilik)", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                    Text(
                        "Ev sahibi Beyaz, misafir Siyah taşlarla başlar; rövanşlarda renkler otomatik değişir.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary
                    )

                    ChessLobbySeatRow(
                        label = "Beyaz Taşlar (Ev Sahibi)",
                        playerName = st.hostName,
                        isReady = st.hostReady,
                        isOccupied = true
                    )

                    ChessLobbySeatRow(
                        label = "Siyah Taşlar (Misafir)",
                        playerName = st.guestName.ifBlank { "Linkten katılım bekleniyor..." },
                        isReady = st.guestReady,
                        isOccupied = st.guestName.isNotBlank()
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun ChessLobbySeatRow(
    label: String,
    playerName: String,
    isReady: Boolean,
    isOccupied: Boolean
) {
    val palette = LocalBoardPalette.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = palette.screenBgBottom.copy(alpha = 0.5f),
        border = BorderStroke(1.dp, if (isReady) Color(0xFF2D9C6A) else palette.cardBorder)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.labelMedium, color = palette.textSecondary)
                Text(
                    playerName,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (isOccupied) palette.textPrimary else palette.textSecondary
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(
                    imageVector = if (isReady) Icons.Filled.CheckCircle else Icons.Filled.HourglassEmpty,
                    contentDescription = null,
                    tint = if (isReady) Color(0xFF2D9C6A) else palette.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = if (isReady) "Hazır" else "Bekliyor",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isReady) Color(0xFF2D9C6A) else palette.textSecondary
                )
            }
        }
    }
}
