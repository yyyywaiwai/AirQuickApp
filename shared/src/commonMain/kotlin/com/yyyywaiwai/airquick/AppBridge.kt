package com.yyyywaiwai.airquick

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.serialization.json.*
import kotlin.random.Random

data class AppError(val code: String, val message: String = "")

data class Peer(val id: String, val name: String, val type: Int = 0)
internal sealed interface QrPairing {
    class Send(val image: String) : QrPairing
    data object Receive : QrPairing
}
/** [id] is the entry's position in the loaded log, oldest first; it keys the entry in the list. */
data class LogEntry(val time: Long, val level: String, val category: String, val message: String, val timeText: String = "", val id: Int = 0)
data class SharedFile(val name: String, val url: String, val size: Long = 0, val fileCount: Int = 1)
/** A screen requested from outside the UI, e.g. a Control Center control or a Shortcut. */
data class NavigationRequest(val tab: String, val serial: Int)
data class Transfer(
    val id: String,
    val direction: String,
    val state: String,
    val name: String = "",
    val pin: String = "",
    val progress: Float = 0f,
    val files: List<SharedFile> = emptyList(),
    val error: String = "",
    val description: String = "",
    val urls: List<String> = emptyList(),
    val peer: Peer? = null,
    val photoSavedCount: Int = 0,
    val photoFailedCount: Int = 0,
    val photoSaveError: String = "",
    val photoCleanupFailedCount: Int = 0,
    val thumbnail: String = "",
) {
    val terminal get() = state in setOf("finished", "failed", "cancelled")
}

class AppBridge(initialDeviceType: Int = 0) {
    private val terminalIds = linkedSetOf<String>()
    var onCommand: ((String) -> Unit)? = null
    var deviceName by mutableStateOf("AirQuickApp")
        private set
    var deviceType by mutableStateOf(initialDeviceType)
        private set
    var mediaSaveDestination by mutableStateOf("photos")
        private set
    var appVersion by mutableStateOf("")
        private set
    var appBuild by mutableStateOf("")
        private set
    var receiving by mutableStateOf(false)
        private set
    var discovering by mutableStateOf(false)
        private set
    var devices by mutableStateOf(emptyList<Peer>())
        private set
    internal var qrPairing by mutableStateOf<QrPairing?>(null)
        private set
    internal var qrLinkId by mutableStateOf<String?>(null)
        private set
    var selection by mutableStateOf(emptyList<SharedFile>())
        private set
    var selectedText by mutableStateOf("")
        private set
    val hasSelection get() = selection.isNotEmpty() || selectedText.isNotEmpty()
    var selectionThumbnail by mutableStateOf("")
        private set
    var sharePreparing by mutableStateOf(false)
        private set
    var history by mutableStateOf(emptyList<SharedFile>())
        private set
    var transfers by mutableStateOf(emptyList<Transfer>())
        private set
    var error by mutableStateOf<AppError?>(null)
        private set
    var logs by mutableStateOf(emptyList<LogEntry>())
        private set
    var logsLoading by mutableStateOf(false)
        private set
    var logsError by mutableStateOf("")
        private set
    var onboarding by mutableStateOf(false)
        private set

    var reduceMotion by mutableStateOf(false)
        private set
    var navigationRequest by mutableStateOf<NavigationRequest?>(null)
        private set
    private var navigationSerial = 0

    // Keep the latest transfer visible even if its peer disappears from discovery.
    val sendPeers: List<Peer> get() {
        val lastPeer = transfers.lastOrNull { it.direction == "outgoing" && it.peer != null }?.peer
        return if (lastPeer != null && devices.none { it.id == lastPeer.id }) devices + lastPeer else devices
    }

    fun transferForPeer(peerId: String): Transfer? =
        transfers.lastOrNull { it.direction == "outgoing" && it.peer?.id == peerId }

    // Native events are partial: progress must preserve the earlier PIN and file metadata.
    fun update(json: String) {
        val event = runCatching { Json.parseToJsonElement(json) as? JsonObject }.getOrNull() ?: return
        when (event.string("type")) {
            "status" -> {
                event.string("deviceName").takeIf { it.isNotBlank() }?.let { deviceName = it }
                event.nonnegativeInt("deviceType")?.takeIf { it in 1..2 }?.let { deviceType = it }
                event.string("mediaSaveDestination").takeIf { it in setOf("photos", "app") }?.let { mediaSaveDestination = it }
                event.string("appVersion").takeIf { it.isNotBlank() }?.let { appVersion = it }
                event.string("appBuild").takeIf { it.isNotBlank() }?.let { appBuild = it }
                (event["receiving"] as? JsonPrimitive)?.booleanOrNull?.let { receiving = it }
                (event["discovering"] as? JsonPrimitive)?.booleanOrNull?.let { discovering = it }
            }
            "devices" -> devices = event.array("devices").mapNotNull { value ->
                val peer = value as? JsonObject ?: return@mapNotNull null
                val id = peer.string("id")
                if (id.isBlank()) null else Peer(id, peer.string("name"), peer.number("type").toInt())
            }.distinctBy { it.id }.sortedWith(compareBy(Peer::name, Peer::id))
            "qrLink" -> {
                qrLinkId = event.string("id").takeIf { it.isNotBlank() }
                if (qrLinkId != null) navigationRequest = NavigationRequest("receive", ++navigationSerial)
            }
            "qr" -> {
                // Each pairing gets a fresh, natively filtered device list. Never
                // treat a previous discovery result as a scan of this code.
                qrPairing = when (event.string("mode")) {
                    "send" -> QrPairing.Send(event.string("image").takeIf { it.length <= 131072 }.orEmpty())
                    "receive" -> QrPairing.Receive
                    "off" -> null
                    else -> return
                }
                devices = emptyList()
            }
            "selection" -> {
                selectedText = ""
                selection = event.files("files")
                selectionThumbnail = event.thumbnail().orEmpty()
                sharePreparing = false
            }
            "sharePreparation" -> (event["preparing"] as? JsonPrimitive)?.booleanOrNull?.let { sharePreparing = it }
            "onboarding" -> (event["show"] as? JsonPrimitive)?.booleanOrNull?.let { onboarding = it }
            "accessibility" -> (event["reduceMotion"] as? JsonPrimitive)?.booleanOrNull?.let { reduceMotion = it }
            "navigate" -> event.string("screen").takeIf { it in setOf("receive", "send") }?.let { tab ->
                // Opening a shortcut must not cancel a QR session or hide a pending transfer.
                val direction = if (tab == "receive") "incoming" else "outgoing"
                if (qrPairing != null || qrLinkId != null || transfers.any { !it.terminal && it.direction != direction }) return
                navigationRequest = NavigationRequest(tab, ++navigationSerial)
            }
            "selectionThumbnail" -> {
                val urls = event.array("urls").map { (it as? JsonPrimitive)?.contentOrNull }
                if (selection.isNotEmpty() && urls == selection.map { it.url }) {
                    event.thumbnail()?.let { selectionThumbnail = it }
                }
            }
            "history" -> history = event.files("files")
            "logs" -> {
                logs = event.array("entries").mapNotNull { value ->
                    val entry = value as? JsonObject ?: return@mapNotNull null
                    val message = entry.string("message")
                    if (message.isEmpty()) null
                    else {
                        val time = (entry["time"] as? JsonPrimitive)?.doubleOrNull?.takeIf { it.isFinite() && it >= 0 }?.toLong() ?: 0L
                        val timeText = entry.string("timeText").ifBlank { formatLogTimestamp(time) }
                        LogEntry(time, entry.string("level").ifBlank { "default" }, entry.string("category"), message, timeText)
                    }
                }.takeLast(MAX_LOG_ENTRIES).mapIndexed { index, entry -> entry.copy(id = index) }
                logsError = event.string("error")
                logsLoading = false
            }
            "error" -> error = AppError(event.string("code"), event.string("message"))
            "transfer" -> {
                val id = event.string("id")
                val state = event.string("state")
                if (id.isBlank() || state !in transferStates || id in terminalIds) return
                val old = transfers.find { it.id == id }
                if (old?.terminal == true) return
                val direction = event.string("direction").ifBlank { old?.direction.orEmpty() }
                if (direction !in setOf("incoming", "outgoing") || (old != null && old.direction != direction)) return
                if (state == "saving" && direction != "incoming") return
                if (old?.state == "saving" && state !in setOf("saving", "finished")) return
                val progress = (event["progress"] as? JsonPrimitive)?.floatOrNull
                val updated = Transfer(
                    id, direction, state,
                    event.string("deviceName").ifBlank { old?.name ?: "" },
                    event.string("pin").ifBlank { old?.pin.orEmpty() },
                    if (state == "finished") 1f else progress?.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: old?.progress ?: 0f,
                    if (event["files"] is JsonArray) event.files("files") else old?.files.orEmpty(),
                    event.string("error"), event.string("textDescription").ifBlank { old?.description.orEmpty() },
                    if (event["urls"] is JsonArray) event.array("urls").mapNotNull { (it as? JsonPrimitive)?.contentOrNull } else old?.urls.orEmpty(),
                    old?.peer,
                    event.nonnegativeInt("photoSavedCount") ?: old?.photoSavedCount ?: 0,
                    event.nonnegativeInt("photoFailedCount") ?: old?.photoFailedCount ?: 0,
                    (event["photoSaveError"] as? JsonPrimitive)?.contentOrNull ?: old?.photoSaveError.orEmpty(),
                    event.nonnegativeInt("photoCleanupFailedCount") ?: old?.photoCleanupFailedCount ?: 0,
                    event.thumbnail() ?: old?.thumbnail.orEmpty(),
                )
                transfers = (transfers.filterNot { it.id == id } + updated).takeLast(32)
                if (updated.terminal) {
                    terminalIds.add(id)
                    if (terminalIds.size > 128) terminalIds.remove(terminalIds.first())
                }
                if (state == "finished" && direction == "incoming") command("listDownloads")
            }
        }
    }

    fun command(action: String) = sendJson(buildJsonObject { put("action", action) })

    internal fun resolveQRLink(id: String, accept: Boolean) {
        if (id != qrLinkId || (accept && (onboarding || !receiving))) return
        qrLinkId = null
        sendJson(buildJsonObject {
            put("action", "resolveQRLink"); put("id", id); put("accept", accept)
        })
    }

    internal fun stopQR() {
        if (qrPairing == null) return
        qrPairing = null
        devices = emptyList()
        command("stopQR")
    }

    fun selectTab(receive: Boolean) {
        command(if (receive) "stopDiscovery" else "stopReceiving")
        command(if (receive) "startReceiving" else "startDiscovery")
    }

    fun consumeNavigation(request: NavigationRequest) {
        if (navigationRequest == request) navigationRequest = null
    }

    fun clearSelection() {
        if (qrPairing is QrPairing.Send) stopQR()
        selection = emptyList(); selectionThumbnail = ""; selectedText = ""
    }

    fun selectText(text: String) {
        sharePreparing = false
        if (!isValidShareText(text)) { error = AppError("invalid_text"); return }
        clearSelection()
        selectedText = text
    }

    fun refreshLogs() {
        if (logsLoading) return
        logsLoading = true
        command("loadLogs")
    }
    fun clearLogs() {
        logs = emptyList()
        logsError = ""
        logsLoading = false
        command("clearLogs")
    }
    fun exportLogs() = command("exportLogs")
    fun completeOnboarding() {
        if (!onboarding) return
        onboarding = false
        command("onboardingSeen")
    }
    fun clearError() { error = null }
    fun setDeviceName(name: String): Boolean {
        val normalized = name.trim()
        if (!isValidDeviceName(normalized)) return false
        sendJson(buildJsonObject { put("action", "setDeviceName"); put("deviceName", normalized) })
        return true
    }
    fun requestMediaSaveDestination(destination: String) {
        if (destination !in setOf("photos", "app")) return
        sendJson(buildJsonObject { put("action", "setMediaSaveDestination"); put("mediaSaveDestination", destination) })
    }
    fun dismissTransfer(id: String) { transfers = transfers.filterNot { it.id == id && it.terminal } }

    fun send(peer: Peer) = send(peer, null)

    internal fun send(peer: Peer, pairing: QrPairing.Send?) {
        // Do not let a delayed tap from a dismissed dialog fall back to a normal send.
        if (pairing !== qrPairing || (pairing != null && peer !in devices)) return
        if (!hasSelection || transfers.any { !it.terminal && it.direction == "outgoing" }) return
        if (pairing != null) {
            qrPairing = null
            devices = emptyList()
        }
        val id = Random.nextLong().toULong().toString(16) + Random.nextLong().toULong().toString(16)
        transfers = transfers.filterNot { it.direction == "outgoing" && it.terminal } +
            Transfer(id, "outgoing", "connecting", peer.name, files = selection, peer = peer, thumbnail = selectionThumbnail)
        sendJson(buildJsonObject {
            put("action", "send"); put("id", id); put("deviceId", peer.id)
            if (pairing != null) put("qr", true)
            if (selectedText.isNotEmpty()) put("text", selectedText)
            else putJsonArray("urls") { selection.forEach { add(it.url) } }
        })
    }

    fun respond(transfer: Transfer, accept: Boolean) {
        if (transfers.none { it.id == transfer.id && it.state == "consent" }) return
        transfers = transfers.map { if (it.id == transfer.id) it.copy(state = if (accept) "responding" else "cancelling") else it }
        sendJson(buildJsonObject {
            put("action", "respond"); put("id", transfer.id); put("accept", accept)
        })
    }

    fun cancel(transfer: Transfer) {
        if (transfers.none { it.id == transfer.id && !it.terminal && it.state != "saving" }) return
        sendJson(buildJsonObject {
            put("action", "cancel"); put("id", transfer.id); put("direction", transfer.direction)
        })
    }

    fun share(file: SharedFile) = sendJson(buildJsonObject {
        put("action", "shareFile"); put("url", file.url)
    })

    fun deleteDownload(file: SharedFile) {
        if (file.url.isBlank()) return
        sendJson(buildJsonObject {
            put("action", "deleteDownload"); put("url", file.url)
        })
    }

    fun deleteAllDownloads() {
        if (history.isEmpty()) return
        command("deleteAllDownloads")
    }

    fun openURL(url: String) = sendJson(buildJsonObject {
        put("action", "openURL"); put("url", url)
    })

    private fun sendJson(value: JsonObject) { onCommand?.invoke(value.toString()) }
}

private val transferStates = setOf("consent", "connecting", "waiting", "sending", "receiving", "saving", "finished", "failed", "cancelled")
private const val MAX_TEXT_BYTES = 4 * 1024 * 1024
internal fun isValidShareText(text: String): Boolean = text.isNotEmpty() && text.length <= MAX_TEXT_BYTES &&
    (text.length <= MAX_TEXT_BYTES / 3 || text.encodeToByteArray().size <= MAX_TEXT_BYTES)

internal const val MAX_LOG_ENTRIES = 3000
internal fun isValidDeviceName(name: String): Boolean {
    val value = name.trim()
    return value.isNotEmpty() && value.encodeToByteArray().size <= 100 &&
        value.none { it < '\u0020' || it in '\u007f'..'\u009f' }
}
private fun JsonObject.string(key: String) = (this[key] as? JsonPrimitive)?.contentOrNull.orEmpty()
private fun JsonObject.thumbnail() = (this["thumbnail"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.length <= 131072 }
private fun JsonObject.nonnegativeInt(key: String) = (this[key] as? JsonPrimitive)?.intOrNull?.takeIf { it >= 0 }
private fun JsonObject.number(key: String) = (this[key] as? JsonPrimitive)?.longOrNull ?: 0L
private fun JsonObject.array(key: String) = (this[key] as? JsonArray).orEmpty()
private fun JsonObject.files(key: String) = array(key).mapNotNull { element ->
    val file = element as? JsonObject ?: return@mapNotNull null
    val name = file.string("name")
    val parent = file.string("parentFolder")
    val displayName = if (parent.isEmpty()) name else "$parent/$name"
    if (name.isBlank()) null else SharedFile(
        displayName, file.string("url"), file.number("size").coerceAtLeast(0),
        file.nonnegativeInt("fileCount")?.coerceIn(1, 1024) ?: 1,
    )
}

fun formatSize(bytes: Long): String = when {
    bytes < 1_024 -> "$bytes B"
    bytes < 1_048_576 -> "${bytes / 1_024} KB"
    bytes < 1_073_741_824 -> "${bytes / 1_048_576} MB"
    else -> "${bytes / 1_073_741_824} GB"
}

internal fun formatLogTimestamp(epochMillis: Long): String {
    if (epochMillis <= 0L) return ""
    val totalSeconds = epochMillis / 1_000L
    val millis = (epochMillis % 1_000L).toInt()
    val hours = ((totalSeconds / 3_600L) % 24L).toInt()
    val minutes = ((totalSeconds / 60L) % 60L).toInt()
    val seconds = (totalSeconds % 60L).toInt()
    fun pad2(v: Int) = if (v < 10) "0$v" else "$v"
    fun pad3(v: Int) = when { v < 10 -> "00$v"; v < 100 -> "0$v"; else -> "$v" }
    return "${pad2(hours)}:${pad2(minutes)}:${pad2(seconds)}.${pad3(millis)}"
}

internal fun filterLogs(entries: List<LogEntry>, filter: String, query: String): List<LogEntry> {
    val trimmed = query.trim()
    return entries.filter { entry ->
        val matchesFilter = when (filter) {
            "errors" -> entry.level == "error" || entry.level == "fault"
            "airquick" -> entry.level == "error" || entry.level == "fault" ||
                entry.category.contains("airquick", ignoreCase = true) ||
                entry.category.contains("nearby", ignoreCase = true) ||
                entry.message.contains("airquick", ignoreCase = true) ||
                entry.message.contains("aqble", ignoreCase = true) ||
                entry.message.contains("nearby", ignoreCase = true)
            else -> true
        }
        matchesFilter && (trimmed.isEmpty() ||
            entry.message.contains(trimmed, ignoreCase = true) ||
            entry.category.contains(trimmed, ignoreCase = true) ||
            entry.level.contains(trimmed, ignoreCase = true))
    }
}
