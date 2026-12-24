package com.skullz.pdf.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skullz.pdf.data.PageTurnAnimation
import com.skullz.pdf.data.ReaderSettings
import com.skullz.pdf.data.ReadingMode
import com.skullz.pdf.data.RecolorPreset
import com.skullz.pdf.data.parseHexColor
import com.skullz.pdf.ui.theme.SkullzColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeSettingsSheet(
    settings: ReaderSettings,
    onToggleDefaultRecolor: () -> Unit,
    onApplyPreset: (RecolorPreset) -> Unit,
    onSetReadingMode: (ReadingMode) -> Unit,
    onSetPageTurnAnim: (PageTurnAnimation) -> Unit,
    onToggleAutoCrop: () -> Unit,
    onToggleKeepScreenOn: () -> Unit,
    onToggleTapZones: () -> Unit,
    onToggleVolumeKeys: () -> Unit,
    onToggleLandscape: () -> Unit,
    onClearRecents: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = SkullzColors.Surface,
        contentColor = SkullzColors.TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp)
        ) {
            Text(
                text = "SKULLZ PDF SETTINGS",
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                letterSpacing = 1.sp,
                fontWeight = FontWeight.SemiBold,
                color = SkullzColors.TextBright
            )
            Text(
                text = "Defaults applied when opening PDFs",
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                color = SkullzColors.TextMuted
            )

            Spacer(modifier = Modifier.height(14.dp))

            HomeToggleRow(
                title = "Enable recolor by default",
                subtitle = "Open new PDFs directly in dark / themed mode",
                checked = settings.defaultRecolorEnabled,
                onCheckedChange = { onToggleDefaultRecolor() }
            )

            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "DEFAULT THEME",
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                letterSpacing = 1.sp,
                color = SkullzColors.TextSubtle
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RecolorPreset.presets.forEach { preset ->
                    val selected = settings.recolorLightHex.equals(preset.lightColorHex, ignoreCase = true) &&
                        settings.recolorDarkHex.equals(preset.darkColorHex, ignoreCase = true)
                    val bgSwatch = Color(parseHexColor(preset.lightColorHex, 0xFF111111.toInt()))
                    val fgSwatch = Color(parseHexColor(preset.darkColorHex, 0xFFE5E5E5.toInt()))

                    Surface(
                        color = if (selected) SkullzColors.Highlight else SkullzColors.SurfaceElevated,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, if (selected) SkullzColors.TextBright else SkullzColors.Border),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onApplyPreset(preset) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(13.dp)
                                    .clip(CircleShape)
                                    .background(bgSwatch)
                                    .border(1.dp, SkullzColors.Border, CircleShape)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Box(
                                modifier = Modifier
                                    .size(13.dp)
                                    .clip(CircleShape)
                                    .background(fgSwatch)
                                    .border(1.dp, SkullzColors.Border, CircleShape)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = preset.name,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                color = SkullzColors.TextBright
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "DEFAULT READING MODE",
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                letterSpacing = 1.sp,
                color = SkullzColors.TextSubtle
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ReadingMode.entries.forEach { mode ->
                    val selected = settings.readingMode == mode
                    Surface(
                        color = if (selected) SkullzColors.TextBright else SkullzColors.SurfaceElevated,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, if (selected) SkullzColors.TextBright else SkullzColors.Border),
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onSetReadingMode(mode) }
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = 9.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = mode.label,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (selected) SkullzColors.Background else SkullzColors.TextPrimary
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "PAGE FLIP ANIMATION",
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                letterSpacing = 1.sp,
                color = SkullzColors.TextSubtle
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PageTurnAnimation.entries.forEach { anim ->
                    val selected = settings.pageTurnAnimation == anim
                    Surface(
                        color = if (selected) SkullzColors.TextBright else SkullzColors.SurfaceElevated,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, if (selected) SkullzColors.TextBright else SkullzColors.Border),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onSetPageTurnAnim(anim) }
                    ) {
                        Text(
                            text = anim.label,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (selected) SkullzColors.Background else SkullzColors.TextPrimary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = SkullzColors.Border)
            Spacer(modifier = Modifier.height(6.dp))

            HomeToggleRow(
                title = "Auto-crop white margins",
                subtitle = "Trim blank borders for larger text",
                checked = settings.autoCropMargins,
                onCheckedChange = { onToggleAutoCrop() }
            )
            HomeToggleRow(
                title = "Start in Landscape",
                subtitle = "Default orientation while reading",
                checked = settings.landscapeMode,
                onCheckedChange = { onToggleLandscape() }
            )
            HomeToggleRow(
                title = "One-handed tap zones",
                subtitle = "Left/right turns page · center opens HUD",
                checked = settings.tapZonesEnabled,
                onCheckedChange = { onToggleTapZones() }
            )
            HomeToggleRow(
                title = "Volume key page turn",
                subtitle = "Use volume buttons to flip pages",
                checked = settings.volumeKeyPageTurn,
                onCheckedChange = { onToggleVolumeKeys() }
            )
            HomeToggleRow(
                title = "Keep screen on",
                subtitle = "Prevent sleep while reading",
                checked = settings.keepScreenOn,
                onCheckedChange = { onToggleKeepScreenOn() }
            )

            Spacer(modifier = Modifier.height(8.dp))
            HorizontalDivider(color = SkullzColors.Border)
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onClearRecents) {
                    Text(
                        text = "Clear Recent List",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        color = SkullzColors.Danger
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, color = SkullzColors.TextBright, fontSize = 13.sp)
            Text(
                text = subtitle,
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                color = SkullzColors.TextMuted
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = SkullzColors.Background,
                checkedTrackColor = SkullzColors.TextBright
            )
        )
    }
}
