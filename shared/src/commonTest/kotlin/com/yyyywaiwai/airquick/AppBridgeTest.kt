package com.yyyywaiwai.airquick

import kotlin.test.*
import kotlinx.serialization.json.*

class AppBridgeTest {
    @Test fun qrSendRequiresExplicitChoiceFromCurrentScan() {
        val bridge = AppBridge()
        val commands = mutableListOf<String>()
        bridge.onCommand = { commands.add(it) }
        bridge.selectText("QR fixture")
        val devices = """{"type":"devices","devices":[{"id":"peer","name":"Phone"}]}"""
        val pairing = """{"type":"qr","mode":"send","image":"fixture"}"""
        bridge.update(devices)
        val peer = bridge.devices.single()
        bridge.update(pairing)
        val old = assertIs<QrPairing.Send>(bridge.qrPairing)
        assertTrue(bridge.devices.isEmpty())
        bridge.send(peer, old)
        bridge.update(devices)
        bridge.send(peer)
        assertTrue(commands.isEmpty())
        bridge.stopQR()
        bridge.update(pairing)
        bridge.update(devices)
        bridge.send(peer, old)
        assertEquals(listOf("""{"action":"stopQR"}"""), commands)
        val current = assertIs<QrPairing.Send>(bridge.qrPairing)
        bridge.send(peer, current)
        bridge.send(peer, current)
        bridge.stopQR()
        assertNull(bridge.qrPairing)
        assertEquals(2, commands.size)
        val sent = Json.parseToJsonElement(commands.last()).jsonObject
        assertEquals(true, sent["qr"]?.jsonPrimitive?.boolean)
        assertEquals("peer", sent["deviceId"]?.jsonPrimitive?.content)
        assertEquals("QR fixture", sent["text"]?.jsonPrimitive?.content)
        assertFalse("image" in sent)
    }

    @Test fun qrExpiryDropsMatchesButNotSelection() {
        val bridge = AppBridge()
        val commands = mutableListOf<String>()
        bridge.onCommand = { commands.add(it) }
        bridge.selectText("QR fixture")
        bridge.update("""{"type":"qr","mode":"send","image":"fixture"}""")
        val current = assertIs<QrPairing.Send>(bridge.qrPairing)
        bridge.update("""{"type":"devices","devices":[{"id":"peer","name":"Phone"}]}""")
        val peer = bridge.devices.single()
        bridge.update("""{"type":"qr","mode":"off"}""")
        bridge.send(peer, current)
        assertTrue(commands.isEmpty())
        assertTrue(bridge.devices.isEmpty())
        assertNull(bridge.qrPairing)
        assertEquals("QR fixture", bridge.selectedText)
    }

    @Test fun videoCanSendBeforePreviewAndLatePreviewsCannotReplaceSelection() {
        val bridge = AppBridge()
        val commands = mutableListOf<String>()
        bridge.onCommand = { commands.add(it) }
        val selected = """{"type":"selection","files":[{"name":"video.mp4","url":"file:///sandbox/video.mp4","size":143000000}]}"""
        val preview = """{"type":"selectionThumbnail","urls":["file:///sandbox/video.mp4"],"thumbnail":"video-preview"}"""
        bridge.update(selected)
        assertEquals("", bridge.selectionThumbnail)
        bridge.send(Peer("peer", "Xiaomi 14"))
        val command = Json.parseToJsonElement(commands.single()).jsonObject
        assertEquals("send", command["action"]?.jsonPrimitive?.content)
        assertFalse("qr" in command)
        assertEquals("file:///sandbox/video.mp4", command["urls"]?.jsonArray?.single()?.jsonPrimitive?.content)
        bridge.update(preview)
        assertEquals("video-preview", bridge.selectionThumbnail)
        assertEquals("video.mp4", bridge.selection.single().name)
        bridge.update("""{"type":"selectionThumbnail","urls":["file:///sandbox/video.mp4"],"thumbnail":"${"a".repeat(131073)}"}""")
        assertEquals("video-preview", bridge.selectionThumbnail)
        bridge.clearSelection()
        bridge.update(preview)
        assertTrue(bridge.selection.isEmpty())
        assertEquals("", bridge.selectionThumbnail)
        bridge.update("""{"type":"selection","files":[{"name":"photo.jpg","url":"file:///sandbox/photo.jpg"}],"thumbnail":"photo-preview"}""")
        bridge.update(preview)
        assertEquals("photo.jpg", bridge.selection.single().name)
        assertEquals("photo-preview", bridge.selectionThumbnail)
    }

    @Test fun thumbnailsFollowSelectionAndSurvivePartialAndPhotoCompletionEvents() {
        val bridge = AppBridge()
        bridge.update("""{"type":"selection","files":[{"name":"photo.jpg","url":"file:///photo.jpg"}],"thumbnail":"preview"}""")
        assertEquals("preview", bridge.selectionThumbnail)
        bridge.send(Peer("peer", "Phone"))
        val id = bridge.transfers.single().id
        bridge.clearSelection()
        assertEquals("", bridge.selectionThumbnail)
        bridge.update("""{"type":"transfer","id":"$id","state":"sending","progress":0.5}""")
        assertEquals("preview", bridge.transfers.single().thumbnail)
        bridge.update("""{"type":"transfer","id":"photo","direction":"incoming","state":"saving","thumbnail":"received-preview"}""")
        bridge.update("""{"type":"transfer","id":"photo","state":"finished","photoSavedCount":1,"urls":[]}""")
        assertEquals("received-preview", bridge.transfers.last().thumbnail)
        bridge.update("""{"type":"selection","files":[],"thumbnail":"${"a".repeat(131073)}"}""")
        assertEquals("", bridge.selectionThumbnail)
        bridge.update("""{"type":"selection","files":[]}""")
        assertEquals("", bridge.selectionThumbnail)
    }

    @Test fun shortcutsLeaveTransfersAndPairingAlone() {
        val bridge = AppBridge()
        val receive = """{"type":"navigate","screen":"receive"}"""
        bridge.update("""{"type":"qr","mode":"send","image":"image"}""")
        bridge.update(receive)
        assertNull(bridge.navigationRequest)
        bridge.update("""{"type":"qr","mode":"off"}""")
        bridge.update("""{"type":"qrLink","id":"pending"}""")
        val prompt = bridge.navigationRequest!!
        bridge.update(receive)
        assertEquals(prompt, bridge.navigationRequest)
        bridge.consumeNavigation(prompt)
        bridge.update("""{"type":"qrLink","id":""}""")
        bridge.update("""{"type":"transfer","id":"out","direction":"outgoing","state":"sending"}""")
        bridge.update(receive)
        assertNull(bridge.navigationRequest)
        bridge.update("""{"type":"navigate","screen":"send"}""")
        assertEquals("send", bridge.navigationRequest?.tab)
        bridge.consumeNavigation(bridge.navigationRequest!!)
        bridge.update("""{"type":"transfer","id":"out","direction":"outgoing","state":"finished"}""")
        bridge.update(receive)
        assertEquals("receive", bridge.navigationRequest?.tab)
    }

    @Test fun navigationEventsRequestOnlyReceiveOrSendAndAreConsumedOnce() {
        val bridge = AppBridge()
        bridge.update("""{"type":"navigate","screen":"logs"}""")
        bridge.update("""{"type":"navigate"}""")
        assertNull(bridge.navigationRequest)
        bridge.update("""{"type":"navigate","screen":"send"}""")
        val send = bridge.navigationRequest
        assertEquals("send", send?.tab)
        bridge.update("""{"type":"navigate","screen":"receive"}""")
        val receive = bridge.navigationRequest
        assertEquals("receive", receive?.tab)
        bridge.consumeNavigation(send!!)
        assertEquals(receive, bridge.navigationRequest)
        bridge.consumeNavigation(receive!!)
        assertNull(bridge.navigationRequest)
        bridge.update("""{"type":"navigate","screen":"receive"}""")
        assertTrue(bridge.navigationRequest!!.serial > receive.serial)
    }

    @Test fun eventsKeepCodesAndNamesUntranslated() {
        val bridge = AppBridge()
        bridge.update("""{"type":"error","code":"permission_denied"}""")
        assertEquals(AppError("permission_denied"), bridge.error)
        bridge.update("""{"type":"error","code":"native","message":"Native detail"}""")
        assertEquals(AppError("native", "Native detail"), bridge.error)
        bridge.clearError()
        assertNull(bridge.error)
        bridge.update("""{"type":"devices","devices":[{"id":"unnamed"},{"id":"named","name":"日本語の端末"}]}""")
        assertEquals("", bridge.devices.first().name)
        assertEquals("日本語の端末", bridge.devices.last().name)
        bridge.update("""{"type":"transfer","id":"incoming","direction":"incoming","state":"consent"}""")
        assertEquals("", bridge.transfers.single().name)
    }

    @Test fun settingsStatusAndCommandsValidateNativeContract() {
        val bridge = AppBridge()
        val commands = mutableListOf<String>()
        bridge.onCommand = { commands.add(it) }
        bridge.update("""{"type":"status","deviceName":"iPhone","deviceType":1,"mediaSaveDestination":"app","appVersion":"0.1.3","appBuild":"7"}""")
        assertEquals("iPhone", bridge.deviceName)
        assertEquals(1, bridge.deviceType)
        assertEquals("app", bridge.mediaSaveDestination)
        assertEquals("0.1.3", bridge.appVersion)
        assertEquals("7", bridge.appBuild)
        bridge.update("""{"type":"status","deviceType":3,"mediaSaveDestination":"invalid"}""")
        assertEquals(1, bridge.deviceType)
        assertEquals("app", bridge.mediaSaveDestination)
        assertFalse(bridge.setDeviceName("  "))
        assertFalse(bridge.setDeviceName("a\u0000b"))
        assertFalse(bridge.setDeviceName("あ".repeat(34)))
        assertTrue(bridge.setDeviceName("  " + "あ".repeat(33) + "a  "))
        val renamed = Json.parseToJsonElement(commands.single()).jsonObject
        assertEquals("setDeviceName", renamed["action"]?.jsonPrimitive?.content)
        assertEquals("あ".repeat(33) + "a", renamed["deviceName"]?.jsonPrimitive?.content)
        bridge.requestMediaSaveDestination("unknown")
        assertEquals(1, commands.size)
        bridge.requestMediaSaveDestination("photos")
        val setting = Json.parseToJsonElement(commands.last()).jsonObject
        assertEquals("setMediaSaveDestination", setting["action"]?.jsonPrimitive?.content)
        assertEquals("photos", setting["mediaSaveDestination"]?.jsonPrimitive?.content)
        assertEquals("app", bridge.mediaSaveDestination) // UI waits for native status.
        bridge.update("""{"type":"status","deviceType":2,"mediaSaveDestination":"photos"}""")
        assertEquals(2, bridge.deviceType)
        assertEquals("photos", bridge.mediaSaveDestination)
    }

    @Test fun photoCompletionDistinguishesRemovedAndRetainedFiles() {
        val bridge = AppBridge()
        bridge.update("""{"type":"transfer","id":"one","direction":"incoming","state":"saving","urls":["file:///one.jpg"]}""")
        bridge.update("""{"type":"transfer","id":"one","state":"finished","photoSavedCount":1,"photoCleanupFailedCount":0,"urls":[]}""")
        val removed = bridge.transfers.single()
        assertTrue(removed.urls.isEmpty())
        assertFalse(hasDownloadableFiles(removed))
        val retained = removed.copy(photoCleanupFailedCount = 1, urls = listOf("file:///one.jpg"))
        assertTrue(hasDownloadableFiles(retained))
        assertTrue(hasDownloadableFiles(Transfer("ordinary", "incoming", "finished")))
    }

    @Test fun photoSavingIsNonterminalAndRejectsStaleCancelAndProgress() {
        val bridge = AppBridge()
        val commands = mutableListOf<String>()
        bridge.onCommand = { commands.add(it) }
        bridge.update("""{"type":"transfer","id":"photo","direction":"incoming","state":"receiving","files":[{"name":"image.jpg","size":42}]}""")
        val stale = bridge.transfers.single()
        bridge.update("""{"type":"transfer","id":"photo","state":"saving"}""")
        assertFalse(bridge.transfers.single().terminal)
        bridge.cancel(stale)
        bridge.update("""{"type":"transfer","id":"photo","state":"receiving","progress":0.8}""")
        assertEquals("saving", bridge.transfers.single().state)
        assertTrue(commands.isEmpty())
        bridge.update("""{"type":"transfer","id":"photo","state":"finished","photoSavedCount":1,"photoFailedCount":2,"photoSaveError":"photo_save_failed"}""")
        val finished = bridge.transfers.single()
        assertTrue(finished.terminal)
        assertEquals(1, finished.photoSavedCount)
        assertEquals(2, finished.photoFailedCount)
        assertEquals("photo_save_failed", finished.photoSaveError)
        assertEquals("image.jpg", finished.files.single().name)
        assertEquals(1, commands.count { Json.parseToJsonElement(it).jsonObject["action"]?.jsonPrimitive?.content == "listDownloads" })
        bridge.update("""{"type":"transfer","id":"photo","state":"finished","photoSavedCount":99}""")
        bridge.update("""{"type":"transfer","id":"photo","state":"saving"}""")
        assertEquals(finished, bridge.transfers.single())
        bridge.dismissTransfer("photo")
        bridge.update("""{"type":"transfer","id":"photo","direction":"incoming","state":"finished","photoSavedCount":99}""")
        assertTrue(bridge.transfers.isEmpty())
        assertEquals(1, commands.size)
    }

    @Test fun invalidPhotoCountsAndOutgoingSavingAreIgnored() {
        val bridge = AppBridge()
        bridge.update("""{"type":"transfer","id":"photo","direction":"incoming","state":"saving","photoSavedCount":2,"photoFailedCount":1}""")
        bridge.update("""{"type":"transfer","id":"photo","state":"finished","photoSavedCount":-1,"photoFailedCount":999999999999999}""")
        assertEquals(2, bridge.transfers.single().photoSavedCount)
        assertEquals(1, bridge.transfers.single().photoFailedCount)
        bridge.update("""{"type":"transfer","id":"out","direction":"outgoing","state":"saving"}""")
        assertEquals(1, bridge.transfers.size)
    }

    @Test fun repeatedDiscoveryDoesNotShuffleTargets() {
        val bridge = AppBridge()
        bridge.update("""{"type":"devices","devices":[{"id":"b","name":"Xiaomi 14"},{"id":"a","name":"iPad"}]}""")
        val first = bridge.devices
        bridge.update("""{"type":"devices","devices":[{"id":"a","name":"iPad"},{"id":"b","name":"Xiaomi 14"}]}""")
        assertEquals(first, bridge.devices)
    }

    @Test fun partialProgressPreservesConsentMetadata() {
        val bridge = AppBridge()
        bridge.update("""{"type":"transfer","id":"one","direction":"incoming","state":"consent","deviceName":"Xiaomi 14","pin":"1234","files":[{"name":"日本語.txt","size":12}]}""")
        bridge.update("""{"type":"transfer","id":"one","direction":"incoming","state":"receiving","progress":5}""")
        assertEquals("1234", bridge.transfers.single().pin)
        assertEquals("日本語.txt", bridge.transfers.single().files.single().name)
        assertEquals(1f, bridge.transfers.single().progress)
    }

    @Test fun malformedEventsDoNotReplaceState() {
        val bridge = AppBridge()
        bridge.update("""{"type":"devices","devices":[{"id":"a","name":"Xiaomi 14"},{"id":"a"},{"name":"invalid"}]}""")
        listOf("broken", "[]", "null", """{"type":"transfer","id":"one","state":"unknown"}""", """{"type":"status","receiving":{},"discovering":[]}""").forEach(bridge::update)
        assertEquals(listOf(Peer("a", "Xiaomi 14")), bridge.devices)
        assertTrue(bridge.transfers.isEmpty())
    }

    @Test fun consentIsRespondedToOnlyOnce() {
        val bridge = AppBridge()
        val commands = mutableListOf<String>()
        bridge.onCommand = { commands.add(it) }
        bridge.update("""{"type":"transfer","id":"one","direction":"incoming","state":"consent"}""")
        val transfer = bridge.transfers.single()
        bridge.respond(transfer, true)
        bridge.respond(transfer, true)
        assertEquals(1, commands.size)
        assertEquals("responding", bridge.transfers.single().state)
    }

    @Test fun receiveCompletionRefreshesNativeHistory() {
        val bridge = AppBridge()
        val commands = mutableListOf<String>()
        bridge.onCommand = { commands.add(it) }
        bridge.update("""{"type":"transfer","id":"one","direction":"incoming","state":"finished"}""")
        assertEquals("listDownloads", Json.parseToJsonElement(commands.single()).jsonObject["action"]?.jsonPrimitive?.content)
    }

    @Test fun sendRequiresSelectionAndUsesNativeFileUrls() {
        val bridge = AppBridge()
        val commands = mutableListOf<String>()
        bridge.onCommand = { commands.add(it) }
        bridge.send(Peer("peer", "Xiaomi 14"))
        assertTrue(commands.isEmpty())
        bridge.update("""{"type":"selection","files":[{"name":"sample.txt","url":"file:///sandbox/sample.txt","size":42}]}""")
        bridge.send(Peer("peer", "Xiaomi 14"))
        bridge.send(Peer("peer", "Xiaomi 14"))
        val command = Json.parseToJsonElement(commands.single()).jsonObject
        assertEquals("peer", command["deviceId"]?.jsonPrimitive?.content)
        assertEquals("file:///sandbox/sample.txt", command["urls"]?.jsonArray?.single()?.jsonPrimitive?.content)
    }

    @Test fun textReplacesFilesAndSendsTheOriginalBodyOnly() {
        val bridge = AppBridge()
        val commands = mutableListOf<String>()
        bridge.onCommand = { commands += it }
        val file = """{"type":"selection","files":[{"name":"note.txt","url":"file:///note.txt"}],"thumbnail":"old"}"""
        bridge.update(file)
        bridge.update("""{"type":"sharePreparation","preparing":true}""")
        val body = "  共有📝\n\"text\"  "
        bridge.selectText(body)
        bridge.update("""{"type":"selectionThumbnail","urls":["file:///note.txt"],"thumbnail":"late"}""")
        assertTrue(bridge.hasSelection)
        assertFalse(bridge.sharePreparing)
        assertTrue(bridge.selection.isEmpty() && bridge.selectionThumbnail.isEmpty())
        bridge.send(Peer("peer", "Android"))
        bridge.send(Peer("peer", "Android"))
        val command = Json.parseToJsonElement(commands.single()).jsonObject
        assertEquals(body, command["text"]?.jsonPrimitive?.content)
        assertNull(command["urls"])
        bridge.clearSelection()
        assertFalse(bridge.hasSelection)
        bridge.selectText(body)
        bridge.update(file)
        assertEquals("", bridge.selectedText)
        assertTrue(bridge.selection.isNotEmpty())
    }

    @Test fun textLimitCountsUtf8Bytes() {
        val bridge = AppBridge()
        val limit = 4 * 1024 * 1024
        val exact = "📝".repeat(limit / 4)
        assertTrue(isValidShareText(exact))
        for (invalid in listOf("", exact + "a")) {
            bridge.selectText(invalid)
            assertEquals(AppError("invalid_text"), bridge.error)
            assertFalse(bridge.hasSelection)
        }
    }

    @Test fun outgoingPeerSnapshotSurvivesPartialEventsAndDiscoveryLoss() {
        val bridge = AppBridge()
        bridge.update("""{"type":"selection","files":[{"name":"sample.txt","url":"file:///sample.txt","size":42}]}""")
        bridge.update("""{"type":"devices","devices":[{"id":"a","name":"同名","type":2},{"id":"b","name":"同名","type":3}]}""")
        val selected = bridge.devices.first { it.id == "b" }
        bridge.send(selected)
        val id = bridge.transfers.single().id
        bridge.update("""{"type":"transfer","id":"$id","direction":"outgoing","state":"waiting","pin":"1234"}""")
        bridge.update("""{"type":"transfer","id":"$id","state":"sending","progress":0.25}""")
        val transfer = assertNotNull(bridge.transferForPeer("b"))
        assertEquals(selected, transfer.peer)
        assertEquals("1234", transfer.pin)
        assertEquals("sample.txt", transfer.files.single().name)
        assertEquals(0.25f, transfer.progress)
        assertNull(bridge.transferForPeer("a"))
        bridge.update("""{"type":"devices","devices":[{"id":"a","name":"同名","type":2}]}""")
        assertEquals(listOf("a", "b"), bridge.sendPeers.map { it.id })
        assertEquals(selected, bridge.sendPeers.last())
        assertEquals(id, bridge.transferForPeer("b")?.id)
        bridge.update("""{"type":"devices","devices":[{"id":"b","name":"同名","type":3}]}""")
        assertEquals(listOf("b"), bridge.sendPeers.map { it.id })
    }

    @Test fun terminalStateAndPeerAreStableAndRetryUsesNewTransfer() {
        val bridge = AppBridge()
        bridge.update("""{"type":"selection","files":[{"name":"sample","url":"file:///sample"}]}""")
        val peer = Peer("same-id", "端末", 2)
        bridge.send(peer)
        val first = bridge.transferForPeer(peer.id)!!.id
        bridge.update("""{"type":"transfer","id":"$first","state":"sending","progress":1}""")
        assertEquals("sending", bridge.transferForPeer(peer.id)?.state)
        assertFalse(bridge.transferForPeer(peer.id)!!.terminal)
        bridge.update("""{"type":"transfer","id":"$first","state":"failed","error":"timedOut"}""")
        val failed = bridge.transferForPeer(peer.id)
        bridge.update("""{"type":"transfer","id":"$first","state":"sending","progress":0.3}""")
        bridge.update("""{"type":"transfer","id":"$first","state":"finished"}""")
        assertEquals(failed, bridge.transferForPeer(peer.id))
        bridge.send(peer)
        val second = bridge.transferForPeer(peer.id)!!
        assertNotEquals(first, second.id)
        assertEquals("connecting", second.state)
        assertEquals(0f, second.progress)
        bridge.update("""{"type":"transfer","id":"$first","state":"sending","progress":0.9}""")
        assertEquals(second, bridge.transferForPeer(peer.id))
        bridge.update("""{"type":"transfer","id":"${second.id}","state":"finished","progress":0.2}""")
        assertEquals(1f, bridge.transferForPeer(peer.id)?.progress)
    }

    @Test fun progressClampsFiniteValuesAndRetainsPreviousForInvalidValues() {
        val bridge = AppBridge()
        bridge.update("""{"type":"transfer","id":"one","direction":"incoming","state":"receiving","progress":0.6}""")
        for (invalid in listOf("\"NaN\"", "\"Infinity\"", "\"-Infinity\"", "null", "{}")) {
            bridge.update("""{"type":"transfer","id":"one","state":"receiving","progress":$invalid}""")
            assertEquals(0.6f, bridge.transfers.single().progress)
        }
        bridge.update("""{"type":"transfer","id":"one","state":"receiving"}""")
        assertEquals(0.6f, bridge.transfers.single().progress)
        bridge.update("""{"type":"transfer","id":"one","state":"receiving","progress":0}""")
        assertEquals(0f, bridge.transfers.single().progress)
        bridge.update("""{"type":"transfer","id":"one","state":"receiving","progress":-1}""")
        assertEquals(0f, bridge.transfers.single().progress)
        bridge.update("""{"type":"transfer","id":"one","state":"receiving","progress":8}""")
        assertEquals(1f, bridge.transfers.single().progress)
        assertFalse(bridge.transfers.single().terminal)
    }

    @Test fun duplicateCompletionAndLateProgressDoNotReopenOrRefreshHistoryAgain() {
        val bridge = AppBridge()
        val commands = mutableListOf<String>()
        bridge.onCommand = { commands.add(it) }
        bridge.update("""{"type":"transfer","id":"receive","direction":"incoming","state":"receiving","progress":0.7}""")
        bridge.update("""{"type":"transfer","id":"receive","state":"finished"}""")
        val finished = bridge.transfers.single()
        bridge.update("""{"type":"transfer","id":"receive","state":"finished"}""")
        bridge.update("""{"type":"transfer","id":"receive","state":"receiving","progress":0.8}""")
        assertEquals(finished, bridge.transfers.single())
        bridge.dismissTransfer("receive")
        bridge.update("""{"type":"transfer","id":"receive","direction":"incoming","state":"finished"}""")
        bridge.update("""{"type":"transfer","id":"receive","direction":"incoming","state":"receiving","progress":0.8}""")
        assertTrue(bridge.transfers.isEmpty())
        assertEquals(1, commands.count { Json.parseToJsonElement(it).jsonObject["action"]?.jsonPrimitive?.content == "listDownloads" })
    }

    @Test fun cancelTargetsTransferIdAndTerminalPreventsLateUpdates() {
        val bridge = AppBridge()
        val commands = mutableListOf<String>(); bridge.onCommand = { commands.add(it) }
        bridge.update("""{"type":"selection","files":[{"name":"sample","url":"file:///sample"}]}""")
        val peer = Peer("peer", "端末")
        bridge.send(peer)
        val transfer = bridge.transferForPeer(peer.id)!!
        bridge.cancel(transfer)
        val cancel = Json.parseToJsonElement(commands.last()).jsonObject
        assertEquals("cancel", cancel["action"]?.jsonPrimitive?.content)
        assertEquals(transfer.id, cancel["id"]?.jsonPrimitive?.content)
        assertEquals("outgoing", cancel["direction"]?.jsonPrimitive?.content)
        bridge.update("""{"type":"transfer","id":"${transfer.id}","state":"cancelled"}""")
        bridge.update("""{"type":"transfer","id":"${transfer.id}","state":"sending","progress":0.9}""")
        assertEquals("cancelled", bridge.transferForPeer(peer.id)?.state)
        assertEquals(peer, bridge.transferForPeer(peer.id)?.peer)
    }

    @Test fun dismissingNewestSendNeverRevealsOlderSameOrDifferentPeer() {
        for (secondPeer in listOf(Peer("a", "端末A"), Peer("b", "端末B"))) {
            val bridge = AppBridge()
            bridge.update("""{"type":"selection","files":[{"name":"sample","url":"file:///sample"}]}""")
            bridge.update("""{"type":"transfer","id":"incoming","direction":"incoming","state":"finished"}""")
            val firstPeer = Peer("a", "端末A")
            bridge.send(firstPeer)
            val first = bridge.transferForPeer(firstPeer.id)!!.id
            bridge.update("""{"type":"transfer","id":"$first","state":"finished"}""")
            bridge.send(secondPeer)
            val second = bridge.transferForPeer(secondPeer.id)!!.id
            assertNotEquals(first, second)
            assertTrue(bridge.transfers.none { it.id == first })
            assertTrue(bridge.transfers.any { it.id == "incoming" })
            bridge.update("""{"type":"transfer","id":"$second","state":"failed"}""")
            bridge.dismissTransfer(second)
            bridge.update("""{"type":"transfer","id":"$first","direction":"outgoing","state":"sending","progress":0.5}""")
            assertNull(bridge.transferForPeer(firstPeer.id))
            assertNull(bridge.transferForPeer(secondPeer.id))
            assertTrue(bridge.transfers.none { it.direction == "outgoing" })
            assertTrue(bridge.sendPeers.isEmpty())
            assertTrue(bridge.transfers.any { it.id == "incoming" })
        }
    }

    @Test fun logsStateFiltersAndCommandsRespectContract() {
        val bridge = AppBridge()
        val commands = mutableListOf<String>()
        bridge.onCommand = { commands.add(it) }
        bridge.refreshLogs()
        bridge.refreshLogs() // Ignored while already loading.
        assertTrue(bridge.logsLoading)
        assertEquals(1, commands.count { Json.parseToJsonElement(it).jsonObject["action"]?.jsonPrimitive?.content == "loadLogs" })

        bridge.update("""{"type":"logs","entries":[],"error":"log_unavailable"}""")
        assertFalse(bridge.logsLoading)
        assertEquals("log_unavailable", bridge.logsError)

        bridge.refreshLogs()
        assertTrue(bridge.logsLoading)
        bridge.update("""{"type":"logs","entries":[{"time":1700000000123,"level":"notice","category":"dev.airquick.core/p2p","message":"AirQuick: p2p phase phase=3"},{"time":1700000001000,"timeText":"09:00:01.000","level":"error","category":"com.apple.network","message":"connection failed"},{"time":1700000002000,"level":"default","category":"UIKit","message":"layout tick"},{"message":""}]}""")
        assertFalse(bridge.logsLoading)
        assertEquals("", bridge.logsError)
        assertEquals(3, bridge.logs.size)
        assertEquals("22:13:20.123", bridge.logs[0].timeText)
        assertEquals("09:00:01.000", bridge.logs[1].timeText)

        assertEquals(3, filterLogs(bridge.logs, "all", "").size)
        assertEquals(2, filterLogs(bridge.logs, "airquick", "").size)
        assertEquals(1, filterLogs(bridge.logs, "errors", "").size)
        assertEquals(1, filterLogs(bridge.logs, "all", "p2p phase").size)

        bridge.exportLogs()
        assertEquals("exportLogs", Json.parseToJsonElement(commands.last()).jsonObject["action"]?.jsonPrimitive?.content)

        bridge.refreshLogs()
        assertTrue(bridge.logsLoading)
        bridge.clearLogs()
        assertTrue(bridge.logs.isEmpty())
        assertEquals("", bridge.logsError)
        assertFalse(bridge.logsLoading)
        assertEquals("clearLogs", Json.parseToJsonElement(commands.last()).jsonObject["action"]?.jsonPrimitive?.content)
    }

    @Test fun sharePreparationClearsOnSelectionOrCompletion() {
        val bridge = AppBridge()
        assertFalse(bridge.sharePreparing)
        bridge.update("""{"type":"sharePreparation","preparing":true}""")
        assertTrue(bridge.sharePreparing)
        bridge.update("""{"type":"selection","files":[{"name":"photo.jpg","url":"file:///photo.jpg","size":42}]}""")
        assertFalse(bridge.sharePreparing)
        assertEquals(1, bridge.selection.size)

        bridge.update("""{"type":"sharePreparation","preparing":true}""")
        assertTrue(bridge.sharePreparing)
        bridge.update("""{"type":"sharePreparation","preparing":false}""")
        assertFalse(bridge.sharePreparing)
    }

    @Test fun onboardingIsHiddenUntilNativeAsksForIt() {
        val bridge = AppBridge()
        assertFalse(bridge.onboarding)
        bridge.update("""{"type":"onboarding","show":true}""")
        assertTrue(bridge.onboarding)
        bridge.update("""{"type":"onboarding"}""")
        bridge.update("""{"type":"onboarding","show":"yes"}""")
        assertTrue(bridge.onboarding)
        bridge.update("""{"type":"onboarding","show":false}""")
        assertFalse(bridge.onboarding)
    }

    @Test fun completingOnboardingNotifiesNativeOnce() {
        val bridge = AppBridge()
        val commands = mutableListOf<String>()
        bridge.onCommand = { commands.add(it) }
        bridge.completeOnboarding()
        assertTrue(commands.isEmpty())
        bridge.update("""{"type":"onboarding","show":true}""")
        bridge.completeOnboarding()
        assertFalse(bridge.onboarding)
        assertEquals("onboardingSeen", Json.parseToJsonElement(commands.single()).jsonObject["action"]?.jsonPrimitive?.content)
        bridge.completeOnboarding()
        assertEquals(1, commands.size)
    }

    @Test fun reduceMotionFollowsNativeAccessibilityEvents() {
        val bridge = AppBridge()
        assertFalse(bridge.reduceMotion)
        bridge.update("""{"type":"accessibility","reduceMotion":true}""")
        assertTrue(bridge.reduceMotion)
        bridge.update("""{"type":"accessibility","reduceMotion":"yes"}""")
        bridge.update("""{"type":"accessibility"}""")
        assertTrue(bridge.reduceMotion)
        bridge.update("""{"type":"accessibility","reduceMotion":false}""")
        assertFalse(bridge.reduceMotion)
    }

    @Test fun downloadDeletionCommandsValidateAndWaitForNativeHistory() {
        val bridge = AppBridge()
        val commands = mutableListOf<String>()
        bridge.onCommand = { commands.add(it) }
        bridge.deleteAllDownloads()
        bridge.deleteDownload(SharedFile("missing.txt", ""))
        assertTrue(commands.isEmpty())

        bridge.update("""{"type":"history","files":[{"name":"a.txt","url":"file:///Received/1/a.txt","size":10},{"name":"b.txt","url":"file:///Received/2/b.txt","size":20}]}""")
        assertEquals(2, bridge.history.size)

        bridge.deleteDownload(bridge.history.first())
        val deleteOne = Json.parseToJsonElement(commands.single()).jsonObject
        assertEquals("deleteDownload", deleteOne["action"]?.jsonPrimitive?.content)
        assertEquals("file:///Received/1/a.txt", deleteOne["url"]?.jsonPrimitive?.content)
        assertEquals(2, bridge.history.size) // UI waits for native history refresh.

        bridge.update("""{"type":"history","files":[{"name":"b.txt","url":"file:///Received/2/b.txt","size":20}]}""")
        assertEquals(1, bridge.history.size)

        bridge.deleteAllDownloads()
        val deleteAll = Json.parseToJsonElement(commands.last()).jsonObject
        assertEquals("deleteAllDownloads", deleteAll["action"]?.jsonPrimitive?.content)
        assertEquals(1, bridge.history.size)

        bridge.update("""{"type":"history","files":[]}""")
        assertTrue(bridge.history.isEmpty())
    }
}
