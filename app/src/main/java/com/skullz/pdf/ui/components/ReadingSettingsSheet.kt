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
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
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
import com.skullz.pdf.data.FitMode
import com.skullz.pdf.data.PageTurnAnimation
import com.skullz.pdf.data.QuickAction
import com.skullz.pdf.data.ReaderSettings
import com.skullz.pdf.data.ReadingMode
import com.skullz.pdf.data.RecolorPreset
import com.skullz.pdf.data.parseHexColor
import com.skullz.pdf.ui.theme.SkullzColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReadingSettingsSheet(
    settings: ReaderSettings,
    onSetReadingMode: (ReadingMode) -> Unit,
    onSetPageTurnAnim: (PageTurnAnimation) -> Unit,
    onToggleQuickAction: (QuickAction) -> Unit,
    onResetQuickActions: () -> Unit,
    onSetFitMode: (FitMode) -> Unit,
    onToggleDualPage: () -> Unit,
    onToggleAutoCrop: () -> Unit,
    onToggleKeepScreenOn: () -> Unit,
    onToggleTapZones: () -> Unit,
    onToggleVolumeKeys: () -> Unit,
    onToggleStatusBar: () -> Unit,
    onToggleLandscape: () -> Unit,
    onReflowFontSizeChange: (Float) -> Unit,
    onDimmerChange: (Float) -> Unit,
    onApplyPreset: (RecolorPreset) -> Unit,
    onToggleRecolor: () -> Unit,
    onOpenCustomRecolor: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    // Half-height sheet with nearly transparent scrim so the live PDF stays clearly visible above
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        scrimColor = Color.Black.copy(alpha = 0.08f),
        containerColor = SkullzColors.Surface.copy(alpha = 0.98f),
        contentColor = SkullzColors.TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.49f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "READING COMFORT",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    letterSpacing = 1.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = SkullzColors.TextBright
                )
                Text(
                    text = "Custom Theme…",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    color = SkullzColors.TextMuted,
                    modifier = Modifier.clickable {
                        onDismiss()
                        onOpenCustomRecolor()
                    }
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Quick Theme Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val origSelected = !settings.recolor
                Surface(
                    color = if (origSelected) SkullzColors.Highlight else SkullzColors.SurfaceElevated,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(
                        1.dp,
                        if (origSelected) SkullzColors.TextBright else SkullzColors.Border
                    ),
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { if (settings.recolor) onToggleRecolor() }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(13.dp)
                                .clip(CircleShape)
                                .background(Color.White)
                                .border(1.dp, SkullzColors.Border, CircleShape)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Original", fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = SkullzColors.TextBright)
                    }
                }

                RecolorPreset.presets.forEach { preset ->
                    val selected = settings.recolor &&
                        settings.recolorLightHex.equals(preset.lightColorHex, ignoreCase = true) &&
                        settings.recolorDarkHex.equals(preset.darkColorHex, ignoreCase = true)
                    val bgSwatch = Color(parseHexColor(preset.lightColorHex, 0xFF111111.toInt()))
                    val fgSwatch = Color(parseHexColor(preset.darkColorHex, 0xFFE5E5E5.toInt()))

                    Surface(
                        color = if (selected) SkullzColors.Highlight else SkullzColors.SurfaceElevated,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(
                            1.dp,
                            if (selected) SkullzColors.TextBright else SkullzColors.Border
                        ),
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

            Spacer(modifier = Modifier.height(12.dp))

            // 3-way Reading Mode selector
            Text(
                text = "READING MODE",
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

            Spacer(modifier = Modifier.height(8.dp))

            // Portrait / Landscape toggle + Fit Mode row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    color = if (settings.landscapeMode) SkullzColors.Highlight else SkullzColors.SurfaceElevated,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(
                        1.dp,
                        if (settings.landscapeMode) SkullzColors.TextBright else SkullzColors.Border
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onToggleLandscape() }
                ) {
                    Box(
                        modifier = Modifier.padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (settings.landscapeMode) "Landscape" else "Portrait",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            color = SkullzColors.TextBright
                        )
                    }
                }

                FitMode.entries.forEach { mode ->
                    val selected = settings.fitMode == mode
                    Surface(
                        color = if (selected) SkullzColors.Highlight else SkullzColors.SurfaceElevated,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, if (selected) SkullzColors.TextBright else SkullzColors.Border),
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onSetFitMode(mode) }
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (mode == FitMode.WIDTH) "Fit Width" else "Best Fit",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                color = SkullzColors.TextPrimary
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Page Flip Animations Section
            Text(
                text = "PAGE FLIP ANIMATIONS",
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
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = settings.pageTurnAnimation.description,
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                color = SkullzColors.TextMuted
            )

            // Reflow Font Size slider (only when Reflow mode is active)
            if (settings.readingMode == ReadingMode.REFLOW) {
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "REFLOW FONT SIZE",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        letterSpacing = 1.sp,
                        color = SkullzColors.TextSubtle
                    )
                    Text(
                        text = "${settings.reflowFontSizeSp.toInt()} sp",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        color = SkullzColors.TextMuted
                    )
                }
                Slider(
                    value = settings.reflowFontSizeSp,
                    onValueChange = onReflowFontSizeChange,
                    valueRange = 13f..30f,
                    colors = SliderDefaults.colors(
                        thumbColor = SkullzColors.TextBright,
                        activeTrackColor = SkullzColors.TextBright,
                        inactiveTrackColor = SkullzColors.Highlight
                    ),
                    modifier = Modifier.height(30.dp)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Night Brightness Dimmer
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "NIGHT DIMMER",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    letterSpacing = 1.sp,
                    color = SkullzColors.TextSubtle
                )
                Text(
                    text = if (settings.screenDimmer <= 0.01f) "Off" else "${(settings.screenDimmer * 100).toInt()}%",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    color = SkullzColors.TextMuted
                )
            }
            Slider(
                value = settings.screenDimmer,
                onValueChange = onDimmerChange,
                valueRange = 0f..0.8f,
                colors = SliderDefaults.colors(
                    thumbColor = SkullzColors.TextBright,
                    activeTrackColor = SkullzColors.TextBright,
                    inactiveTrackColor = SkullzColors.Highlight
                ),
                modifier = Modifier.height(30.dp)
            )

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = SkullzColors.Border)
            Spacer(modifier = Modifier.height(10.dp))

            // Customizable Bottom Toolbar section
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "BOTTOM QUICK BAR (${settings.quickActions.size}/8)",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    letterSpacing = 1.sp,
                    color = SkullzColors.TextSubtle
                )
                Text(
                    text = "Reset",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    color = SkullzColors.TextMuted,
                    modifier = Modifier.clickable { onResetQuickActions() }
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                QuickAction.entries.forEach { action ->
                    val enabled = action in settings.quickActions
                    Surface(
                        color = if (enabled) SkullzColors.TextBright else SkullzColors.SurfaceElevated,
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(
                            1.dp,
                            if (enabled) SkullzColors.TextBright else SkullzColors.Border
                        ),
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { onToggleQuickAction(action) }
                    ) {
                        Text(
                            text = if (enabled) "✓ ${action.label}" else "+ ${action.label}",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            color = if (enabled) SkullzColors.Background else SkullzColors.TextPrimary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = SkullzColors.Border)
            Spacer(modifier = Modifier.height(4.dp))

            SettingToggleRow(
                title = "Auto-crop white margins",
                subtitle = "Makes PDF book text larger on phone",
                checked = settings.autoCropMargins,
                onCheckedChange = { onToggleAutoCrop() }
            )
            SettingToggleRow(
                title = "One-handed tap zones",
                subtitle = "Left/right tap turns page · center toggles HUD",
                checked = settings.tapZonesEnabled,
                onCheckedChange = { onToggleTapZones() }
            )
            SettingToggleRow(
                title = "Volume key page turn",
                subtitle = "Press volume up/down to flip pages",
                checked = settings.volumeKeyPageTurn,
                onCheckedChange = { onToggleVolumeKeys() }
            )
            SettingToggleRow(
                title = "Keep screen on",
                subtitle = "Prevent sleep while reading",
                checked = settings.keepScreenOn,
                onCheckedChange = { onToggleKeepScreenOn() }
            )
            SettingToggleRow(
                title = "Dual-page (2-up)",
                subtitle = "Best for landscape & tablets",
                checked = settings.dualPage,
                onCheckedChange = { onToggleDualPage() }
            )
            SettingToggleRow(
                title = "Show mini status bar",
                subtitle = "Always show page & progress at bottom",
                checked = settings.showStatusBar,
                onCheckedChange = { onToggleStatusBar() }
            )
        }
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 7.dp),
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
