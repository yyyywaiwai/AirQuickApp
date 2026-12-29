package com.yyyywaiwai.airquick

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yyyywaiwai.airquick.resources.*
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun HowItWorksDiagram(deviceType: Int, showLegend: Boolean, modifier: Modifier = Modifier) {
    val quietColor = MaterialTheme.colorScheme.onSurfaceVariant
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically) {
            DiagramDeviceNode(if (deviceType == 2) "tablet" else "phone", stringResource(Res.string.guide_this_device))
            Column(Modifier.weight(1f).fillMaxHeight().padding(horizontal = 10.dp), verticalArrangement = Arrangement.SpaceEvenly) {
                DiagramConnectorLine(1, quietColor, dashed = true)
                DiagramConnectorLine(2, MaterialTheme.colorScheme.primary)
                DiagramConnectorLine(3, quietColor)
            }
            DiagramDeviceNode("phone", stringResource(Res.string.guide_android))
        }
        if (showLegend) {
            Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DiagramLegendLine(1, stringResource(Res.string.guide_step_find))
                DiagramLegendLine(2, stringResource(Res.string.guide_step_lan))
                DiagramLegendLine(3, stringResource(Res.string.guide_step_transfer_wifi))
            }
        }
    }
}

@Composable
private fun DiagramDeviceNode(icon: String, label: String) {
    Column(Modifier.width(72.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(48.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape), contentAlignment = Alignment.Center) {
            QIcon(icon, null, 24, MaterialTheme.colorScheme.onPrimaryContainer)
        }
        Text(label, Modifier.padding(top = 6.dp), fontSize = 12.sp, lineHeight = 15.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
            maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun DiagramConnectorLine(number: Int, lineColor: Color, dashed: Boolean = false) {
    Box(Modifier.fillMaxWidth().height(18.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val halfGap = 13.dp.toPx()
            // Leave the parent background visible while keeping the dash pattern continuous.
            clipRect(left = center.x - halfGap, right = center.x + halfGap, clipOp = ClipOp.Difference) {
                drawLine(
                    color = lineColor,
                    start = Offset(0f, center.y),
                    end = Offset(size.width, center.y),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round,
                    pathEffect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx())) else null,
                )
            }
        }
        GuideNumberBadge(number)
    }
}

@Composable
private fun DiagramLegendLine(number: Int, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        GuideNumberBadge(number)
        Text(label, fontSize = 13.sp)
    }
}

@Composable
private fun GuideNumberBadge(number: Int) {
    Box(Modifier.size(18.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape), contentAlignment = Alignment.Center) {
        // Use the digit's own line metrics, not the surrounding body text's line height.
        Text("$number", style = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onPrimaryContainer)
    }
}

@Composable
private fun NumberedLine(number: Int, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        GuideNumberBadge(number)
        Text(text, Modifier.weight(1f), fontSize = 14.sp, lineHeight = 20.sp)
    }
}

@Composable
private fun GuideCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surface, modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp), content = content)
    }
}

@Composable
private fun GuideCardTitle(title: String) {
    Text(title, fontSize = 17.sp, fontWeight = FontWeight.Medium)
}

@Composable
internal fun OnboardingScreen(deviceType: Int, onDone: () -> Unit) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                Column(
                    Modifier.widthIn(max = 600.dp).fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp)
                        .padding(top = 28.dp, bottom = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(Modifier.size(72.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape), contentAlignment = Alignment.Center) {
                        QIcon("share", null, 36, MaterialTheme.colorScheme.primary)
                    }
                    Text(stringResource(Res.string.onboarding_title), Modifier.padding(top = 16.dp),
                        fontSize = 24.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
                    Text(stringResource(Res.string.onboarding_subtitle), Modifier.padding(top = 8.dp),
                        fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                    GuideCard(Modifier.padding(top = 24.dp)) {
                        GuideCardTitle(stringResource(Res.string.guide_how_it_works))
                        HowItWorksDiagram(deviceType, showLegend = false, Modifier.padding(top = 16.dp))
                        Column(Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            NumberedLine(1, stringResource(Res.string.guide_how_1))
                            NumberedLine(2, stringResource(Res.string.guide_how_2))
                            NumberedLine(3, stringResource(Res.string.guide_how_3))
                        }
                    }
                    GuideCard(Modifier.padding(top = 16.dp)) {
                        GuideCardTitle(stringResource(Res.string.guide_connect))
                        Text(stringResource(Res.string.guide_android_visibility), Modifier.padding(top = 12.dp),
                            fontSize = 14.sp, lineHeight = 20.sp)
                        Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            NumberedLine(1, stringResource(Res.string.guide_connect_1))
                            NumberedLine(2, stringResource(Res.string.guide_connect_2))
                            NumberedLine(3, stringResource(Res.string.guide_connect_3))
                        }
                        Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
                            Text(stringResource(Res.string.guide_wifi_note), Modifier.padding(14.dp),
                                fontSize = 13.sp, lineHeight = 19.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    GuideCard(Modifier.padding(top = 16.dp)) {
                        GuideCardTitle(stringResource(Res.string.guide_share_sheet))
                        Text(stringResource(Res.string.guide_share_sheet_body), Modifier.padding(top = 12.dp),
                            fontSize = 14.sp, lineHeight = 20.sp)
                    }
                }
            }
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                Button(onClick = onDone,
                    modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp)) {
                    Text(stringResource(Res.string.get_started), fontSize = 16.sp)
                }
            }
        }
    }
}

@Composable
internal fun HelpContent(deviceType: Int, modifier: Modifier = Modifier) {
    Column(modifier.verticalScroll(rememberScrollState())) {
        HowItWorksDiagram(deviceType, showLegend = true, Modifier.fillMaxWidth().padding(vertical = 8.dp))
        HelpSection(stringResource(Res.string.guide_how_it_works)) {
            BulletLine(stringResource(Res.string.help_how_1))
            BulletLine(stringResource(Res.string.help_how_2))
            BulletLine(stringResource(Res.string.help_how_3))
            BulletLine(stringResource(Res.string.help_how_4))
        }
        HelpSection(stringResource(Res.string.help_quick_receive)) {
            BulletLine(stringResource(Res.string.help_receive_action))
            if (deviceType == 1) BulletLine(stringResource(Res.string.help_receive_nfc))
        }
        HelpSection(stringResource(Res.string.qr_title)) {
            BulletLine(stringResource(Res.string.help_qr_send))
            BulletLine(stringResource(Res.string.help_qr_receive))
            BulletLine(stringResource(Res.string.help_qr_safari))
        }
        HelpSection(stringResource(Res.string.help_requirements)) {
            BulletLine(stringResource(Res.string.help_req_1))
            BulletLine(stringResource(Res.string.guide_android_visibility))
            BulletLine(stringResource(Res.string.help_req_2))
            BulletLine(stringResource(Res.string.help_req_3))
            BulletLine(stringResource(Res.string.help_req_4))
            BulletLine(stringResource(Res.string.help_req_5))
            BulletLine(stringResource(Res.string.help_req_6))
        }
        HelpSection(stringResource(Res.string.help_limitations)) {
            BulletLine(stringResource(Res.string.help_lim_1))
            BulletLine(stringResource(Res.string.help_lim_2))
            BulletLine(stringResource(Res.string.help_lim_3))
        }
    }
}

@Composable
private fun HelpSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Text(title, Modifier.padding(top = 18.dp, bottom = 8.dp), fontSize = 15.sp, fontWeight = FontWeight.Medium)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
}

@Composable
private fun BulletLine(text: String) {
    Row {
        Text("•", Modifier.width(14.dp), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(text, Modifier.weight(1f), fontSize = 13.sp, lineHeight = 19.sp)
    }
}
