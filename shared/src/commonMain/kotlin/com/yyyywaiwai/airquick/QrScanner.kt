@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.yyyywaiwai.airquick

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yyyywaiwai.airquick.resources.*
import org.jetbrains.compose.resources.stringResource

// Only presentation state crosses the UI boundary. Camera frames and QR contents stay in Swift.
class QrScannerState {
    var cameraUnavailable by mutableStateOf(false)
    var loading by mutableStateOf(false)
}

@Composable
internal fun QrScannerScreen(
    state: QrScannerState,
    onClose: () -> Unit,
    onPhoto: () -> Unit,
    camera: @Composable () -> Unit,
) {
    MaterialExpressiveTheme(colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    IconButton(onClick = onClose, modifier = Modifier.size(40.dp).background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape)) {
                        QIcon("close", stringResource(Res.string.close))
                    }
                    Text(stringResource(Res.string.qr_scan), fontSize = 23.sp, fontWeight = FontWeight.Medium)
                }
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 20.dp),
                    contentAlignment = Alignment.Center) {
                    if (maxWidth > maxHeight || maxHeight < 340.dp) {
                        Row(Modifier.widthIn(max = 928.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                                ScanWindow(Modifier, state, camera)
                            }
                            ScanActions(Modifier.weight(1f).verticalScroll(rememberScrollState()), state, onPhoto)
                        }
                    } else {
                        val side = minOf(500.dp, maxWidth, maxHeight * 0.65f)
                        Column(Modifier.widthIn(max = 500.dp).fillMaxWidth().verticalScroll(rememberScrollState()),
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(24.dp)) {
                            ScanWindow(Modifier.size(side), state, camera)
                            ScanActions(Modifier.fillMaxWidth(), state, onPhoto)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScanWindow(modifier: Modifier, state: QrScannerState, camera: @Composable () -> Unit) {
    Box(modifier.aspectRatio(1f).clip(RoundedCornerShape(36.dp)).background(
        if (state.cameraUnavailable) MaterialTheme.colorScheme.surfaceContainer else Color.Black
    ), contentAlignment = Alignment.Center) {
        if (state.cameraUnavailable) {
            Box(Modifier.fillMaxSize(.35f).background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(35)),
                contentAlignment = Alignment.Center) {
                QIcon("qr", null, 48, MaterialTheme.colorScheme.onPrimaryContainer)
            }
        } else {
            camera()
            Canvas(Modifier.fillMaxSize(.74f)) {
                val length = size.minDimension * .16f
                val radius = length * .55f
                val corner = Path().apply {
                    moveTo(0f, length)
                    lineTo(0f, radius)
                    quadraticTo(0f, 0f, radius, 0f)
                    lineTo(length, 0f)
                }
                repeat(4) {
                    rotate(90f * it) {
                        drawPath(corner, Color.Black.copy(alpha = .32f), style = Stroke(8.dp.toPx(), cap = StrokeCap.Round))
                        drawPath(corner, Color.White, style = Stroke(5.dp.toPx(), cap = StrokeCap.Round))
                    }
                }
            }
        }
    }
}

@Composable
private fun ScanActions(modifier: Modifier, state: QrScannerState, onPhoto: () -> Unit) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp)) {
        Text(stringResource(if (state.cameraUnavailable) Res.string.qr_scan_camera_off else Res.string.qr_scan_hint),
            Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        Button(onClick = onPhoto, enabled = !state.loading, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
            if (state.loading) CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
            else QIcon("photo", null, 22, LocalContentColor.current)
            Spacer(Modifier.width(10.dp))
            Text(stringResource(Res.string.qr_scan_photo), fontSize = 16.sp, textAlign = TextAlign.Center)
        }
    }
}
