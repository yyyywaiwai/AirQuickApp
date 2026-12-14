@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.yyyywaiwai.airquick

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.animation.core.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import org.jetbrains.skia.Image as SkiaImage
import kotlin.io.encoding.Base64
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yyyywaiwai.airquick.resources.*
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.pluralStringResource
import kotlinx.coroutines.delay

internal val LightColors = lightColorScheme(
    primary = Color(0xFF57598E), onPrimary = Color.White,
    primaryContainer = Color(0xFFE1E0FC), onPrimaryContainer = Color(0xFF221E59),
    secondaryContainer = Color(0xFFE1E0FC),
    background = Color(0xFFF2F0F5), onBackground = Color(0xFF1D1B20),
    surface = Color(0xFFFBF8FE), onSurface = Color(0xFF1D1B20),
    onSurfaceVariant = Color(0xFF5F5C70), surfaceContainer = Color(0xFFEDEBF1),
    surfaceContainerHigh = Color(0xFFE6E3EB), outlineVariant = Color(0xFFC7C5CF),
    error = Color(0xFFD85140), onError = Color.White,
    errorContainer = Color(0xFFFFDAD6), onErrorContainer = Color(0xFF410002),
)
internal val DarkColors = darkColorScheme(
    primary = Color(0xFFC1C1FF), onPrimary = Color(0xFF292B5C),
    primaryContainer = Color(0xFF414375), onPrimaryContainer = Color(0xFFE1E0FF),
    secondaryContainer = Color(0xFF414375),
    background = Color(0xFF121318), onBackground = Color(0xFFE6E1E9),
    surface = Color(0xFF1C1B22), onSurface = Color(0xFFE6E1E9),
    onSurfaceVariant = Color(0xFFC8C5D4), surfaceContainer = Color(0xFF222229),
    surfaceContainerHigh = Color(0xFF2D2C35), outlineVariant = Color(0xFF474653),
    error = Color(0xFFFFB4AB), onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A), onErrorContainer = Color(0xFFFFDAD6),
)

@Composable
fun AirQuickApp(bridge: AppBridge) {
    var tab by rememberSaveable { mutableStateOf("receive") }
    var page by rememberSaveable { mutableStateOf("main") }
    var menu by remember { mutableStateOf(false) }
    var help by remember { mutableStateOf(false) }
    LaunchedEffect(bridge.onboarding) {
        if (!bridge.onboarding) { bridge.command("status"); bridge.command("listDownloads") }
    }
    LaunchedEffect(bridge.navigationRequest) {
        val request = bridge.navigationRequest ?: return@LaunchedEffect
        tab = request.tab
        page = "main"
        menu = false
        help = false
        bridge.consumeNavigation(request)
    }
    LaunchedEffect(tab, page, bridge.onboarding) {
        bridge.stopQR()
        if (bridge.onboarding) return@LaunchedEffect
        if (page == "main") {
            when (tab) {
                "receive" -> bridge.selectTab(true)
                "send" -> bridge.selectTab(false)
                "logs" -> {
                    bridge.command("stopReceiving")
                    bridge.command("stopDiscovery")
                    bridge.refreshLogs()
                }
            }
        } else {
            bridge.command("stopReceiving")
            bridge.command("stopDiscovery")
        }
    }
    val mainScroll = rememberScrollState()
    MaterialExpressiveTheme(colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors) {
        CompositionLocalProvider(LocalReduceMotion provides bridge.reduceMotion) {
            val onboardingTransition = aqOnboardingTransition()
            val (axisForward, axisBackward) = aqSharedAxisTransitions()
            AnimatedContent(targetState = bridge.onboarding, transitionSpec = { onboardingTransition }, label = "onboarding") { shown ->
                if (shown) OnboardingScreen(bridge.deviceType) { bridge.completeOnboarding() }
                else Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                        Row(Modifier.fillMaxWidth().height(72.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                            AnimatedVisibility(
                                visible = page != "main",
                                enter = expandHorizontally(aqSpatial(), expandFrom = Alignment.End) + fadeIn(aqEffects()),
                                exit = shrinkHorizontally(aqSpatial(), shrinkTowards = Alignment.End) + fadeOut(aqEffects()),
                            ) {
                                IconButton(onClick = {
                                    page = if (page == "licenses") "settings" else "main"
                                }, modifier = Modifier.padding(end = 20.dp).size(40.dp).background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape)) { QIcon("back", stringResource(Res.string.back)) }
                            }
                            Crossfade(
                                targetState = when (page) { "downloads" -> stringResource(Res.string.downloads); "settings" -> stringResource(Res.string.settings); "licenses" -> stringResource(Res.string.licenses); else -> "AirQuickApp" },
                                modifier = Modifier.weight(1f),
                                animationSpec = aqEffects(),
                            ) { title ->
                                Text(title, fontSize = 23.sp, fontWeight = FontWeight.Medium,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            IconButton(onClick = { help = true }) { QIcon("help", stringResource(Res.string.help)) }
                            Box {
                                IconButton(onClick = { menu = true }) { QIcon("more", stringResource(Res.string.more_options)) }
                                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                    DropdownMenuItem(text = { Text(stringResource(Res.string.settings)) }, onClick = { menu = false; page = "settings" })
                                    DropdownMenuItem(text = { Text(stringResource(Res.string.downloads)) }, onClick = { menu = false; page = "downloads"; bridge.command("listDownloads") })
                                }
                            }
                        }
                        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                            AnimatedContent(
                                targetState = page,
                                transitionSpec = { if (pageDepth(targetState) > pageDepth(initialState)) axisForward else axisBackward },
                                label = "page",
                            ) { shownPage ->
                                if (shownPage == "main") {
                                    AnimatedContent(
                                        targetState = tab == "logs",
                                        transitionSpec = { if (targetState) axisForward else axisBackward },
                                        label = "logsTab",
                                    ) { logs ->
                                        if (logs) LogsContent(bridge)
                                        else Column(Modifier.widthIn(max = 600.dp).fillMaxWidth().verticalScroll(mainScroll).padding(horizontal = 16.dp).padding(top = 20.dp, bottom = 24.dp)) {
                                            SectionLabel(stringResource(Res.string.display_name))
                                            IdentityCard(bridge.deviceName, bridge.deviceType)
                                            AnimatedContent(
                                                targetState = tab,
                                                transitionSpec = { if (tabIndex(targetState) > tabIndex(initialState)) axisForward else axisBackward },
                                                label = "tab",
                                            ) { shownTab ->
                                                Column {
                                                    if (shownTab == "receive") ReceiveContent(bridge) { page = "downloads"; bridge.command("listDownloads") }
                                                    else SendContent(bridge)
                                                }
                                            }
                                        }
                                    }
                                } else when (shownPage) {
                                    // Downloads and licenses can be long, so they compose only the rows on screen.
                                    "downloads" -> Downloads(bridge, PageModifier)
                                    "licenses" -> Licenses(PageModifier)
                                    else -> Column(PageModifier.verticalScroll(rememberScrollState()).padding(PagePadding)) {
                                        Settings(bridge) { page = "licenses" }
                                    }
                                }
                            }
                        }
                        AnimatedVisibility(visible = page == "main", enter = aqSlideBarIn(), exit = aqSlideBarOut()) {
                            NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer, tonalElevation = 0.dp, windowInsets = WindowInsets(0, 0, 0, 0)) {
                                NavigationBarItem(selected = tab == "receive", onClick = { tab = "receive" }, icon = { Crossfade(tab == "receive", animationSpec = aqEffects()) { selected -> QIcon(if (selected) "download" else "download_outline", stringResource(Res.string.receive), 26) } }, label = { Text(stringResource(Res.string.receive), fontSize = 14.sp) })
                                NavigationBarItem(selected = tab == "send", onClick = { tab = "send" }, icon = { Crossfade(tab == "send", animationSpec = aqEffects()) { selected -> QIcon(if (selected) "upload" else "upload_outline", stringResource(Res.string.send), 26) } }, label = { Text(stringResource(Res.string.send), fontSize = 14.sp) })
                                NavigationBarItem(selected = tab == "logs", onClick = { tab = "logs" }, icon = { Crossfade(tab == "logs", animationSpec = aqEffects()) { selected -> QIcon(if (selected) "logs" else "logs_outline", stringResource(Res.string.logs), 26) } }, label = { Text(stringResource(Res.string.logs), fontSize = 14.sp) })
                            }
                        }
                    }
                }
            }
            AppDialogs(bridge, help) { help = false }
        }
    }
}

private val PageModifier = Modifier.widthIn(max = 600.dp).fillMaxSize()
private val PagePadding = PaddingValues(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 24.dp)

private fun pageDepth(page: String): Int = when (page) { "main" -> 0; "licenses" -> 2; else -> 1 }

private fun tabIndex(tab: String): Int = when (tab) { "receive" -> 0; "send" -> 1; else -> 2 }

@Composable
fun AirQuickShareScreen(bridge: AppBridge, onClose: () -> Unit) {
    var help by remember { mutableStateOf(false) }
    MaterialExpressiveTheme(colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors) {
        CompositionLocalProvider(LocalReduceMotion provides bridge.reduceMotion) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                Row(Modifier.fillMaxWidth().height(72.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { bridge.stopQR(); onClose() },
                        modifier = Modifier.size(40.dp).background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape),
                    ) { QIcon("close", stringResource(Res.string.close)) }
                    Text(
                        "AirQuickApp",
                        Modifier.weight(1f).padding(start = 20.dp),
                        fontSize = 23.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    IconButton(onClick = { help = true }) { QIcon("help", stringResource(Res.string.help)) }
                }
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                    Column(Modifier.widthIn(max = 600.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(top = 20.dp, bottom = 24.dp)) {
                        SectionLabel(stringResource(Res.string.display_name))
                        IdentityCard(bridge.deviceName, bridge.deviceType)
                        SendContent(bridge, shareMode = true)
                    }
                }
            }
        }
        AppDialogs(bridge, help) { help = false }
        }
    }
}

@Composable
private fun AppDialogs(bridge: AppBridge, help: Boolean, onDismissHelp: () -> Unit) {
    (bridge.qrPairing as? QrPairing.Send)?.let { QrSendDialog(bridge, it) }
    if (!bridge.onboarding && bridge.error == null) bridge.qrLinkId?.let { id ->
        AlertDialog(
            onDismissRequest = { bridge.resolveQRLink(id, false) },
            icon = { QIcon("qr", null, 32, MaterialTheme.colorScheme.primary) },
            title = { Text(stringResource(Res.string.qr_link_title)) },
            text = { Text(stringResource(Res.string.qr_link_hint)) },
            confirmButton = {
                Button(onClick = { bridge.resolveQRLink(id, true) }, enabled = bridge.receiving) {
                    Text(stringResource(Res.string.qr_link_start))
                }
            },
            dismissButton = {
                TextButton(onClick = { bridge.resolveQRLink(id, false) }) { Text(stringResource(Res.string.cancel)) }
            },
        )
    }
    bridge.error?.let { message ->
        AlertDialog(
            onDismissRequest = { bridge.clearError() },
            title = { Text(stringResource(Res.string.check_connection)) },
            text = { Text(message.message.ifBlank { errorMessage(message.code) }) },
            confirmButton = { TextButton(onClick = { bridge.clearError() }) { Text(stringResource(Res.string.ok)) } },
        )
    }
    if (help) {
        AlertDialog(
            onDismissRequest = onDismissHelp,
            icon = { QIcon("share", null, 36, MaterialTheme.colorScheme.primary) },
            title = { Text("AirQuickApp") },
            text = { HelpContent(bridge.deviceType) },
            confirmButton = { TextButton(onClick = onDismissHelp) { Text(stringResource(Res.string.ok)) } },
        )
    }
}

internal fun decodeThumbnail(encoded: String): ImageBitmap? = decodeBitmap(encoded, 256)

private fun decodeBitmap(encoded: String, maxSize: Int): ImageBitmap? = runCatching {
    require(encoded.isNotEmpty() && encoded.length <= 131072)
    val image = SkiaImage.makeFromEncoded(Base64.decode(encoded))
    try {
        require(image.width in 1..maxSize && image.height in 1..maxSize)
        image.toComposeImageBitmap()
    } finally { image.close() }
}.getOrNull()

@Composable
private fun QrAction(label: String, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().padding(top = 6.dp, end = 10.dp), contentAlignment = Alignment.TopEnd) {
        // Keep the compact Quick Share silhouette inside a 48 dp touch target.
        Surface(
            onClick = onClick,
            modifier = Modifier.width(58.dp).semantics { role = Role.Button; contentDescription = label },
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ) {
            Box(Modifier.height(40.dp), contentAlignment = Alignment.Center) {
                QIcon("qr", null, 22, LocalContentColor.current)
            }
        }
    }
}

@Composable
private fun QrSendDialog(bridge: AppBridge, pairing: QrPairing.Send) {
    val bitmap = remember(pairing) { decodeBitmap(pairing.image, 1024)?.takeIf { it.width == it.height } }
    AlertDialog(
        onDismissRequest = bridge::stopQR,
        title = { Text(stringResource(Res.string.qr_title)) },
        text = {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (bitmap == null) Text(stringResource(Res.string.qr_unavailable))
                else {
                    Image(bitmap, contentDescription = stringResource(Res.string.qr_title),
                        modifier = Modifier.size(252.dp).background(Color.White, RoundedCornerShape(16.dp)).padding(16.dp),
                        contentScale = ContentScale.Fit, filterQuality = FilterQuality.None)
                    Text(stringResource(if (bridge.devices.isEmpty()) Res.string.qr_instructions else Res.string.qr_choose),
                        textAlign = TextAlign.Center)
                    bridge.devices.forEach { peer ->
                        Button(onClick = { bridge.send(peer, pairing) }, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(Res.string.qr_send_to, peer.name.ifBlank { stringResource(Res.string.nearby_device) }))
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = bridge::stopQR) { Text(stringResource(Res.string.cancel)) } },
    )
}

@Composable
private fun MediaPreview(encoded: String) {
    val bitmap = remember(encoded) { decodeThumbnail(encoded) }
    Box(Modifier.size(width = 88.dp, height = 64.dp).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
        if (bitmap != null) Image(bitmap, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else QIcon("file", null, 24, MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun SectionLabel(text: String) { Text(text, Modifier.padding(start = 8.dp, bottom = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp) }

@Composable
private fun IdentityCard(name: String, deviceType: Int) {
    Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Box(Modifier.size(40.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape), contentAlignment = Alignment.Center) { QIcon(if (deviceType == 2) "tablet" else "phone", null, 24, MaterialTheme.colorScheme.onPrimaryContainer) }
            Text(name, fontSize = 18.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun ReceiveContent(bridge: AppBridge, openDownloads: () -> Unit) {
    Spacer(Modifier.height(24.dp))
    SectionLabel(stringResource(Res.string.shared_with_you))
    val incoming = bridge.transfers.lastOrNull { it.direction == "incoming" }
    val lastIncomingById = remember { mutableMapOf<String, Transfer>() }
    if (incoming != null) lastIncomingById[incoming.id] = incoming
    val cardSwap = aqFadeSwap()
    AnimatedContent(targetState = incoming?.id, transitionSpec = { cardSwap }, label = "incoming") { id ->
        val transfer = id?.let { lastIncomingById[it] }
        if (transfer != null) IncomingCard(transfer, bridge, openDownloads)
        else Surface(shape = RoundedCornerShape(32.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
            val qrWaiting = bridge.qrPairing == QrPairing.Receive
            if (!qrWaiting && bridge.transfers.none { !it.terminal }) {
                QrAction(stringResource(Res.string.qr_scan)) { bridge.command("scanQR") }
            }
            Column(Modifier.padding(24.dp).heightIn(min = 120.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceEvenly) {
                ReceiveReadyMark(bridge.receiving)
                Spacer(Modifier.height(12.dp))
                Text(stringResource(when {
                    qrWaiting -> Res.string.qr_waiting
                    bridge.receiving -> Res.string.waiting_to_receive
                    else -> Res.string.preparing_to_receive
                }), textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 16.sp)
                if (qrWaiting) {
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(onClick = bridge::stopQR) { Text(stringResource(Res.string.cancel)) }
                }
            }
        }
    }
    Spacer(Modifier.height(24.dp))
    SectionLabel(stringResource(Res.string.recent_files))
    Surface(onClick = openDownloads, shape = RoundedCornerShape(32.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(56.dp).background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(18.dp)), contentAlignment = Alignment.Center) { QIcon("history", null, 24, MaterialTheme.colorScheme.primary) }
            Column(Modifier.weight(1f)) {
                Text(stringResource(Res.string.quick_share_downloads), fontSize = 17.sp, fontWeight = FontWeight.Medium)
                Text(stringResource(Res.string.view_recent_downloads), fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Box(Modifier.size(28.dp).background(MaterialTheme.colorScheme.surfaceContainer, CircleShape), contentAlignment = Alignment.Center) { QIcon("chevron", null, 20) }
        }
    }
}

@Composable
private fun ReceiveReadyMark(ready: Boolean) {
    Box(Modifier.size(72.dp), contentAlignment = Alignment.Center) {
        AnimatedVisibility(visible = ready, enter = aqFadeScaleIn(), exit = aqFadeScaleOut()) {
            val color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = .65f)
            if (LocalReduceMotion.current) {
                Box(Modifier.fillMaxSize().background(color, CircleShape))
            } else {
                // This pulse runs for as long as the app waits on the home screen, and every
                // frame repaints the whole Compose scene. Advance it at about 20 fps from the
                // draw phase only, in its own layer, so it never recomposes or relayouts.
                val scale = remember { mutableFloatStateOf(PULSE_MIN_SCALE) }
                LaunchedEffect(Unit) {
                    var start = -1L
                    while (true) {
                        // Write inside the frame callback so the frame that was requested also
                        // draws the change; writing after it returns would cost a second frame.
                        withFrameMillis { now ->
                            if (start < 0) start = now
                            scale.floatValue = pulseScale(now - start)
                        }
                        delay(PULSE_FRAME_INTERVAL_MS)
                    }
                }
                Box(Modifier.fillMaxSize().graphicsLayer().drawBehind {
                    drawCircle(color, radius = size.minDimension / 2f * scale.floatValue)
                })
            }
        }
        QIcon("share", null, 40, MaterialTheme.colorScheme.primary)
    }
}

private const val PULSE_MIN_SCALE = .65f
private const val PULSE_HALF_PERIOD_MS = 1200L
private const val PULSE_FRAME_INTERVAL_MS = 40L

/** Scale of the receive pulse: eases between [PULSE_MIN_SCALE] and 1, out and back, every 2.4 s. */
internal fun pulseScale(elapsedMillis: Long): Float {
    val position = (elapsedMillis.coerceAtLeast(0L) % (PULSE_HALF_PERIOD_MS * 2)).toFloat() / PULSE_HALF_PERIOD_MS
    val linear = if (position <= 1f) position else 2f - position
    return PULSE_MIN_SCALE + (1f - PULSE_MIN_SCALE) * FastOutSlowInEasing.transform(linear)
}

@Composable
private fun IncomingCard(transfer: Transfer, bridge: AppBridge, openDownloads: () -> Unit) {
    val actionSwap = aqFadeSwap()
    Surface(shape = RoundedCornerShape(32.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth().animateContentSize(aqSpatial())) {
        Column(Modifier.padding(16.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
                Row(Modifier.heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.size(40.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape), contentAlignment = Alignment.Center) { QIcon("phone", null, 24, MaterialTheme.colorScheme.primary) }
                    Column(Modifier.weight(1f)) {
                        Text(transfer.name.ifBlank { stringResource(Res.string.nearby_device) }, fontSize = 20.sp, fontWeight = FontWeight.Medium)
                        Crossfade(targetState = transfer.state, animationSpec = aqEffects()) { state ->
                            Text(when (state) {
                                "consent" -> stringResource(Res.string.accept_request)
                                "finished" -> stringResource(Res.string.received)
                                "failed" -> stringResource(Res.string.sharing_failed)
                                "cancelled" -> stringResource(Res.string.sharing_cancelled)
                                "cancelling" -> stringResource(Res.string.cancelling_share)
                                "responding" -> stringResource(Res.string.starting_receive)
                                "saving" -> stringResource(Res.string.saving_photos)
                                else -> stringResource(Res.string.receiving)
                            }, fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    if (transfer.terminal) IconButton(onClick = { bridge.dismissTransfer(transfer.id) }) { QIcon("close", stringResource(Res.string.close)) }
                }
                Surface(shape = RoundedCornerShape(32.dp), color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(12.dp).heightIn(min = 64.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        MediaPreview(transfer.thumbnail)
                        Column(Modifier.weight(1f)) {
                            Text(if (transfer.files.isNotEmpty()) pluralStringResource(Res.plurals.file_summary, transfer.files.size, transfer.files.size, formatSize(transfer.files.sumOf { it.size })) else transfer.description.ifBlank { stringResource(Res.string.sharing_request) }, fontSize = 14.sp)
                            transfer.files.take(3).forEach { Text(it.name, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                        }
                        if (transfer.state != "consent") TransferIndicator(transfer, size = 24, strokeWidth = 2)
                    }
                }
            }
            val actionGroup = when {
                transfer.state == "consent" -> "consent"
                transfer.state == "finished" -> "finished"
                transfer.state == "failed" -> "failed"
                !transfer.terminal && transfer.state != "saving" -> "running"
                else -> "none"
            }
            AnimatedContent(targetState = actionGroup, transitionSpec = { actionSwap }, label = "actions") { group ->
                when (group) {
                    "consent" -> Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
                        Spacer(Modifier.height(0.dp))
                        if (transfer.pin.isNotBlank()) {
                            Text(stringResource(Res.string.confirmation_code, transfer.pin), fontSize = 22.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.primary)
                            Text(stringResource(Res.string.check_pin), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            OutlinedButton(onClick = { bridge.respond(transfer, false) }, modifier = Modifier.weight(1f)) { Text(stringResource(Res.string.decline)) }
                            Button(onClick = { bridge.respond(transfer, true) }, modifier = Modifier.weight(1f)) { Text(stringResource(Res.string.accept)) }
                        }
                    }
                    "finished" -> Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
                        Spacer(Modifier.height(0.dp))
                        val photoMessages = photoSaveMessages(transfer)
                        if (photoMessages.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            photoMessages.forEach { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp) }
                        }
                        transfer.urls.filter { it.startsWith("https://", true) || it.startsWith("http://", true) }.forEach { url ->
                            Text(url, maxLines = 2, overflow = TextOverflow.Ellipsis, fontSize = 14.sp)
                            TextButton(onClick = { bridge.openURL(url) }) { Text(stringResource(Res.string.open_link)) }
                        }
                        if (hasDownloadableFiles(transfer)) Button(onClick = openDownloads, modifier = Modifier.fillMaxWidth()) { Text(stringResource(Res.string.show_downloads)) }
                    }
                    "running" -> Column {
                        Spacer(Modifier.height(24.dp))
                        OutlinedButton(onClick = { bridge.cancel(transfer) }, modifier = Modifier.fillMaxWidth(), enabled = transfer.state != "cancelling") { Text(stringResource(Res.string.cancel)) }
                    }
                    "failed" -> Column {
                        Spacer(Modifier.height(24.dp))
                        Text(errorMessage(transfer.error), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                    }
                    else -> {}
                }
            }
        }
    }
}

@Composable
internal fun photoSaveMessages(transfer: Transfer): List<String> {
    if (transfer.state != "finished") return emptyList()
    return buildList {
        if (transfer.photoCleanupFailedCount > 0) add(pluralStringResource(Res.plurals.originals_retained, transfer.photoCleanupFailedCount, transfer.photoCleanupFailedCount))
        if (transfer.photoFailedCount > 0 || transfer.photoSaveError.isNotEmpty()) {
            add(if (transfer.photoFailedCount > 0) pluralStringResource(Res.plurals.photos_failed, transfer.photoFailedCount, transfer.photoFailedCount)
                else stringResource(Res.string.photo_save_failed))
            if (transfer.photoSaveError == "photo_permission_denied") add(stringResource(Res.string.allow_photos))
        }
    }
}

internal fun hasDownloadableFiles(transfer: Transfer): Boolean =
    transfer.photoSavedCount == 0 || transfer.urls.any { it.startsWith("file:", ignoreCase = true) }

@Composable
private fun SendContent(bridge: AppBridge, shareMode: Boolean = false) {
    var expanded by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf<String?>(null) }
    draft?.let { text ->
        val valid = remember(text) { isValidShareText(text) }
        AlertDialog(
            onDismissRequest = { draft = null },
            title = { Text(stringResource(Res.string.enter_text)) },
            text = {
                OutlinedTextField(value = text, onValueChange = { draft = it }, minLines = 3, maxLines = 6,
                    label = { Text(stringResource(Res.string.shared_text)) }, isError = text.isNotEmpty() && !valid,
                    supportingText = if (text.isEmpty() || valid) null else ({ Text(stringResource(Res.string.invalid_text)) }))
            },
            confirmButton = { TextButton(enabled = valid, onClick = { bridge.selectText(text); draft = null }) { Text(stringResource(Res.string.ok)) } },
            dismissButton = { TextButton(onClick = { draft = null }) { Text(stringResource(Res.string.cancel)) } },
        )
    }
    Spacer(Modifier.height(20.dp))
    Surface(shape = RoundedCornerShape(32.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth().animateContentSize(aqSpatial())) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Crossfade(targetState = bridge.selectionThumbnail.isNotEmpty(), animationSpec = aqEffects(), label = "thumbnail") { hasThumbnail ->
                    if (hasThumbnail) MediaPreview(bridge.selectionThumbnail)
                    else Box(Modifier.size(40.dp).background(MaterialTheme.colorScheme.surfaceContainer, CircleShape), contentAlignment = Alignment.Center) {
                        if (shareMode && bridge.sharePreparing && !bridge.hasSelection) {
                            CircularProgressIndicator(Modifier.size(20.dp), color = MaterialTheme.colorScheme.primary, strokeWidth = 2.dp, strokeCap = StrokeCap.Round)
                        } else {
                            QIcon(if (bridge.hasSelection) "check" else "file", null)
                        }
                    }
                }
                Column(Modifier.weight(1f)) {
                    Text(stringResource(when {
                        bridge.selectedText.isNotEmpty() -> Res.string.shared_text
                        bridge.selection.isNotEmpty() -> Res.string.selected_files
                        else -> Res.string.content_to_share
                    }), fontSize = 20.sp)
                    Text(
                        when {
                            bridge.selectedText.isNotEmpty() -> bridge.selectedText.let { if (it.length > 200) it.take(200) + "…" else it }
                            bridge.selection.isNotEmpty() -> {
                                val count = bridge.selection.sumOf { it.fileCount }
                                pluralStringResource(Res.plurals.file_count, count, count)
                            }
                            shareMode && bridge.sharePreparing -> stringResource(Res.string.preparing_content)
                            shareMode -> stringResource(Res.string.share_no_content)
                            else -> stringResource(Res.string.choose_content_to_send)
                        },
                        fontSize = 16.sp, maxLines = 3, overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (bridge.selection.isNotEmpty()) IconButton(onClick = { expanded = !expanded }) {
                    Box(Modifier.size(width = 28.dp, height = 40.dp).background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                        val chevronAngle by animateFloatAsState(if (expanded) 180f else 0f, aqSpatial(), label = "chevron")
                        QIcon("down", if (expanded) stringResource(Res.string.collapse_selection) else stringResource(Res.string.expand_selection), modifier = Modifier.rotate(chevronAngle))
                    }
                }
            }
            AnimatedVisibility(visible = expanded, enter = aqExpandFade(), exit = aqShrinkFade()) {
                Column {
                    bridge.selection.forEach { Text(it.name, Modifier.padding(top = 12.dp), maxLines = 2, overflow = TextOverflow.Ellipsis, fontSize = 14.sp) }
                }
            }
            if (!shareMode) {
                Spacer(Modifier.height(20.dp))
                val pickerPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
                Crossfade(targetState = !bridge.hasSelection, modifier = Modifier.fillMaxWidth(), animationSpec = aqEffects(), label = "actions") { noSelection ->
                    if (noSelection) {
                        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { bridge.command("selectPhotos") }, modifier = Modifier.fillMaxWidth(), contentPadding = pickerPadding) { QIcon("photo", null, 18, MaterialTheme.colorScheme.onPrimary); Spacer(Modifier.width(8.dp)); Text(stringResource(Res.string.select_photos)) }
                            Button(onClick = { bridge.command("selectFiles") }, modifier = Modifier.fillMaxWidth(), contentPadding = pickerPadding) { QIcon("file", null, 18, MaterialTheme.colorScheme.onPrimary); Spacer(Modifier.width(8.dp)); Text(stringResource(Res.string.select_files)) }
                            FilledTonalButton(onClick = { draft = bridge.selectedText }, modifier = Modifier.fillMaxWidth(), contentPadding = pickerPadding) { QIcon("text", null, 18, MaterialTheme.colorScheme.onSecondaryContainer); Spacer(Modifier.width(8.dp)); Text(stringResource(Res.string.enter_text)) }
                        }
                    } else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
                        if (bridge.selection.isEmpty()) FilledTonalButton(onClick = { draft = bridge.selectedText }) { QIcon("text", null, 18, MaterialTheme.colorScheme.onSecondaryContainer); Spacer(Modifier.width(8.dp)); Text(stringResource(Res.string.edit_text)) }
                        TextButton(onClick = { bridge.clearSelection() }) { QIcon("delete", null, 20, MaterialTheme.colorScheme.primary); Spacer(Modifier.width(8.dp)); Text(stringResource(Res.string.remove_files), fontSize = 16.sp) }
                    }
                }
            }
        }
    }
    Spacer(Modifier.height(24.dp))
    SectionLabel(stringResource(Res.string.send_to_nearby))
    Surface(shape = RoundedCornerShape(32.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth().animateContentSize(aqSpatial())) {
        val showQR = bridge.hasSelection && bridge.transfers.none { !it.terminal }
        if (showQR) QrAction(stringResource(Res.string.qr_show)) { bridge.command("startQRSend") }
        Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp, top = if (showQR) 54.dp else 16.dp)) {
            val peers = bridge.sendPeers
            val outgoing = bridge.transfers.lastOrNull { it.direction == "outgoing" }
            val busy = bridge.transfers.any { it.direction == "outgoing" && !it.terminal }
            val shownPeerIds = remember { mutableSetOf<String>() }
            val peersSwap = aqFadeSwap()
            AnimatedContent(targetState = peers.isEmpty(), transitionSpec = { peersSwap }, label = "peers") { noPeers ->
                if (noPeers) {
                    Column(Modifier.fillMaxWidth().padding(vertical = 28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(20.dp)) {
                        CircularProgressIndicator(Modifier.size(36.dp), color = MaterialTheme.colorScheme.primary, strokeWidth = 3.dp, trackColor = Color.Transparent, strokeCap = StrokeCap.Round)
                        Text(stringResource(Res.string.searching_devices), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 16.sp, textAlign = TextAlign.Center)
                        Text(stringResource(Res.string.open_quick_share), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp, textAlign = TextAlign.Center)
                    }
                } else Column {
                    peers.chunked(3).forEach { row ->
                        Row(Modifier.fillMaxWidth()) {
                            row.forEach { peer ->
                                key(peer.id) {
                                    var entered by remember { mutableStateOf(peer.id in shownPeerIds) }
                                    LaunchedEffect(Unit) { shownPeerIds += peer.id; entered = true }
                                    val transfer = bridge.transferForPeer(peer.id)
                                    val available = bridge.devices.any { it.id == peer.id }
                                    AnimatedVisibility(visible = entered, modifier = Modifier.weight(1f), enter = aqFadeScaleIn(), exit = ExitTransition.None) {
                                        Column(Modifier.clip(RoundedCornerShape(24.dp))
                                            .clickable(enabled = available && !busy && bridge.hasSelection, onClickLabel = if (transfer == null) stringResource(Res.string.send) else stringResource(Res.string.send_again)) { bridge.send(peer) }
                                            .padding(vertical = 16.dp, horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                            Box(Modifier.size(60.dp), contentAlignment = Alignment.Center) {
                                                if (transfer?.terminal != true) {
                                                    val avatarSize by animateDpAsState(if (transfer == null) 60.dp else 44.dp, aqSpatial(), label = "avatar")
                                                    val avatarIconSize by animateFloatAsState(if (transfer == null) 32f else 24f, aqSpatial(), label = "avatarIcon")
                                                    Box(Modifier.size(avatarSize).background(MaterialTheme.colorScheme.primaryContainer, CircleShape), contentAlignment = Alignment.Center) {
                                                        QIcon(when (peer.type) { 3 -> "laptop"; 2 -> "tablet"; else -> "phone" }, null, avatarIconSize.toInt(), MaterialTheme.colorScheme.onPrimaryContainer)
                                                    }
                                                }
                                                if (transfer != null) TransferIndicator(transfer, size = 60, strokeWidth = 4)
                                            }
                                            Text(peer.name.ifBlank { stringResource(Res.string.nearby_device) }, Modifier.padding(top = 12.dp), fontSize = 16.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                            Crossfade(targetState = transfer?.let { transferStatus(it) }, animationSpec = aqEffects()) { status ->
                                                Text(status ?: when (peer.type) { 3 -> stringResource(Res.string.computer); 2 -> stringResource(Res.string.tablet); else -> stringResource(Res.string.phone) },
                                                    fontSize = 14.sp, color = if (transfer?.state == "failed") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                                            }
                                        }
                                    }
                                }
                            }
                            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
            if (shareMode && (peers.isEmpty() || outgoing?.state == "failed")) {
                // Make the limitation stand out with a clearly colored caution background
                // and a high-contrast foreground in both themes, plus a decorative warning
                // icon (label = null keeps it out of the screen reader, so the heading is
                // announced once) instead of relying on color alone.
                Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.errorContainer, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            QIcon("warning", null, 20, MaterialTheme.colorScheme.onErrorContainer)
                            Text(stringResource(Res.string.help_lim_2_title), color = MaterialTheme.colorScheme.onErrorContainer, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        }
                        Text(stringResource(Res.string.help_lim_2), color = MaterialTheme.colorScheme.onErrorContainer, fontSize = 13.sp)
                    }
                }
            }
            // Keep consent and cancellation reachable even after the peer leaves discovery.
            var lastOutgoing by remember { mutableStateOf<Transfer?>(null) }
            if (outgoing != null) lastOutgoing = outgoing
            AnimatedVisibility(visible = outgoing != null, enter = aqExpandFade(), exit = aqShrinkFade()) {
                lastOutgoing?.let { OutgoingActions(it, bridge) }
            }
        }
    }
}

@Composable
private fun transferStatus(transfer: Transfer): String = when (transfer.state) {
    "connecting" -> stringResource(Res.string.connecting)
    "consent", "waiting" -> stringResource(Res.string.waiting_approval)
    "responding" -> stringResource(Res.string.starting_receive)
    "cancelling" -> stringResource(Res.string.cancelling)
    "sending" -> stringResource(Res.string.sending)
    "receiving" -> stringResource(Res.string.receiving_short)
    "saving" -> stringResource(Res.string.saving_photos)
    "finished" -> if (transfer.direction == "incoming") stringResource(Res.string.received) else stringResource(Res.string.sent)
    "cancelled" -> stringResource(Res.string.cancelled)
    else -> if (transfer.direction == "incoming") stringResource(Res.string.receive_failed) else stringResource(Res.string.send_failed)
}

@Composable
private fun TransferIndicator(transfer: Transfer, size: Int, strokeWidth: Int) {
    val status = transferStatus(transfer)
    val kind = when {
        transfer.terminal -> "terminal"
        (transfer.state == "sending" || transfer.state == "receiving") && transfer.progress > 0f -> "determinate"
        else -> "indeterminate"
    }
    val badge = aqBadgeTransform()
    val swap = aqFadeSwapFlat()
    val progress by animateFloatAsState(transfer.progress, ProgressIndicatorDefaults.ProgressAnimationSpec)
    Box(Modifier.size(size.dp).semantics { stateDescription = status }, contentAlignment = Alignment.Center) {
        AnimatedContent(targetState = kind, transitionSpec = { if (targetState == "terminal") badge else swap }, label = "indicator") { k ->
            when (k) {
                "terminal" -> {
                    val contentColor = when (transfer.state) {
                        "failed" -> MaterialTheme.colorScheme.onError
                        "cancelled" -> MaterialTheme.colorScheme.surface
                        else -> MaterialTheme.colorScheme.onPrimary
                    }
                    Box(Modifier.fillMaxSize().background(if (transfer.state == "failed") MaterialTheme.colorScheme.error else if (transfer.state == "cancelled") MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary, CircleShape), contentAlignment = Alignment.Center) {
                        when (transfer.state) {
                            "failed" -> Text("!", color = contentColor, fontSize = (if (size > 24) 30 else 18).sp, fontWeight = FontWeight.Bold)
                            else -> QIcon(if (transfer.state == "finished") "check" else "close", null, if (size > 24) 24 else 16, contentColor)
                        }
                    }
                }
                "determinate" -> CircularProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.primary, strokeWidth = strokeWidth.dp,
                    trackColor = if (size > 24) MaterialTheme.colorScheme.outlineVariant else Color.Transparent, strokeCap = StrokeCap.Round, gapSize = 0.dp)
                else ->
                    // shortcut: use Material's indeterminate motion until the original timing is measured.
                    CircularProgressIndicator(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.primary, strokeWidth = strokeWidth.dp,
                        trackColor = if (size > 24) MaterialTheme.colorScheme.outlineVariant else Color.Transparent, strokeCap = StrokeCap.Round, gapSize = 0.dp)
            }
        }
    }
}

@Composable
private fun OutgoingActions(transfer: Transfer, bridge: AppBridge) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (transfer.thumbnail.isNotEmpty() && transfer.thumbnail != bridge.selectionThumbnail) MediaPreview(transfer.thumbnail)
        if (transfer.peer == null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                TransferIndicator(transfer, size = 24, strokeWidth = 2)
                Text(stringResource(Res.string.peer_status, transfer.name.ifBlank { stringResource(Res.string.nearby_device) }, transferStatus(transfer)), fontSize = 16.sp)
            }
        }
        if (transfer.state == "waiting" && transfer.pin.isNotBlank()) {
            Text(stringResource(Res.string.confirmation_code, transfer.pin), color = MaterialTheme.colorScheme.primary, fontSize = 22.sp)
            Text(stringResource(Res.string.check_code), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
        }
        if (transfer.state == "failed") Text(errorMessage(transfer.error), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
        if (!transfer.terminal) {
            OutlinedButton(onClick = { bridge.cancel(transfer) }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(Res.string.cancel)) }
        } else {
            TextButton(onClick = { bridge.dismissTransfer(transfer.id) }, modifier = Modifier.align(Alignment.End)) { Text(stringResource(Res.string.close)) }
        }
    }
}

@Composable
private fun LogsContent(bridge: AppBridge) {
    var filter by rememberSaveable { mutableStateOf("all") }
    var query by rememberSaveable { mutableStateOf("") }
    var opened by remember { mutableStateOf<LogEntry?>(null) }
    val filtered = remember(bridge.logs, filter, query) { filterLogs(bridge.logs, filter, query) }
    val reversed = remember(filtered) { filtered.asReversed() }
    opened?.let { entry -> LogEntryDialog(entry) { opened = null } }
    LazyColumn(
        Modifier.widthIn(max = 600.dp).fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "controls") {
            Surface(shape = RoundedCornerShape(32.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    val canClear = bridge.logs.isNotEmpty() || bridge.logsError.isNotEmpty()
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(Res.string.logs), fontSize = 20.sp, fontWeight = FontWeight.Medium)
                            val countText = if (filtered.size == bridge.logs.size) {
                                pluralStringResource(Res.plurals.log_count, bridge.logs.size, bridge.logs.size)
                            } else {
                                stringResource(Res.string.log_filtered_count, filtered.size, bridge.logs.size)
                            }
                            Text(countText, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        AnimatedVisibility(visible = bridge.logsLoading, enter = aqFadeScaleIn(), exit = aqFadeScaleOut()) {
                            CircularProgressIndicator(Modifier.size(20.dp), color = MaterialTheme.colorScheme.primary, strokeWidth = 2.dp, strokeCap = StrokeCap.Round)
                        }
                        TextButton(
                            onClick = { bridge.clearLogs() },
                            enabled = canClear,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        ) {
                            QIcon("delete", null, 18, LocalContentColor.current)
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(Res.string.clear_logs), maxLines = 1, softWrap = false)
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { bridge.refreshLogs() },
                            enabled = !bridge.logsLoading,
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                        ) {
                            QIcon("refresh", null, 18, if (bridge.logsLoading) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(Res.string.refresh_logs), maxLines = 1, softWrap = false)
                        }
                        Button(
                            onClick = { bridge.exportLogs() },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                        ) {
                            QIcon("export", null, 18, MaterialTheme.colorScheme.onPrimary)
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(Res.string.export_logs), maxLines = 1, softWrap = false)
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            "all" to stringResource(Res.string.log_filter_all),
                            "airquick" to stringResource(Res.string.log_filter_airquick),
                            "errors" to stringResource(Res.string.log_filter_errors),
                        ).forEach { (key, label) ->
                            FilterChip(
                                selected = filter == key,
                                onClick = { filter = key },
                                label = { Text(label, maxLines = 1, softWrap = false) },
                            )
                        }
                    }
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        placeholder = { Text(stringResource(Res.string.log_search_hint)) },
                        trailingIcon = if (query.isNotEmpty()) {
                            { IconButton(onClick = { query = "" }) { QIcon("close", stringResource(Res.string.clear_search), 18) } }
                        } else null,
                    )
                }
            }
        }
        item(key = "error") {
            AnimatedVisibility(visible = bridge.logsError.isNotEmpty(), enter = fadeIn(aqEffects()), exit = fadeOut(aqEffects())) {
                Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(Res.string.logs_unavailable), Modifier.padding(16.dp), color = MaterialTheme.colorScheme.error, fontSize = 14.sp)
                }
            }
        }
        item(key = "empty") {
            AnimatedVisibility(visible = bridge.logsError.isEmpty() && reversed.isEmpty() && !bridge.logsLoading, enter = fadeIn(aqEffects()), exit = fadeOut(aqEffects())) {
                Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(32.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        QIcon("logs_outline", null, 36, MaterialTheme.colorScheme.primary)
                        Text(
                            if (bridge.logs.isEmpty()) stringResource(Res.string.no_logs) else stringResource(Res.string.no_matching_logs),
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        if (bridge.logsError.isEmpty()) {
            items(reversed, key = { it.id }, contentType = { "log" }) { entry ->
                LogEntryCard(entry) { opened = entry }
            }
        }
    }
}

private val LogCardShape = RoundedCornerShape(16.dp)

@Composable
private fun logLevelColor(level: String): Color = when (level) {
    "error", "fault" -> MaterialTheme.colorScheme.error
    "notice" -> MaterialTheme.colorScheme.primary
    else -> MaterialTheme.colorScheme.onSurfaceVariant
}

/**
 * One row of the log list. Rows are deliberately plain: thousands of them scroll past, and
 * a gesture coroutine inside a row (SelectionContainer, clickable) is cancelled with an
 * exception each time the row leaves the screen, which stalls Kotlin/Native frames. Text
 * selection lives in [LogEntryDialog], opened with a coroutine-free [lightTap].
 */
@Composable
private fun LogEntryCard(entry: LogEntry, onOpen: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth()
            .background(colors.surface, LogCardShape)
            .lightTap(onOpen)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        LogEntryHeader(entry)
        Text(entry.message, fontSize = 12.sp, lineHeight = 16.sp, fontFamily = FontFamily.Monospace)
    }
}

@Composable
private fun LogEntryHeader(entry: LogEntry) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (entry.timeText.isNotEmpty()) {
            Text(entry.timeText, fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = muted)
        }
        Text(entry.level.uppercase(), fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = logLevelColor(entry.level))
        if (entry.category.isNotEmpty()) {
            Text(entry.category, Modifier.weight(1f), fontSize = 11.sp, color = muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** The full entry with selectable text, so it can still be copied from the plain list rows. */
@Composable
private fun LogEntryDialog(entry: LogEntry, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        text = {
            SelectionContainer {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LogEntryHeader(entry)
                    Text(entry.message, fontSize = 13.sp, lineHeight = 18.sp, fontFamily = FontFamily.Monospace)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.close)) } },
    )
}

@Composable
private fun Downloads(bridge: AppBridge, modifier: Modifier) {
    var pendingDelete by remember { mutableStateOf<SharedFile?>(null) }
    var confirmDeleteAll by remember { mutableStateOf(false) }
    LaunchedEffect(bridge.history) {
        if (bridge.history.isEmpty()) confirmDeleteAll = false
        pendingDelete?.let { target ->
            if (bridge.history.none { it.url == target.url }) pendingDelete = null
        }
    }
    LazyColumn(modifier, contentPadding = PagePadding) {
        item(key = "header", contentType = "header") {
            Column {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        stringResource(Res.string.quick_share_downloads),
                        Modifier.weight(1f).padding(start = 8.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 14.sp,
                    )
                    if (bridge.history.isNotEmpty()) {
                        TextButton(
                            onClick = { confirmDeleteAll = true },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        ) {
                            QIcon("delete", null, 18, LocalContentColor.current)
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(Res.string.delete_all_downloads), maxLines = 1, softWrap = false)
                        }
                    }
                }
                Text(
                    stringResource(Res.string.downloads_description),
                    Modifier.padding(start = 8.dp, top = if (bridge.history.isEmpty()) 8.dp else 4.dp, bottom = 16.dp),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (bridge.history.isEmpty()) item(key = "empty", contentType = "empty") {
            Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(32.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    QIcon("history", null, 36, MaterialTheme.colorScheme.primary)
                    Text(stringResource(Res.string.no_downloads), textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        itemsIndexed(bridge.history, key = { index, file -> "${file.url}-$index" }, contentType = { _, _ -> "file" }) { _, file ->
            DownloadRow(file, onShare = { bridge.share(file) }, onDelete = { pendingDelete = file })
        }
    }
    pendingDelete?.let { file ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(stringResource(Res.string.delete_download_title)) },
            text = { Text(stringResource(Res.string.delete_download_message, file.name)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDelete = null
                        bridge.deleteDownload(file)
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) { Text(stringResource(Res.string.delete)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text(stringResource(Res.string.cancel)) }
            },
        )
    }
    if (confirmDeleteAll) {
        AlertDialog(
            onDismissRequest = { confirmDeleteAll = false },
            title = { Text(stringResource(Res.string.delete_all_downloads_title)) },
            text = { Text(pluralStringResource(Res.plurals.delete_all_downloads_message, bridge.history.size, bridge.history.size)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDeleteAll = false
                        bridge.deleteAllDownloads()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) { Text(stringResource(Res.string.delete_all_downloads)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteAll = false }) { Text(stringResource(Res.string.cancel)) }
            },
        )
    }
}

@Composable
private fun DownloadRow(file: SharedFile, onShare: () -> Unit, onDelete: () -> Unit) {
    Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier
                    .weight(1f)
                    .clickable(onClickLabel = stringResource(Res.string.open_share), onClick = onShare)
                    .padding(start = 16.dp, top = 16.dp, bottom = 16.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                QIcon("file", null, 28, MaterialTheme.colorScheme.primary)
                Column(Modifier.weight(1f)) {
                    Text(file.name, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(formatSize(file.size), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                }
            }
            IconButton(onClick = onDelete, modifier = Modifier.padding(end = 4.dp)) {
                QIcon("delete", stringResource(Res.string.delete_download, file.name), 20, MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun Settings(bridge: AppBridge, openLicenses: () -> Unit) {
    Text("AirQuickApp", Modifier.padding(start = 8.dp, bottom = 24.dp), fontSize = 32.sp)
    var editing by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    Surface(onClick = { name = bridge.deviceName; editing = true }, shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) { Text(stringResource(Res.string.device_name), fontSize = 17.sp); Text(bridge.deviceName, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp) }
    }
    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
        Column(Modifier.padding(20.dp)) {
            Text(stringResource(Res.string.media_destination), fontSize = 17.sp)
            listOf("photos" to stringResource(Res.string.photo_library), "app" to stringResource(Res.string.in_app)).forEach { (value, label) ->
                Row(Modifier.fillMaxWidth().selectable(selected = bridge.mediaSaveDestination == value, role = Role.RadioButton, onClick = { bridge.requestMediaSaveDestination(value) }), verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = bridge.mediaSaveDestination == value, onClick = null)
                    Text(label, Modifier.padding(start = 8.dp), fontSize = 14.sp)
                }
            }
            Text(stringResource(Res.string.media_destination_description), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(Res.string.app), fontSize = 17.sp)
            val version = bridge.appVersion.takeIf { it.isNotBlank() }?.let { if (bridge.appBuild.isBlank()) it else stringResource(Res.string.version_build, it, bridge.appBuild) } ?: stringResource(Res.string.loading_info)
            Text("AirQuickApp · $version", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
        }
    }
    Surface(onClick = { bridge.openURL("https://github.com/yyyywaiwai/AirQuickApp") }, shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
        Text("GitHub", Modifier.padding(20.dp), fontSize = 17.sp)
    }
    Surface(onClick = openLicenses, shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(Res.string.licenses), Modifier.padding(20.dp), fontSize = 17.sp)
    }
    if (editing) AlertDialog(onDismissRequest = { editing = false }, title = { Text(stringResource(Res.string.device_name)) }, text = {
        Column {
            OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true, label = { Text(stringResource(Res.string.device_name)) }, isError = !isValidDeviceName(name))
            Text(stringResource(Res.string.device_name_hint), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }, confirmButton = {
        TextButton(onClick = { if (bridge.setDeviceName(name)) editing = false }, enabled = isValidDeviceName(name)) { Text(stringResource(Res.string.save)) }
    }, dismissButton = { TextButton(onClick = { editing = false }) { Text(stringResource(Res.string.cancel)) } })
}

@Composable
private fun Licenses(modifier: Modifier) {
    var expanded by remember { mutableStateOf<Int?>(null) }
    val notices = licenseNotices()
    val openText = expanded?.let { notices.getOrNull(it)?.text }
    // A notice runs to hundreds of lines; as separate list items only the visible part is laid out and drawn.
    val chunks = remember(openText) { openText?.let(::licenseChunks).orEmpty() }
    val fadeIn = aqEffects<Float>()
    val fadeOut = aqEffects<Float>()
    val placement = aqSpatial<IntOffset>()
    val surface = MaterialTheme.colorScheme.surface
    LazyColumn(modifier, contentPadding = PagePadding) {
        notices.forEachIndexed { index, notice ->
            val open = expanded == index
            item(key = "notice-$index", contentType = "notice") {
                LicenseHeader(notice, open, Modifier.animateItem(fadeInSpec = null, placementSpec = placement, fadeOutSpec = null)) {
                    expanded = if (expanded == index) null else index
                }
            }
            if (open) items(chunks.size, key = { "text-$index-$it" }, contentType = { "text" }) { chunk ->
                val last = chunk == chunks.lastIndex
                Text(
                    chunks[chunk],
                    Modifier.animateItem(fadeIn, placement, fadeOut).fillMaxWidth()
                        .background(surface, if (last) LicenseBottomShape else RectangleShape)
                        .padding(start = 20.dp, end = 20.dp, bottom = if (last) 20.dp else 0.dp),
                    fontSize = 13.sp,
                )
            }
            item(key = "gap-$index", contentType = "gap") {
                Spacer(Modifier.animateItem(fadeInSpec = null, placementSpec = placement, fadeOutSpec = null).height(8.dp))
            }
        }
    }
}

private val LicenseShape = RoundedCornerShape(20.dp)
private val LicenseTopShape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
private val LicenseBottomShape = RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp)

@Composable
private fun LicenseHeader(notice: LicenseNotice, open: Boolean, modifier: Modifier, onToggle: () -> Unit) {
    Row(
        modifier.fillMaxWidth()
            .clip(if (open) LicenseTopShape else LicenseShape)
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onToggle)
            .padding(20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(notice.name, fontSize = 18.sp, fontWeight = FontWeight.Medium)
            Text(notice.license, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        val chevronAngle by animateFloatAsState(if (open) 180f else 0f, aqSpatial(), label = "chevron")
        QIcon("down", if (open) stringResource(Res.string.close) else stringResource(Res.string.expand), 24, modifier = Modifier.rotate(chevronAngle))
    }
}

private const val LICENSE_CHUNK_MIN_LINES = 24
private const val LICENSE_CHUNK_MAX_LINES = 48

/**
 * Splits [text] into consecutive blocks that rejoin with "\n" into the original. A block ends
 * at the first blank line after [LICENSE_CHUNK_MIN_LINES] lines, or after [LICENSE_CHUNK_MAX_LINES].
 */
internal fun licenseChunks(text: String): List<String> {
    val lines = text.split('\n')
    val chunks = mutableListOf<String>()
    var start = 0
    for (i in lines.indices) {
        val size = i - start + 1
        if (i == lines.lastIndex || size >= LICENSE_CHUNK_MAX_LINES || (size >= LICENSE_CHUNK_MIN_LINES && lines[i].isBlank())) {
            chunks += lines.subList(start, i + 1).joinToString("\n")
            start = i + 1
        }
    }
    return chunks
}

@Composable
internal fun QIcon(kind: String, label: String?, size: Int = 24, color: Color = MaterialTheme.colorScheme.onSurface, modifier: Modifier = Modifier) {
    val resource = when (kind) {
        "share" -> Res.drawable.quick_share
        "qr" -> Res.drawable.qs_qr
        "back" -> Res.drawable.qs_arrow_back
        "delete" -> Res.drawable.qs_delete
        "download" -> Res.drawable.qs_download_filled
        "download_outline" -> Res.drawable.qs_download_outline
        "upload" -> Res.drawable.qs_upload_filled
        "upload_outline" -> Res.drawable.qs_upload_outline
        "logs" -> Res.drawable.qs_logs_filled
        "logs_outline" -> Res.drawable.qs_logs_outline
        "refresh" -> Res.drawable.qs_refresh
        "export" -> Res.drawable.qs_export
        "help" -> Res.drawable.qs_help
        "history" -> Res.drawable.qs_history
        "more" -> Res.drawable.qs_more
        "phone" -> Res.drawable.qs_phone
        "tablet" -> Res.drawable.qs_tablet
        "laptop" -> Res.drawable.qs_laptop
        "file" -> Res.drawable.qs_description
        "photo" -> Res.drawable.qs_photo
        "text" -> Res.drawable.qs_text_fields
        "check" -> Res.drawable.qs_check
        "chevron" -> Res.drawable.qs_chevron_right
        "up" -> Res.drawable.qs_expand_less
        "down" -> Res.drawable.qs_expand_more
        "close" -> Res.drawable.qs_close
        "warning" -> Res.drawable.qs_warning
        else -> error("Unknown icon: $kind")
    }
    Icon(painterResource(resource), label, modifier.size(size.dp), tint = color)
}

@Composable
fun errorMessage(code: String): String = when (code) {
    "qr_invalid" -> stringResource(Res.string.qr_invalid)
    "qr_camera" -> stringResource(Res.string.qr_camera)
    "qr_unavailable" -> stringResource(Res.string.qr_unavailable)
    "qr_expired" -> stringResource(Res.string.qr_expired)
    "invalid_text" -> stringResource(Res.string.invalid_text)
    "background_expired" -> stringResource(Res.string.error_background_expired)
    "permission_denied" -> stringResource(Res.string.error_permission)
    "invalid_files", "invalid_urls", "invalid_file" -> stringResource(Res.string.error_files)
    "invalid_device_name" -> stringResource(Res.string.error_device_name)
    "device_not_found", "unknown_device" -> stringResource(Res.string.error_device_missing)
    "cancel_no_space", "insufficient_space" -> stringResource(Res.string.error_space)
    "cancel_timeout", "timedOut" -> stringResource(Res.string.error_timeout)
    "delete_failed" -> stringResource(Res.string.error_delete_download)
    else -> stringResource(Res.string.error_generic)
}
