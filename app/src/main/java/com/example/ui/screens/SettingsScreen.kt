package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.BuildConfig
import com.example.R
import com.example.data.onGoogleSignInClicked
import com.example.data.signOutGoogle
import com.example.engine.BoardTheme
import com.example.ui.KoridorUiState
import com.example.ui.theme.KoridorPalettes
import com.example.ui.theme.LocalBoardPalette

@Composable
fun SettingsScreen(
    uiState: KoridorUiState,
    onBack: () -> Unit,
    onSaveDisplayName: (String) -> Unit,
    onSelectTheme: (BoardTheme) -> Unit,
    onToggle3dBoard: (Boolean) -> Unit,
    onSaveHostedWebUrl: (String) -> Unit,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    onSignedOut: () -> Unit
) {
    BackHandler(onBack = onBack)
    val palette = LocalBoardPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var nameDraft by remember(uiState.prefs.displayName) { mutableStateOf(uiState.prefs.displayName) }
    var webUrlDraft by remember(uiState.prefs.hostedWebBaseUrl) { mutableStateOf(uiState.prefs.hostedWebBaseUrl) }
    var isSigningIn by remember { mutableStateOf(false) }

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
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack, modifier = Modifier.size(48.dp).testTag("settings_back_button")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Geri", tint = palette.textPrimary)
                }
                Spacer(Modifier.width(4.dp))
                Column {
                    Text("Ayarlar", style = MaterialTheme.typography.headlineMedium, color = palette.textPrimary)
                    Text(
                        "Tema, 3B masa görünümü ve hesap tercihleri",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                }
            }

            // 1. Clean 3-Theme Selector (Settings-Only!)
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = palette.cardSurface,
                border = BorderStroke(1.dp, palette.cardBorder)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.Palette, contentDescription = null, tint = palette.accent, modifier = Modifier.size(20.dp))
                        Column {
                            Text("Uygulama Teması", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                            Text(
                                "Tüm ekranlar ve 3 oyun tahtası seçtiğin temaya uyarlanır.",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textSecondary
                            )
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        BoardTheme.entries.forEach { theme ->
                            val p = KoridorPalettes.forTheme(theme)
                            val isSelected = theme == uiState.prefs.selectedTheme
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 64.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable { onSelectTheme(theme) }
                                    .testTag("settings_theme_${theme.name.lowercase()}"),
                                shape = RoundedCornerShape(16.dp),
                                color = if (isSelected) palette.accentSoft else palette.cardSurfaceElevated,
                                border = BorderStroke(
                                    width = if (isSelected) 2.dp else 1.dp,
                                    color = if (isSelected) palette.accent else palette.cardBorder
                                )
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        // Clean 3-color preview swatch
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = p.screenBgTop,
                                            border = BorderStroke(1.dp, p.cardBorder)
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(6.dp),
                                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Box(
                                                    Modifier
                                                        .size(16.dp)
                                                        .clip(CircleShape)
                                                        .background(p.accent)
                                                )
                                                Box(
                                                    Modifier
                                                        .size(16.dp)
                                                        .clip(RoundedCornerShape(4.dp))
                                                        .background(p.chessLight)
                                                        .border(0.8.dp, p.cardBorder, RoundedCornerShape(4.dp))
                                                )
                                                Box(
                                                    Modifier
                                                        .size(16.dp)
                                                        .clip(RoundedCornerShape(4.dp))
                                                        .background(p.chessDark)
                                                )
                                            }
                                        }

                                        Column {
                                            Text(
                                                text = theme.displayNameTr,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = palette.textPrimary
                                            )
                                            Text(
                                                text = theme.subtitleTr,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = palette.textSecondary
                                            )
                                        }
                                    }

                                    if (isSelected) {
                                        Icon(
                                            Icons.Filled.CheckCircle,
                                            contentDescription = "Seçili tema",
                                            tint = palette.accent,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 2. FPS-Friendly 3D Board Mode Toggle (Default 2D / OFF)
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = palette.cardSurface,
                border = BorderStroke(
                    width = if (uiState.prefs.is3dBoardEnabled) 1.5.dp else 1.dp,
                    color = if (uiState.prefs.is3dBoardEnabled) palette.accent else palette.cardBorder
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onToggle3dBoard(!uiState.prefs.is3dBoardEnabled) }
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f).padding(end = 12.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = palette.accentSoft,
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Filled.ViewInAr,
                                    contentDescription = null,
                                    tint = palette.accent,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "3B Masa Görünümü",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = palette.textPrimary
                                )
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (uiState.prefs.is3dBoardEnabled) palette.accent else palette.cardSurfaceElevated
                                ) {
                                    Text(
                                        text = if (uiState.prefs.is3dBoardEnabled) "3B Açık" else "2B Varsayılan",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (uiState.prefs.is3dBoardEnabled) palette.onAccent else palette.textSecondary,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = "Sabit açılı perspektif 3B tahta ve gölgeli taşlar. Yüksek FPS için optimize edilmiştir.",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textSecondary
                            )
                        }
                    }

                    Switch(
                        checked = uiState.prefs.is3dBoardEnabled,
                        onCheckedChange = onToggle3dBoard,
                        modifier = Modifier.testTag("settings_3d_board_switch")
                    )
                }
            }

            // 3. Display Name Card
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = palette.cardSurface,
                border = BorderStroke(1.dp, palette.cardBorder)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.Person, contentDescription = null, tint = palette.accent, modifier = Modifier.size(20.dp))
                        Text("Oyundaki Kullanıcı Adın", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                    }
                    OutlinedTextField(
                        value = nameDraft,
                        onValueChange = { if (it.length <= 24) nameDraft = it },
                        singleLine = true,
                        label = { Text("Görünen ad") },
                        modifier = Modifier.fillMaxWidth().testTag("settings_name_input")
                    )
                    Button(
                        onClick = { onSaveDisplayName(nameDraft) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("settings_save_name_button")
                    ) {
                        Text("Adı Kaydet")
                    }
                }
            }

            // 4. Google Cloud Account Card
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = palette.cardSurface,
                border = BorderStroke(1.dp, palette.cardBorder)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.CloudDone, contentDescription = null, tint = palette.accent, modifier = Modifier.size(20.dp))
                        Text("Bulut Hesabı", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                    }
                    if (!uiState.signedInUid.isNullOrBlank()) {
                        Text(
                            "Bağlı hesap: ${uiState.signedInEmail ?: uiState.signedInUid}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary
                        )
                        OutlinedButton(
                            onClick = {
                                signOutGoogle(credentialManager, scope, onSignOutComplete = onSignedOut)
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("settings_sign_out_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Google Oturumunu Kapat")
                        }
                    } else {
                        Text(
                            "Online maçlar için Google hesabınla oturum açabilirsin.",
                            style = MaterialTheme.typography.bodyMedium,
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
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("settings_google_sign_in_button")
                        ) {
                            if (isSigningIn) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            } else {
                                Text("Google ile Giriş Yap")
                            }
                        }
                    }
                }
            }

            // 5. Cloud Hosted Web URL Card (WhatsApp Invite Base Link — Preserved Intact)
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = palette.cardSurface,
                border = BorderStroke(1.dp, palette.cardBorder)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.Link, contentDescription = null, tint = palette.accent, modifier = Modifier.size(20.dp))
                        Text("Bulut Tarayıcı Link Adresi", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                    }
                    Text(
                        "Varsayılan olarak ${com.example.ui.KoridorViewModel.DEFAULT_CLOUD_WEB_BASE_URL} adresi kullanılır. Boş bırakırsan varsayılan adres geçerli olur.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                    OutlinedTextField(
                        value = webUrlDraft,
                        onValueChange = { if (it.length <= 300) webUrlDraft = it },
                        singleLine = true,
                        placeholder = { Text(com.example.ui.KoridorViewModel.DEFAULT_CLOUD_WEB_BASE_URL) },
                        label = { Text("Özel web adresi (opsiyonel)") },
                        modifier = Modifier.fillMaxWidth().testTag("settings_web_url_input")
                    )
                    Button(
                        onClick = { onSaveHostedWebUrl(webUrlDraft) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("settings_save_url_button")
                    ) {
                        Text("Web Adresini Kaydet")
                    }
                }
            }

            Spacer(Modifier.height(4.dp))
            Text(
                text = "WorldGame • ${stringResource(R.string.app_version_label, BuildConfig.VERSION_NAME)}",
                style = MaterialTheme.typography.labelMedium,
                color = palette.textSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp)
                    .testTag("settings_version_text")
            )
        }
    }
}
