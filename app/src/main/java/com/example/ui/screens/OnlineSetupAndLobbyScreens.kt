package com.example.ui.screens

import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.HourglassEmpty
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.data.onGoogleSignInClicked
import com.example.engine.PlayerRole
import com.example.ui.KoridorUiState
import com.example.ui.KoridorViewModel
import com.example.ui.components.SpectatorCountPill
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalBoardPalette

enum class GameMenuTab {
    BOT,
    ONLINE
}

/**
 * Shared crisp 2-tab segmented switcher used across Koridor, Satranç, and Türk Daması menus.
 */
@Composable
fun GameModeSegmentedTabs(
    selectedTab: GameMenuTab,
    onSelectTab: (GameMenuTab) -> Unit,
    tagPrefix: String,
    modifier: Modifier = Modifier
) {
    val palette = LocalBoardPalette.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = palette.cardSurface,
        border = BorderStroke(1.dp, palette.cardBorder)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            val botSelected = selectedTab == GameMenuTab.BOT
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onSelectTab(GameMenuTab.BOT) }
                    .testTag("${tagPrefix}_tab_bot"),
                shape = RoundedCornerShape(12.dp),
                color = if (botSelected) palette.accent else Color.Transparent
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        Icons.Filled.SmartToy,
                        contentDescription = null,
                        tint = if (botSelected) palette.onAccent else palette.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Yapay Zeka",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (botSelected) palette.onAccent else palette.textPrimary
                    )
                }
            }

            val onlineSelected = selectedTab == GameMenuTab.ONLINE
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onSelectTab(GameMenuTab.ONLINE) }
                    .testTag("${tagPrefix}_tab_online"),
                shape = RoundedCornerShape(12.dp),
                color = if (onlineSelected) palette.accent else Color.Transparent
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        Icons.Filled.Groups,
                        contentDescription = null,
                        tint = if (onlineSelected) palette.onAccent else palette.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Online",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (onlineSelected) palette.onAccent else palette.textPrimary
                    )
                }
            }
        }
    }
}

/**
 * Shared clean Online mode content for all 3 games (Auth gate + Create Room & WhatsApp Link + Join by Code).
 */
@Composable
fun SharedOnlineModeContent(
    gameLabel: String,
    sampleCode: String,
    displayName: String,
    signedInUid: String?,
    pendingDeepLinkRoomCode: String?,
    isBusy: Boolean,
    tagPrefix: String,
    timeSelectorContent: @Composable () -> Unit,
    onCreateRoom: () -> Unit,
    onJoinCloudRoom: (String) -> Unit,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit
) {
    val palette = LocalBoardPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    var isSigningIn by remember { mutableStateOf(false) }
    var roomCodeInput by remember { mutableStateOf("") }

    fun tag(base: String) = if (tagPrefix.isBlank()) base else "${tagPrefix}_$base"

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (!pendingDeepLinkRoomCode.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = palette.accentSoft,
                border = BorderStroke(1.5.dp, palette.accent)
            ) {
                Text(
                    text = "Davet linki algılandı (Oda: $pendingDeepLinkRoomCode). Google ile giriş yaptığında $gameLabel masasına otomatik katılacaksın.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textPrimary,
                    modifier = Modifier.padding(14.dp)
                )
            }
        }

        if (signedInUid.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = palette.cardSurfaceElevated,
                border = BorderStroke(1.5.dp, palette.accent)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        "Online Maç İçin Google Girişi",
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.textPrimary
                    )
                    Text(
                        "Oda kurmak ve katılmak için Google ile giriş yap. Masada \"$displayName\" adın görünür.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                    Button(
                        onClick = {
                            isSigningIn = true
                            onGoogleSignInClicked(
                                context = context,
                                credentialManager = credentialManager,
                                onAuthSuccess = {
                                    isSigningIn = false
                                    onAuthSuccess()
                                },
                                onAuthError = { msg ->
                                    isSigningIn = false
                                    onAuthError(msg)
                                },
                                scope = scope,
                                onAuthCancelled = { isSigningIn = false }
                            )
                        },
                        enabled = !isSigningIn,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.accent,
                            contentColor = palette.onAccent
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag(tag("google_sign_in_button"))
                    ) {
                        if (isSigningIn) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = palette.onAccent,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Text("Google ile Giriş Yap", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Create Online Room Card
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = palette.cardSurface,
            border = BorderStroke(1.dp, palette.cardBorder)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Filled.Timer, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
                    Text("Oyun Süresi", style = MaterialTheme.typography.titleSmall, color = palette.textPrimary)
                }

                timeSelectorContent()

                val canCreate = !signedInUid.isNullOrBlank()
                Button(
                    onClick = onCreateRoom,
                    enabled = canCreate && !isBusy,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.accent,
                        contentColor = palette.onAccent
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag(tag("create_room_button"))
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), color = palette.onAccent, strokeWidth = 2.dp)
                    } else {
                        Text("Yeni Oda & WhatsApp Linki Oluştur", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Join existing room by code or clipboard link
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = palette.cardSurface,
            border = BorderStroke(1.dp, palette.cardBorder)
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
                    Text(
                        "Oda Koduyla Katıl",
                        style = MaterialTheme.typography.titleSmall,
                        color = palette.textPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            val clipText = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                            val extracted = KoridorViewModel.extractRoomCodeFromInvite(clipText)
                            if (extracted.length >= 4) {
                                roomCodeInput = extracted
                                onJoinCloudRoom(extracted)
                            } else {
                                onAuthError("Panoda geçerli bir oda kodu bulunamadı.")
                            }
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.heightIn(min = 48.dp).testTag(tag("paste_join_code_button"))
                    ) {
                        Icon(Icons.Filled.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Yapıştır", style = MaterialTheme.typography.labelMedium)
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = roomCodeInput,
                        onValueChange = { if (it.length <= 10) roomCodeInput = it.uppercase() },
                        placeholder = { Text("Örn. $sampleCode") },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag(tag("join_room_code_input"))
                    )
                    Button(
                        onClick = { onJoinCloudRoom(roomCodeInput) },
                        enabled = roomCodeInput.length >= 4 && !isBusy,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.heightIn(min = 52.dp).testTag(tag("join_room_code_button"))
                    ) {
                        Text("Katıl")
                    }
                }
            }
        }
    }
}

@Composable
fun LobbyScreen(
    uiState: KoridorUiState,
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
            // Top bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack, modifier = Modifier.size(48.dp).testTag("lobby_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Odadan çık", tint = palette.textPrimary)
                    }
                    Column {
                        Text("Bekleme Odası", style = MaterialTheme.typography.headlineSmall, color = palette.textPrimary)
                        Text(
                            "${st.connectionMode.labelTr} • ${st.timeControl.labelTr}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary
                        )
                    }
                }
                SpectatorCountPill(count = st.spectatorCount)
            }

            // Ready Button at top
            if (st.localRole != PlayerRole.SPECTATOR) {
                Button(
                    onClick = onToggleReady,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (myReady) palette.cardSurfaceElevated else palette.accent,
                        contentColor = if (myReady) palette.textPrimary else palette.onAccent
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp).testTag("lobby_ready_button")
                ) {
                    Text(
                        text = if (myReady) "Hazırsın ✓ (İptal Etmek İçin Dokun)" else "Hazırım! Oyunu Başlat",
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
                                text = "Arkadaşın bu linke tıkladığında oda kodu girmeden tarayıcıda doğrudan maça katılır.",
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
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("share_whatsapp_button")
                        ) {
                            Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("WhatsApp'tan Link Gönder", fontWeight = FontWeight.Bold)
                        }

                        OutlinedButton(
                            onClick = onCopyLink,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.heightIn(min = 48.dp).testTag("copy_link_button")
                        ) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = "Kopyala", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            // Two Player Ready Seats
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
                        "İlk katılan kişi rakibin olur; ikiniz de Hazır verdiğinde maç başlar.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary
                    )

                    LobbySeatRow(
                        label = "1. Oyuncu (Ev Sahibi)",
                        playerName = st.hostName,
                        isReady = st.hostReady,
                        isOccupied = true
                    )

                    LobbySeatRow(
                        label = "2. Oyuncu (Tarayıcı / Misafir)",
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
private fun LobbySeatRow(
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
                    tint = if (isReady) Color(0xFF35C784) else palette.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = if (isReady) "Hazır" else "Bekliyor",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isReady) Color(0xFF35C784) else palette.textSecondary
                )
            }
        }
    }
}
