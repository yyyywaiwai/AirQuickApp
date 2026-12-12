import Foundation
import UniformTypeIdentifiers

let manager = FileManager.default
let workspace = manager.temporaryDirectory.appendingPathComponent(UUID().uuidString, isDirectory: true)
let sources = workspace.appendingPathComponent("sources", isDirectory: true)
let documents = workspace.appendingPathComponent("documents", isDirectory: true)
try manager.createDirectory(at: sources, withIntermediateDirectories: true)
try manager.createDirectory(at: documents, withIntermediateDirectories: true)
defer { try? manager.removeItem(at: workspace) }
func file(_ name: String, contents: String = "photo fixture") throws -> URL {
    let url = sources.appendingPathComponent(name)
    try Data(contents.utf8).write(to: url)
    return url
}
func check(_ value: @autoclosure () -> Bool, line: Int = #line) { precondition(value(), "line \(line)") }
func rejects(_ body: () throws -> Void) {
    do { try body(); preconditionFailure("accepted invalid selection") } catch {}
}
func batches() -> [String] {
    (try? manager.contentsOfDirectory(atPath: documents.appendingPathComponent("Outgoing").path)) ?? []
}
let image = try file("photo.heic")
let video = try file("video.MOV", contents: "video fixture")
let selected = try AirQuickSelection.copy([image, video, image], documents: documents)
check(selected.count == 3)
check(selected.map { $0["name"] as! String } == ["photo.heic", "video.MOV", "photo.heic"])
let urls = selected.map { URL(string: $0["url"] as! String)! }
check(Set(urls).count == 3)
for (index, url) in urls.enumerated() {
    let source = [image, video, image][index]
    check((try? Data(contentsOf: url)) == (try? Data(contentsOf: source)))
    check(selected[index]["size"] as? Int == (try? Data(contentsOf: source))?.count)
}
let album = sources.appendingPathComponent("Album (2024)", isDirectory: true)
try manager.createDirectory(at: album, withIntermediateDirectories: true)
rejects { _ = try AirQuickSelection.copy([album], documents: documents) }
for dir in ["CD1", "CD2/奥"] {
    let disc = album.appendingPathComponent(dir, isDirectory: true)
    try manager.createDirectory(at: disc, withIntermediateDirectories: true)
    try Data(dir.utf8).write(to: disc.appendingPathComponent("同名.txt"))
}
try Data("hidden".utf8).write(to: album.appendingPathComponent(".DS_Store"))
let staged = try AirQuickSelection.copy([album, image], documents: documents)
check(staged[0]["fileCount"] as? Int == 2)
check(staged.count == 2 && staged[0]["name"] as? String == "Album (2024)/")
let copy = URL(string: staged[0]["url"] as! String)!
let tree = try AQFolderTransfer.expand([copy])
check(tree.map(\.parentFolder) == ["Album (2024)/CD1", "Album (2024)/CD2/奥"])
check(tree.map { try? Data(contentsOf: $0.url) } == [Data("CD1".utf8), Data("CD2/奥".utf8)])
check(staged[0]["size"] as? Int64 == tree.reduce(Int64(0)) { $0 + $1.size })
rejects { _ = try AQFolderTransfer.expand([album], maxFiles: 1) }
rejects { _ = try AQFolderTransfer.expand([album], maxBytes: 2) }
let nestedLink = album.appendingPathComponent("CD1/linked")
try manager.createSymbolicLink(at: nestedLink, withDestinationURL: image)
rejects { _ = try AirQuickSelection.copy([album], documents: documents) }
try manager.removeItem(at: nestedLink)
print("Folder staging: nested duplicate names, hidden files, budgets, links and empty selections passed")
let originalBatches = batches()
rejects { _ = try AirQuickSelection.copy([], documents: documents) }
rejects { _ = try AirQuickSelection.copy(Array(repeating: image, count: 1025), documents: documents) }
let link = sources.appendingPathComponent("link.heic")
try manager.createSymbolicLink(at: link, withDestinationURL: image)
rejects { _ = try AirQuickSelection.copy([image, link], documents: documents) }
rejects { _ = try AirQuickSelection.copy([sources], documents: documents) }
rejects { _ = try AirQuickSelection.copy([URL(string: "https://example.invalid/photo.jpg")!], documents: documents) }
check(batches() == originalBatches)
let oversized = sources.appendingPathComponent("huge.mov")
manager.createFile(atPath: oversized.path, contents: nil)
let handle = try FileHandle(forWritingTo: oversized)
try handle.truncate(atOffset: UInt64(4) * 1024 * 1024 * 1024 + 1)
try handle.close()
rejects { _ = try AirQuickSelection.copy([oversized], documents: documents) }
check(batches() == originalBatches)
let batch = try AirQuickSelection(count: 4, documents: documents)
try batch.append(image, suggestedName: "Original.JPG")
try batch.append(video, suggestedName: "Original video")
try batch.append(image, suggestedName: "../outside.heic")
try batch.append(image, suggestedName: "Trip.2026")
let renamed = try batch.finish()
check(renamed.map { $0["name"] as! String } == ["Original.heic", "Original video.MOV", "photo.heic", "Trip.2026.heic"])
rejects { try batch.append(image) }
var incomplete: AirQuickSelection? = try AirQuickSelection(count: 2, documents: documents)
try incomplete?.append(image)
rejects { _ = try incomplete?.finish() }
incomplete = nil
check(batches().count == originalBatches.count + 1)
check((try? Data(contentsOf: image)) == Data("photo fixture".utf8))
print("Selection tests passed: copies, names, duplicate names, limits, symlinks, rollback, original preservation")

func provider(_ url: URL, type: UTType, name: String? = nil) -> NSItemProvider {
    let provider = NSItemProvider()
    provider.suggestedName = name
    provider.registerFileRepresentation(forTypeIdentifier: type.identifier, fileOptions: [], visibility: .all) { reply in
        reply(url, false, nil)
        return nil
    }
    return provider
}
func load(_ providers: [NSItemProvider]) -> Result<[[String: Any]], Error> {
    var result: Result<[[String: Any]], Error>?
    AirQuickSelection.loadPhotos(providers, documents: documents) { value in
        DispatchQueue.main.async { result = value }
    }
    let deadline = Date().addingTimeInterval(10)
    while result == nil && Date() < deadline { RunLoop.main.run(until: Date().addingTimeInterval(0.01)) }
    guard let result else { preconditionFailure("provider fixture timed out") }
    return result
}
let loaded = try load([provider(image, type: .heic, name: "Library photo.heic"), provider(video, type: .quickTimeMovie, name: "Library video.MOV")]).get()
check(loaded.map { $0["name"] as! String } == ["Library photo.heic", "Library video.MOV"])
check((try? Data(contentsOf: URL(string: loaded[0]["url"] as! String)!)) == Data("photo fixture".utf8))
check((try? Data(contentsOf: URL(string: loaded[1]["url"] as! String)!)) == Data("video fixture".utf8))
let loadedBatches = batches().count
let unsupported = NSItemProvider(object: "not media" as NSString)
rejects { _ = try load([provider(image, type: .heic), unsupported]).get() }
let failing = NSItemProvider()
failing.registerFileRepresentation(forTypeIdentifier: UTType.movie.identifier, fileOptions: [], visibility: .all) { reply in
    reply(nil, false, NSError(domain: "fixture", code: 1))
    return nil
}
rejects { _ = try load([provider(image, type: .heic), failing]).get() }
check(batches().count == loadedBatches)
print("Photos provider tests passed: ordered image/video representations, filenames, errors, rollback")

func item(_ providers: [NSItemProvider] = [], body: String? = nil) -> NSExtensionItem {
    let item = NSExtensionItem()
    item.attachments = providers
    item.attributedContentText = body.map(NSAttributedString.init(string:))
    return item
}
func loadShared(_ items: [NSExtensionItem]) -> Result<AirQuickSelection.SharedContent, Error> {
    var result: Result<AirQuickSelection.SharedContent, Error>?
    AirQuickSelection.loadSharedItems(items, documents: documents) { value in
        DispatchQueue.main.async { result = value }
    }
    let deadline = Date().addingTimeInterval(10)
    while result == nil && Date() < deadline { RunLoop.main.run(until: Date().addingTimeInterval(0.01)) }
    guard let result else { preconditionFailure("shared provider fixture timed out") }
    return result
}
let folderProvider = NSItemProvider(object: album as NSURL)
if case .files(let shared) = try loadShared([item([folderProvider])]).get() {
    let sharedRoot = URL(string: shared[0]["url"] as! String)!
    check((try? AQFolderTransfer.expand([sharedRoot]).count) == 2)
} else { preconditionFailure("expected a shared folder") }
let textFile = try file("Meeting Notes.txt", contents: "agenda")
let pdfFile = try file("Report.pdf", contents: "%PDF-1.4")
let textFileProvider = NSItemProvider(contentsOf: textFile)!
let pdfFileProvider = NSItemProvider(contentsOf: pdfFile)!
let webURLProvider = NSItemProvider(object: URL(string: "https://example.com")! as NSURL)
let body = "  共有📝\n\"text\"  "
let plainTextProvider = NSItemProvider(object: body as NSString)
let dataOnlyProvider = NSItemProvider()
dataOnlyProvider.suggestedName = "archive.bin"
dataOnlyProvider.registerDataRepresentation(forTypeIdentifier: UTType.data.identifier, visibility: .all) { reply in
    reply(Data("binary".utf8), nil)
    return nil
}
let genericTextProvider = NSItemProvider(item: body as NSString, typeIdentifier: UTType.text.identifier)
let utf16Provider = NSItemProvider()
utf16Provider.registerDataRepresentation(forTypeIdentifier: UTType.utf16ExternalPlainText.identifier, visibility: .all) { reply in
    reply(body.data(using: .utf16), nil)
    return nil
}
for input in [item([plainTextProvider], body: "duplicate"), item([genericTextProvider]), item([utf16Provider]), item(body: body)] {
    guard case .text(let loaded) = try loadShared([input]).get() else { preconditionFailure("expected text") }
    check(loaded == body)
}
guard case .files(let namedText) = try loadShared([item([provider(textFile, type: .plainText, name: "Notes.txt")])]).get() else {
    preconditionFailure("a named text file should remain a file")
}
check(namedText.first?["name"] as? String == "Notes.txt")
let beforeTextErrors = batches()
for inputs in [[item([plainTextProvider, pdfFileProvider])], [item([plainTextProvider]), item(body: body)],
               [item(body: "")], [item(body: String(repeating: "文", count: AirQuickCommand.maxTextBytes / 3 + 1))],
               [item([webURLProvider], body: "link caption")]] {
    rejects { _ = try loadShared(inputs).get() }
}
check(batches() == beforeTextErrors)
let attachments = [webURLProvider, textFileProvider, pdfFileProvider, provider(image, type: .heic, name: "Snapshot"), dataOnlyProvider]
guard case .files(let sharedLoaded) = try loadShared([item(attachments, body: "file caption")]).get() else { preconditionFailure("expected files") }
check(sharedLoaded.map { $0["name"] as! String } == ["Meeting Notes.txt", "Report.pdf", "Snapshot.heic", "archive.bin"])
check((try? Data(contentsOf: URL(string: sharedLoaded[0]["url"] as! String)!)) == Data("agenda".utf8))
check((try? Data(contentsOf: URL(string: sharedLoaded[1]["url"] as! String)!)) == Data("%PDF-1.4".utf8))
check((try? Data(contentsOf: URL(string: sharedLoaded[3]["url"] as! String)!)) == Data("binary".utf8))
let sharedBatches = batches().count
rejects { _ = try loadShared([item([pdfFileProvider, failing])]).get() }
check(batches().count == sharedBatches)
AirQuickSelection.cleanupOutgoing(documents: documents)
check(batches().isEmpty)
print("Share extension provider tests passed: text, file URLs, encodings, mixed selections, size limits, cleanup")
