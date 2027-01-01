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
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.engine.BotDifficulty
import com.example.engine.TimeControl
import com.example.ui.KoridorUiState
import com.example.ui.theme.LocalBoardPalette

@Composable
fun HomeScreen(
    uiState: KoridorUiState,
    initialOnlineTab: Boolean = false,
    onBackToHub: () -> Unit,
    onSelectTimeControl: (TimeControl) -> Unit,
    onSelectBotDifficulty: (BotDifficulty) -> Unit,
    onStartBotGame: (BotDifficulty, TimeControl) -> Unit,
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
                        modifier = Modifier.size(48.dp).testTag("koridor_back_to_hub_button")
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
                            text = "Koridor",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = palette.textPrimary,
                            maxLines = 1
                        )
                        Text(
                            text = "9×9 Strateji & Engel Düellosu",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary
                        )
                    }
                }

                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.size(48.dp).testTag("open_settings_button")
                ) {
                    Icon(Icons.Filled.Settings, contentDescription = "Ayarlar", tint = palette.textPrimary)
                }
            }

            // Crisp 2-Tab Mode Switcher: Yapay Zeka | Online
            GameModeSegmentedTabs(
                selectedTab = selectedTab,
                onSelectTab = { selectedTab = it },
                tagPrefix = "koridor"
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
                                    modifier = Modifier.weight(1f).testTag("bot_diff_${diff.name.lowercase()}")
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
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            TimeControl.entries.forEach { tc ->
                                FilterChip(
                                    selected = tc == uiState.selectedTimeControl,
                                    onClick = { onSelectTimeControl(tc) },
                                    label = { Text(tc.shortLabelTr) },
                                    modifier = Modifier.weight(1f).testTag("bot_time_${tc.seconds}")
                                )
                            }
                        }

                        Spacer(Modifier.height(2.dp))
                        Button(
                            onClick = { onStartBotGame(uiState.selectedBotDifficulty, uiState.selectedTimeControl) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.accent,
                                contentColor = palette.onAccent
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("start_bot_game_button")
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Maça Başla", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            } else {
                SharedOnlineModeContent(
                    gameLabel = "Koridor",
                    sampleCode = "K7M9XP",
                    displayName = uiState.prefs.displayName,
                    signedInUid = uiState.signedInUid,
                    pendingDeepLinkRoomCode = uiState.pendingDeepLinkRoomCode,
                    isBusy = uiState.isBusy,
                    tagPrefix = "",
                    timeSelectorContent = {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            TimeControl.entries.forEach { tc ->
                                FilterChip(
                                    selected = uiState.selectedTimeControl == tc,
                                    onClick = { onSelectTimeControl(tc) },
                                    label = { Text(tc.labelTr) },
                                    modifier = Modifier.weight(1f).testTag("online_time_${tc.seconds}")
                                )
                            }
                        }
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
