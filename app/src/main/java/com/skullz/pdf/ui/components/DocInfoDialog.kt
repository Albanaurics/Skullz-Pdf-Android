package com.skullz.pdf.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.skullz.pdf.data.DocMetadata
import com.skullz.pdf.data.formatFileSize
import com.skullz.pdf.ui.theme.SkullzColors

@Composable
fun DocInfoDialog(
    metadata: DocMetadata,
    onDismiss: () -> Unit
) {
    val rows = buildList {
        add("File" to metadata.fileName)
        add("Pages" to metadata.pageCount.toString())
        add("Size" to formatFileSize(metadata.fileSizeBytes))
        metadata.title?.let { add("Title" to it) }
        metadata.author?.let { add("Author" to it) }
        metadata.subject?.let { add("Subject" to it) }
        metadata.creator?.let { add("Creator" to it) }
        metadata.producer?.let { add("Producer" to it) }
        metadata.pdfVersion?.let { add("PDF Ver" to it) }
        add("Encrypted" to if (metadata.encrypted) "Yes" else "No")
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = SkullzColors.Surface,
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, SkullzColors.Border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Text(
                    text = "DOCUMENT INFO",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    letterSpacing = 1.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = SkullzColors.TextBright
                )
                Spacer(modifier = Modifier.height(14.dp))

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    rows.forEach { (key, value) ->
                        Row(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = key,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                color = SkullzColors.TextMuted,
                                modifier = Modifier.width(86.dp)
                            )
                            Text(
                                text = value,
                                fontSize = 12.sp,
                                color = SkullzColors.TextPrimary,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(
                            text = "Close",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            color = SkullzColors.TextBright
                        )
                    }
                }
            }
        }
    }
}
