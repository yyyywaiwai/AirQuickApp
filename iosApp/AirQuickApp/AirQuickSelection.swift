import Foundation
import UniformTypeIdentifiers

/// A selection is published only after every source has a validated sandbox copy.
final class AirQuickSelection {
    private let directory: URL
    private let expectedCount: Int
    private var files: [[String: Any]] = []
    private var fileCount = 0
    private var total: Int64 = 0
    private var completed = false

    init(count: Int, documents: URL? = nil) throws {
        guard (1...1024).contains(count) else { throw Self.invalid("file_count_limit") }
        expectedCount = count
        let root = try documents ?? FileManager.default.url(for: .documentDirectory, in: .userDomainMask, appropriateFor: nil, create: true)
        directory = root.appendingPathComponent("Outgoing", isDirectory: true).appendingPathComponent(UUID().uuidString, isDirectory: true)
        try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
    }

    deinit { if !completed { discard() } }

    private func discard() { try? FileManager.default.removeItem(at: directory) }

    func append(_ url: URL, suggestedName: String? = nil) throws {
        let manager = FileManager.default
        let limit: Int64 = 4 * 1024 * 1024 * 1024
        let reserve: Int64 = 64 * 1024 * 1024
        guard url.isFileURL, files.count < expectedCount, fileCount < 1024 else { throw Self.invalid("file_count_limit") }
        let accessed = url.startAccessingSecurityScopedResource()
        defer { if accessed { url.stopAccessingSecurityScopedResource() } }
        let values = try url.resourceValues(forKeys: [.isRegularFileKey, .isDirectoryKey, .isSymbolicLinkKey, .fileSizeKey])
        if values.isDirectory == true, values.isSymbolicLink == false {
            let batch = directory.appendingPathComponent(UUID().uuidString, isDirectory: true)
            let name = suggestedName.flatMap { AQFolderTransfer.validName($0) ? $0 : nil } ?? url.lastPathComponent
            let destination = batch.appendingPathComponent(name, isDirectory: true)
            try manager.createDirectory(at: batch, withIntermediateDirectories: false)
            var staged = false
            defer { if !staged { try? manager.removeItem(at: batch) } }
            do {
                let result = try AQFolderTransfer.stage(url, to: destination, maxFiles: 1024 - fileCount, maxBytes: limit - total)
                guard let count = result["count"]?.intValue, let size = result["size"]?.int64Value else { throw Self.invalid("file_read_failed") }
                total += size
                fileCount += count
                files.append(["name": name + "/", "url": destination.absoluteString, "size": size, "fileCount": count])
                staged = true
                return
            } catch AQFolderTransfer.Failure.fileCount { throw Self.invalid("file_count_limit") }
              catch AQFolderTransfer.Failure.fileSize { throw Self.invalid("file_size_limit") }
              catch AQFolderTransfer.Failure.noSpace { throw Self.invalid("not_enough_space") }
              catch AQFolderTransfer.Failure.changed { throw Self.invalid("file_changed") }
              catch { throw Self.invalid("file_read_failed") }
        }
        guard values.isRegularFile == true, values.isSymbolicLink != true, let size = values.fileSize, size >= 0,
              Int64(size) <= limit - total else { throw Self.invalid("file_size_limit") }
        guard let available = try directory.resourceValues(forKeys: [.volumeAvailableCapacityKey]).volumeAvailableCapacity,
              Int64(available) >= Int64(size) + reserve else { throw Self.invalid("not_enough_space") }
        let fileDirectory = directory.appendingPathComponent(UUID().uuidString, isDirectory: true)
        try manager.createDirectory(at: fileDirectory, withIntermediateDirectories: true)
        var name = url.lastPathComponent
        if let suggestedName, !suggestedName.isEmpty, suggestedName != ".", suggestedName != "..",
           !suggestedName.contains("/"), !suggestedName.unicodeScalars.contains(where: CharacterSet.controlCharacters.contains) {
            name = suggestedName
            // The representation's extension wins if Photos supplied a different format.
            if !url.pathExtension.isEmpty && (name as NSString).pathExtension.lowercased() != url.pathExtension.lowercased() {
                if let suggestedType = UTType(filenameExtension: (name as NSString).pathExtension),
                   suggestedType.conforms(to: .image) || suggestedType.conforms(to: .movie) || suggestedType.conforms(to: .video) {
                    name = (name as NSString).deletingPathExtension
                }
                name += "." + url.pathExtension
            }
        }
        let destination = fileDirectory.appendingPathComponent(name)
        try manager.copyItem(at: url, to: destination)
        #if os(iOS)
        // Keep a selected file readable if the user locks the device during transfer.
        try manager.setAttributes([.protectionKey: FileProtectionType.completeUntilFirstUserAuthentication], ofItemAtPath: destination.path)
        #endif
        guard try destination.resourceValues(forKeys: [.fileSizeKey]).fileSize == size else { throw Self.invalid("file_changed") }
        fileCount += 1
        total += Int64(size)
        files.append(["name": destination.lastPathComponent, "url": destination.absoluteString, "size": size])
    }

    func finish() throws -> [[String: Any]] {
        guard files.count == expectedCount else { throw Self.invalid("file_count_limit") }
        completed = true
        return files
    }

    static func copy(_ urls: [URL], documents: URL? = nil) throws -> [[String: Any]] {
        let selection = try AirQuickSelection(count: urls.count, documents: documents)
        for url in urls { try selection.append(url) }
        return try selection.finish()
    }

    private static func invalid(_ key: String) -> NSError {
        NSError(domain: "AirQuickApp", code: 1, userInfo: [NSLocalizedDescriptionKey: NSLocalizedString(key, comment: "")])
    }

    static func cleanupOutgoing(documents: URL? = nil) {
        guard let root = try? documents ?? FileManager.default.url(for: .documentDirectory, in: .userDomainMask, appropriateFor: nil, create: false) else { return }
        try? FileManager.default.removeItem(at: root.appendingPathComponent("Outgoing", isDirectory: true))
    }

    enum SharedContent {
        case files([[String: Any]])
        case text(String)
    }

    static func loadPhotos(_ providers: [NSItemProvider], documents: URL? = nil, completion: @escaping (Result<[[String: Any]], Error>) -> Void) {
        loadProviders(providers, documents: documents, sharedItems: false, completion: completion)
    }

    static func loadSharedItems(_ items: [NSExtensionItem], documents: URL? = nil, completion: @escaping (Result<SharedContent, Error>) -> Void) {
        var files: [NSItemProvider] = []
        var texts: [(NSItemProvider, String)] = []
        for item in items {
            var providers = item.attachments ?? []
            if providers.isEmpty, let body = item.attributedContentText?.string {
                providers = [NSItemProvider(object: body as NSString)]
            }
            for provider in providers {
                let fileType = preferredFileRepresentationType(for: provider, includeText: false)
                if provider.hasItemConformingToTypeIdentifier(UTType.fileURL.identifier) {
                    files.append(provider)
                } else if let type = provider.registeredTypeIdentifiers.first(where: {
                    $0 == UTType.text.identifier || UTType($0)?.conforms(to: .plainText) == true
                }), fileType == nil || fileType == UTType.data.identifier {
                    texts.append((provider, type))
                } else if fileType != nil {
                    files.append(provider)
                }
            }
        }
        if let (provider, type) = texts.first {
            guard files.isEmpty, texts.count == 1 else { completion(.failure(invalid("share_text_separately"))); return }
            // Older hosts vend NSString items for public.text; newer ones vend encoded bytes.
            provider.loadItem(forTypeIdentifier: type, options: nil) { value, error in
                let text: String?
                if let bytes = value as? Data {
                    guard bytes.count <= 2 * AirQuickCommand.maxTextBytes + 2 else { completion(.failure(invalid("invalid_text"))); return }
                    let encodingType = type == UTType.text.identifier ? UTType.plainText.identifier : type
                    text = try? NSString.object(withItemProviderData: bytes, typeIdentifier: encodingType) as String
                } else {
                    text = value as? String
                }
                guard let text else { completion(.failure(error ?? invalid("file_read_failed"))); return }
                guard AirQuickCommand.validText(text) else { completion(.failure(invalid("invalid_text"))); return }
                completion(.success(.text(text)))
            }
        } else {
            guard !files.isEmpty else { completion(.failure(invalid("file_read_failed"))); return }
            loadProviders(files, documents: documents, sharedItems: true) { completion($0.map(SharedContent.files)) }
        }
    }

    private static func loadProviders(_ providers: [NSItemProvider], documents: URL?, sharedItems: Bool,
                                      completion: @escaping (Result<[[String: Any]], Error>) -> Void) {
        do {
            let selection = try AirQuickSelection(count: providers.count, documents: documents)
            loadNext(providers[...], into: selection, sharedItems: sharedItems, completion: completion)
        } catch { completion(.failure(error)) }
    }

    private static func loadNext(_ providers: ArraySlice<NSItemProvider>, into selection: AirQuickSelection, sharedItems: Bool,
                                 completion: @escaping (Result<[[String: Any]], Error>) -> Void) {
        guard let provider = providers.first else {
            do { completion(.success(try selection.finish())) }
            catch { selection.discard(); completion(.failure(error)) }
            return
        }
        let advance = {
            DispatchQueue.global(qos: .userInitiated).async {
                loadNext(providers.dropFirst(), into: selection, sharedItems: sharedItems, completion: completion)
            }
        }
        if sharedItems && provider.hasItemConformingToTypeIdentifier(UTType.fileURL.identifier) {
            _ = provider.loadObject(ofClass: URL.self) { url, error in
                if let url, url.isFileURL {
                    do {
                        try selection.append(url, suggestedName: provider.suggestedName)
                        advance()
                        return
                    } catch {
                        if let fallbackType = preferredFileRepresentationType(for: provider, includeText: true) {
                            loadRepresentation(provider, typeIdentifier: fallbackType, into: selection, onSuccess: advance, onFailure: completion)
                            return
                        }
                        selection.discard()
                        completion(.failure(error))
                        return
                    }
                }
                if let fallbackType = preferredFileRepresentationType(for: provider, includeText: true) {
                    loadRepresentation(provider, typeIdentifier: fallbackType, into: selection, onSuccess: advance, onFailure: completion)
                    return
                }
                selection.discard()
                completion(.failure(error ?? invalid("file_read_failed")))
            }
            return
        }
        let identifier = sharedItems
            ? preferredFileRepresentationType(for: provider, includeText: false)
            : preferredMediaType(for: provider)
        guard let identifier else { selection.discard(); completion(.failure(invalid("file_read_failed"))); return }
        loadRepresentation(provider, typeIdentifier: identifier, into: selection, onSuccess: advance, onFailure: completion)
    }

    private static func loadRepresentation(_ provider: NSItemProvider, typeIdentifier: String, into selection: AirQuickSelection,
                                           onSuccess: @escaping () -> Void, onFailure: @escaping (Result<[[String: Any]], Error>) -> Void) {
        provider.loadFileRepresentation(forTypeIdentifier: typeIdentifier) { url, error in
            do {
                if let error { throw error }
                guard let url else { throw invalid("file_read_failed") }
                // Provider URLs expire when this callback returns; copy synchronously here.
                try selection.append(url, suggestedName: provider.suggestedName)
                onSuccess()
            } catch { selection.discard(); onFailure(.failure(error)) }
        }
    }

    private static func preferredMediaType(for provider: NSItemProvider) -> String? {
        provider.registeredTypeIdentifiers.first { identifier in
            guard let type = UTType(identifier) else { return false }
            return type.conforms(to: .image) || type.conforms(to: .movie) || type.conforms(to: .video)
        }
    }

    private static func preferredFileRepresentationType(for provider: NSItemProvider, includeText: Bool) -> String? {
        if provider.hasItemConformingToTypeIdentifier(UTType.folder.identifier) { return UTType.folder.identifier }
        if let media = provider.registeredTypeIdentifiers.first(where: { identifier in
            guard let type = UTType(identifier) else { return false }
            return type.conforms(to: .image) || type.conforms(to: .movie) || type.conforms(to: .video) || type.conforms(to: .audio)
        }) {
            return media
        }
        return provider.registeredTypeIdentifiers.first { identifier in
            guard let type = UTType(identifier) else { return false }
            if type.conforms(to: .url) || type == .fileURL { return false }
            if type.conforms(to: .text) {
                // A provider can vend a named .txt document without exposing its file URL.
                let ext = (provider.suggestedName as NSString?)?.pathExtension ?? ""
                return includeText || UTType(filenameExtension: ext)?.conforms(to: .text) == true
            }
            return type.conforms(to: .data)
        }
    }
}
