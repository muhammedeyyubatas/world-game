package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.BuildConfig
import com.example.R
import com.example.ui.theme.LocalBoardPalette

@Composable
fun WorldGameHubScreen(
    displayName: String,
    is3dBoardEnabled: Boolean,
    onUpdateDisplayName: (String) -> Unit,
    onOpenKoridor: () -> Unit,
    onOpenChess: () -> Unit,
    onOpenDama: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val palette = LocalBoardPalette.current
    var showNameDialog by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(palette.screenBgTop, palette.screenBgBottom)))
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            contentAlignment = Alignment.TopCenter
        ) {
            val isWide = maxWidth >= 680.dp
            val isUltraWide = maxWidth >= 900.dp

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 1040.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                // Clean, Airy Quick-Launch Header (zero theme clutter)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = "WorldGame",
                            style = MaterialTheme.typography.displaySmall,
                            color = palette.textPrimary,
                            maxLines = 1
                        )
                        Spacer(Modifier.height(4.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = palette.accentSoft,
                                modifier = Modifier.testTag("hub_version_badge")
                            ) {
                                Text(
                                    text = stringResource(R.string.app_version_label, BuildConfig.VERSION_NAME),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.accent,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                )
                            }
                            if (is3dBoardEnabled) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = palette.cardSurfaceElevated,
                                    border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.5f)),
                                    modifier = Modifier.testTag("hub_3d_badge")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            Icons.Filled.ViewInAr,
                                            contentDescription = "3B mod açık",
                                            tint = palette.accent,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Text(
                                            text = "3B",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = palette.textPrimary
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .clickable { showNameDialog = true }
                                .testTag("hub_username_pill"),
                            shape = RoundedCornerShape(999.dp),
                            color = palette.cardSurface,
                            border = BorderStroke(1.dp, palette.cardBorder)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    Icons.Filled.Person,
                                    contentDescription = "Kullanıcı adı",
                                    tint = palette.accent,
                                    modifier = Modifier.size(17.dp)
                                )
                                Text(
                                    text = displayName,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = palette.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Icon(
                                    Icons.Filled.Edit,
                                    contentDescription = "Adı düzenle",
                                    tint = palette.textSecondary,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = palette.cardSurface,
                            border = BorderStroke(1.dp, palette.cardBorder)
                        ) {
                            IconButton(
                                onClick = onOpenSettings,
                                modifier = Modifier.size(48.dp).testTag("hub_settings_button")
                            ) {
                                Icon(
                                    Icons.Filled.Settings,
                                    contentDescription = "Ayarlar",
                                    tint = palette.textPrimary
                                )
                            }
                        }
                    }
                }

                // Clean Quick-Launch Game Grid
                if (isUltraWide) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        QuickLaunchGameCard(
                            title = "Koridor",
                            subtitle = "9×9 labirentte engeller kur ve karşıya ulaş.",
                            tagText = "Strateji • 9×9",
                            ctaText = "Koridor Oyna",
                            ctaColor = palette.accent,
                            ctaContentColor = palette.onAccent,
                            artworkRes = R.drawable.img_game_koridor_1798228365357,
                            artworkDescription = "Koridor tahta oyunu görseli",
                            cardTag = "hub_koridor_card",
                            buttonTag = "open_koridor_button",
                            onClick = onOpenKoridor,
                            modifier = Modifier.weight(1f)
                        )
                        QuickLaunchGameCard(
                            title = "Satranç",
                            subtitle = "Klasik 8×8 zeka düellosu, sürükle ve oyna.",
                            tagText = "Klasik • 8×8",
                            ctaText = "Satranç Oyna",
                            ctaColor = palette.p2Base,
                            ctaContentColor = Color.White,
                            artworkRes = R.drawable.img_game_chess_1798228366174,
                            artworkDescription = "Satranç tahta oyunu görseli",
                            cardTag = "hub_chess_card",
                            buttonTag = "open_chess_button",
                            onClick = onOpenChess,
                            modifier = Modifier.weight(1f)
                        )
                        QuickLaunchGameCard(
                            title = "Türk Daması",
                            subtitle = "16 taş, düz hareket ve zorunlu çoklu yeme.",
                            tagText = "Geleneksel • 16 Taş",
                            ctaText = "Dama Oyna",
                            ctaColor = palette.wallFill,
                            ctaContentColor = Color.White,
                            artworkRes = R.drawable.img_game_dama_1798649881003,
                            artworkDescription = "Türk Daması tahta oyunu görseli",
                            cardTag = "hub_dama_card",
                            buttonTag = "open_dama_button",
                            onClick = onOpenDama,
                            modifier = Modifier.weight(1f)
                        )
                    }
                } else if (isWide) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        QuickLaunchGameCard(
                            title = "Koridor",
                            subtitle = "9×9 labirentte engeller kur ve karşıya ulaş.",
                            tagText = "Strateji • 9×9",
                            ctaText = "Koridor Oyna",
                            ctaColor = palette.accent,
                            ctaContentColor = palette.onAccent,
                            artworkRes = R.drawable.img_game_koridor_1798228365357,
                            artworkDescription = "Koridor tahta oyunu görseli",
                            cardTag = "hub_koridor_card",
                            buttonTag = "open_koridor_button",
                            onClick = onOpenKoridor,
                            modifier = Modifier.weight(1f)
                        )
                        QuickLaunchGameCard(
                            title = "Satranç",
                            subtitle = "Klasik 8×8 zeka düellosu, sürükle ve oyna.",
                            tagText = "Klasik • 8×8",
                            ctaText = "Satranç Oyna",
                            ctaColor = palette.p2Base,
                            ctaContentColor = Color.White,
                            artworkRes = R.drawable.img_game_chess_1798228366174,
                            artworkDescription = "Satranç tahta oyunu görseli",
                            cardTag = "hub_chess_card",
                            buttonTag = "open_chess_button",
                            onClick = onOpenChess,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    QuickLaunchGameCard(
                        title = "Türk Daması",
                        subtitle = "16 taş, düz hareket ve zorunlu çoklu yeme.",
                        tagText = "Geleneksel • 16 Taş",
                        ctaText = "Dama Oyna",
                        ctaColor = palette.wallFill,
                        ctaContentColor = Color.White,
                        artworkRes = R.drawable.img_game_dama_1798649881003,
                        artworkDescription = "Türk Daması tahta oyunu görseli",
                        cardTag = "hub_dama_card",
                        buttonTag = "open_dama_button",
                        onClick = onOpenDama
                    )
                } else {
                    QuickLaunchGameCard(
                        title = "Koridor",
                        subtitle = "9×9 labirentte engeller kur ve karşıya ulaş.",
                        tagText = "Strateji • 9×9",
                        ctaText = "Koridor Oyna",
                        ctaColor = palette.accent,
                        ctaContentColor = palette.onAccent,
                        artworkRes = R.drawable.img_game_koridor_1798228365357,
                        artworkDescription = "Koridor tahta oyunu görseli",
                        cardTag = "hub_koridor_card",
                        buttonTag = "open_koridor_button",
                        onClick = onOpenKoridor
                    )
                    QuickLaunchGameCard(
                        title = "Satranç",
                        subtitle = "Klasik 8×8 zeka düellosu, sürükle ve oyna.",
                        tagText = "Klasik • 8×8",
                        ctaText = "Satranç Oyna",
                        ctaColor = palette.p2Base,
                        ctaContentColor = Color.White,
                        artworkRes = R.drawable.img_game_chess_1798228366174,
                        artworkDescription = "Satranç tahta oyunu görseli",
                        cardTag = "hub_chess_card",
                        buttonTag = "open_chess_button",
                        onClick = onOpenChess
                    )
                    QuickLaunchGameCard(
                        title = "Türk Daması",
                        subtitle = "16 taş, düz hareket ve zorunlu çoklu yeme.",
                        tagText = "Geleneksel • 16 Taş",
                        ctaText = "Dama Oyna",
                        ctaColor = palette.wallFill,
                        ctaContentColor = Color.White,
                        artworkRes = R.drawable.img_game_dama_1798649881003,
                        artworkDescription = "Türk Daması tahta oyunu görseli",
                        cardTag = "hub_dama_card",
                        buttonTag = "open_dama_button",
                        onClick = onOpenDama
                    )
                }

                Spacer(Modifier.height(12.dp))
            }
        }
    }

    if (showNameDialog) {
        var draft by remember(displayName) { mutableStateOf(displayName) }
        AlertDialog(
            onDismissRequest = { showNameDialog = false },
            title = { Text("Oyundaki Kullanıcı Adın") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Koridor, Satranç ve Dama masalarında bu isim otomatik kullanılır.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { if (it.length <= 24) draft = it },
                        singleLine = true,
                        label = { Text("Kullanıcı adı") },
                        modifier = Modifier.fillMaxWidth().testTag("hub_username_dialog_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateDisplayName(draft)
                        showNameDialog = false
                    },
                    modifier = Modifier.testTag("hub_save_username_button")
                ) {
                    Text("Kaydet")
                }
            },
            dismissButton = {
                TextButton(onClick = { showNameDialog = false }) { Text("İptal") }
            }
        )
    }
}

@Composable
private fun QuickLaunchGameCard(
    title: String,
    subtitle: String,
    tagText: String,
    ctaText: String,
    ctaColor: Color,
    ctaContentColor: Color,
    artworkRes: Int,
    artworkDescription: String,
    cardTag: String,
    buttonTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalBoardPalette.current
    val previewPainter = if (LocalInspectionMode.current) ColorPainter(palette.frameOuter) else null

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onClick)
            .testTag(cardTag),
        shape = RoundedCornerShape(22.dp),
        color = palette.cardSurface,
        border = BorderStroke(1.dp, palette.cardBorder),
        shadowElevation = 2.dp
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 8.5f)
            ) {
                AsyncImage(
                    model = artworkRes,
                    contentDescription = artworkDescription,
                    contentScale = ContentScale.Crop,
                    placeholder = previewPainter,
                    error = previewPainter,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.28f))
                            )
                        )
                )
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = palette.cardSurface.copy(alpha = 0.90f),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(12.dp)
                ) {
                    Text(
                        text = tagText,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.textPrimary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Button(
                    onClick = onClick,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ctaColor,
                        contentColor = ctaContentColor
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag(buttonTag)
                ) {
                    Text(ctaText, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(8.dp))
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
