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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skullz.pdf.data.ReaderSettings
import com.skullz.pdf.data.RecolorPreset
import com.skullz.pdf.data.parseHexColor
import com.skullz.pdf.ui.theme.SkullzColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecolorSheet(
    settings: ReaderSettings,
    onToggleEnabled: () -> Unit,
    onApplyPreset: (RecolorPreset) -> Unit,
    onUpdateCustom: (lightHex: String, darkHex: String, keepHue: Boolean, reverseVideo: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var lightHex by remember(settings.recolorLightHex) { mutableStateOf(settings.recolorLightHex) }
    var darkHex by remember(settings.recolorDarkHex) { mutableStateOf(settings.recolorDarkHex) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = SkullzColors.Surface,
        contentColor = SkullzColors.TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "RECOLOR / DARK MODE",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        letterSpacing = 1.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = SkullzColors.TextBright
                    )
                    Text(
                        text = "Matches desktop skullzrc recolor options",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        color = SkullzColors.TextMuted
                    )
                }
                Switch(
                    checked = settings.recolor,
                    onCheckedChange = { onToggleEnabled() },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = SkullzColors.Background,
                        checkedTrackColor = SkullzColors.TextBright
                    )
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "PRESETS",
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
                    val selected = settings.recolor &&
                        settings.recolorLightHex.equals(preset.lightColorHex, ignoreCase = true) &&
                        settings.recolorDarkHex.equals(preset.darkColorHex, ignoreCase = true)
                    val bgSwatch = Color(parseHexColor(preset.lightColorHex, 0xFF111111.toInt()))
                    val fgSwatch = Color(parseHexColor(preset.darkColorHex, 0xFFE5E5E5.toInt()))

                    Surface(
                        color = if (selected) SkullzColors.Highlight else SkullzColors.SurfaceElevated,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (selected) SkullzColors.TextBright else SkullzColors.Border
                        ),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onApplyPreset(preset) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .background(bgSwatch)
                                    .border(1.dp, SkullzColors.Border, CircleShape)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .background(fgSwatch)
                                    .border(1.dp, SkullzColors.Border, CircleShape)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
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

            Spacer(modifier = Modifier.height(18.dp))

            // Keep Hue toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Keep Hue", color = SkullzColors.TextBright, fontSize = 13.sp)
                    Text(
                        "Preserve diagram & image hues (recolor-keephue)",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        color = SkullzColors.TextMuted
                    )
                }
                Switch(
                    checked = settings.recolorKeepHue,
                    onCheckedChange = { checked ->
                        onUpdateCustom(lightHex, darkHex, checked, settings.recolorReverseVideo)
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = SkullzColors.Background,
                        checkedTrackColor = SkullzColors.TextBright
                    )
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Reverse Video toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Reverse Video", color = SkullzColors.TextBright, fontSize = 13.sp)
                    Text(
                        "Swap light & dark recolor endpoints",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        color = SkullzColors.TextMuted
                    )
                }
                Switch(
                    checked = settings.recolorReverseVideo,
                    onCheckedChange = { checked ->
                        onUpdateCustom(lightHex, darkHex, settings.recolorKeepHue, checked)
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = SkullzColors.Background,
                        checkedTrackColor = SkullzColors.TextBright
                    )
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = lightHex,
                    onValueChange = { lightHex = it },
                    label = { Text("Light (BG)", fontFamily = FontFamily.Monospace, fontSize = 11.sp) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = SkullzColors.TextBright,
                        unfocusedBorderColor = SkullzColors.Border,
                        focusedTextColor = SkullzColors.TextBright,
                        unfocusedTextColor = SkullzColors.TextPrimary
                    ),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = darkHex,
                    onValueChange = { darkHex = it },
                    label = { Text("Dark (FG)", fontFamily = FontFamily.Monospace, fontSize = 11.sp) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = SkullzColors.TextBright,
                        unfocusedBorderColor = SkullzColors.Border,
                        focusedTextColor = SkullzColors.TextBright,
                        unfocusedTextColor = SkullzColors.TextPrimary
                    ),
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Button(
                onClick = {
                    onUpdateCustom(
                        lightHex.trim(),
                        darkHex.trim(),
                        settings.recolorKeepHue,
                        settings.recolorReverseVideo
                    )
                },
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = SkullzColors.TextBright,
                    contentColor = SkullzColors.Background
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Apply Custom Colors",
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp
                )
            }
        }
    }
}
