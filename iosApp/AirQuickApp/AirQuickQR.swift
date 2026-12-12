import CoreImage.CIFilterBuiltins
import Foundation

enum AirQuickQRError: String, Error {
    case camera = "qr_camera"
    case invalid = "qr_invalid"
    case unavailable = "qr_unavailable"
}

// Accept only the validated Quick Share key passed by Safari, never an arbitrary URL.
enum AirQuickQRLink {
    private static let appPrefix = "airquickapp://qrcode#key="
    private static let googlePrefix = "https://quickshare.google/qrcode#key="

    static func quickShareURL(for link: String) -> String? {
        guard link.utf8.count == appPrefix.utf8.count + 47, link.hasPrefix(appPrefix) else { return nil }
        let value = googlePrefix + link.dropFirst(appPrefix.count)
        return AQQRPairing.receiver(scanned: value) == nil ? nil : value
    }
}

enum AirQuickQRImage {
    static func pngBase64(_ value: String) -> String? {
        let filter = CIFilter.qrCodeGenerator()
        filter.message = Data(value.utf8)
        filter.correctionLevel = "M"
        guard let code = filter.outputImage else { return nil }

        // Keep a white quiet zone even in dark mode, and scale whole modules without blending.
        let paper = CIImage(color: .white).cropped(to: code.extent.insetBy(dx: -4, dy: -4))
        let image = code.composited(over: paper).samplingNearest()
            .transformed(by: CGAffineTransform(scaleX: 12, y: 12))
        return CIContext().pngRepresentation(of: image, format: .RGBA8, colorSpace: CGColorSpaceCreateDeviceRGB())?
            .base64EncodedString()
    }
}

#if !AIRQUICK_APP_EXTENSION
import ImageIO
import Vision

extension AirQuickQRImage {
    // Read the picker-provided file before its completion handler returns. Never copy it to Downloads.
    static func scan(_ url: URL) -> String? {
        guard url.isFileURL,
              let source = CGImageSourceCreateWithURL(url as CFURL, [kCGImageSourceShouldCache: false] as CFDictionary),
              let image = CGImageSourceCreateThumbnailAtIndex(source, 0, [
                  kCGImageSourceCreateThumbnailFromImageAlways: true,
                  kCGImageSourceCreateThumbnailWithTransform: true,
                  kCGImageSourceThumbnailMaxPixelSize: 2048,
              ] as CFDictionary) else { return nil }
        let request = VNDetectBarcodesRequest()
        request.symbologies = [.qr]
        do {
            try VNImageRequestHandler(cgImage: image).perform([request])
            guard let codes = request.results, codes.count == 1 else { return nil }
            return codes[0].payloadStringValue
        } catch {
            return nil
        }
    }
}

#if canImport(UIKit)
@preconcurrency import AVFoundation
import PhotosUI
import Shared
import UIKit
import UniformTypeIdentifiers

// AVFoundation owns the pixels; the surrounding screen is the same Material
// Expressive Compose UI used by the app. UIKitView can resize without rotating
// its hosting controller, so update orientation here as well.
private final class QRPreview: UIView {
    override class var layerClass: AnyClass { AVCaptureVideoPreviewLayer.self }
    var video: AVCaptureVideoPreviewLayer { layer as! AVCaptureVideoPreviewLayer }

    override func layoutSubviews() {
        super.layoutSubviews()
        guard let orientation = window?.windowScene?.interfaceOrientation,
              let rotation = AVCaptureVideoOrientation(rawValue: orientation.rawValue),
              let connection = video.connection, connection.isVideoOrientationSupported else { return }
        connection.videoOrientation = rotation
    }
}

final class AirQuickQRScanner: UIViewController, AVCaptureMetadataOutputObjectsDelegate, PHPickerViewControllerDelegate {
    private let session = AVCaptureSession()
    private let queue = DispatchQueue(label: "AirQuickApp.qr.camera", qos: .userInitiated)
    private let preview = QRPreview()
    private let state = QrScannerState()
    private var completion: ((Result<String?, AirQuickQRError>) -> Void)?
    private var scanning = false

    static func present(from controller: UIViewController,
                        completion: @escaping (Result<String?, AirQuickQRError>) -> Void) {
        guard controller.viewIfLoaded?.window != nil, controller.presentedViewController == nil else {
            completion(.failure(.unavailable))
            return
        }
        let scanner = AirQuickQRScanner()
        scanner.completion = completion
        scanner.modalPresentationStyle = .fullScreen
        controller.present(scanner, animated: true)
    }

    override func viewDidLoad() {
        super.viewDidLoad()
        preview.isUserInteractionEnabled = false
        preview.video.session = session
        preview.video.videoGravity = .resizeAspectFill
        preview.layer.cornerRadius = 36
        preview.clipsToBounds = true
        let screen = MainViewControllerKt.ScannerViewController(
            state: state, preview: preview,
            onClose: { [weak self] in self?.finish(.success(nil)) },
            onPhoto: { [weak self] in self?.pickPhoto() }
        )
        addChild(screen)
        screen.view.frame = view.bounds
        screen.view.autoresizingMask = [.flexibleWidth, .flexibleHeight]
        view.addSubview(screen.view)
        screen.didMove(toParent: self)
    }

    override func viewDidAppear(_ animated: Bool) {
        super.viewDidAppear(animated)
        guard !state.loading, !state.cameraUnavailable, completion != nil else { return }
        scanning = true
        switch AVCaptureDevice.authorizationStatus(for: .video) {
        case .authorized:
            startCamera()
        case .notDetermined:
            AVCaptureDevice.requestAccess(for: .video) { [weak self] granted in
                DispatchQueue.main.async { [weak self] in
                    if granted { self?.startCamera() } else { self?.cameraUnavailable() }
                }
            }
        default:
            cameraUnavailable()
        }
    }

    override func viewWillDisappear(_ animated: Bool) {
        super.viewWillDisappear(animated)
        scanning = false
        queue.async { [session] in session.stopRunning() }
    }

    private func cameraUnavailable() {
        guard scanning else { return }
        scanning = false
        state.cameraUnavailable = true
    }

    private func startCamera() {
        guard scanning else { return }
        queue.async { [weak self, session] in
            guard let self else { return }
            if session.inputs.isEmpty {
                guard let camera = AVCaptureDevice.default(.builtInWideAngleCamera, for: .video, position: .back),
                      let input = try? AVCaptureDeviceInput(device: camera), session.canAddInput(input) else {
                    DispatchQueue.main.async { self.cameraUnavailable() }
                    return
                }
                session.addInput(input)
                let output = AVCaptureMetadataOutput()
                guard session.canAddOutput(output) else {
                    session.removeInput(input)
                    DispatchQueue.main.async { self.cameraUnavailable() }
                    return
                }
                session.addOutput(output)
                guard output.availableMetadataObjectTypes.contains(.qr) else {
                    session.removeOutput(output)
                    session.removeInput(input)
                    DispatchQueue.main.async { self.cameraUnavailable() }
                    return
                }
                output.setMetadataObjectsDelegate(self, queue: .main)
                output.metadataObjectTypes = [.qr]
            }
            session.startRunning()
            let started = session.isRunning
            DispatchQueue.main.async {
                if started { self.preview.setNeedsLayout() } else { self.cameraUnavailable() }
            }
        }
    }

    nonisolated func metadataOutput(_ output: AVCaptureMetadataOutput, didOutput metadataObjects: [AVMetadataObject],
                                    from connection: AVCaptureConnection) {
        guard metadataObjects.count == 1,
              let code = metadataObjects.first as? AVMetadataMachineReadableCodeObject,
              let value = code.stringValue else { return }
        MainActor.assumeIsolated {
            if scanning { finish(.success(value)) }
        }
    }

    private func pickPhoto() {
        guard completion != nil, presentedViewController == nil, !state.loading else { return }
        scanning = false
        var config = PHPickerConfiguration()
        config.filter = .images
        config.selectionLimit = 1
        let picker = PHPickerViewController(configuration: config)
        picker.delegate = self
        picker.modalPresentationStyle = .fullScreen
        present(picker, animated: true)
    }

    func picker(_ picker: PHPickerViewController, didFinishPicking results: [PHPickerResult]) {
        guard let provider = results.first?.itemProvider else {
            picker.dismiss(animated: true)
            return
        }
        state.loading = true
        picker.dismiss(animated: true) { [weak self] in
            provider.loadFileRepresentation(forTypeIdentifier: UTType.image.identifier) { [weak self] url, _ in
                let value = url.flatMap(AirQuickQRImage.scan)
                DispatchQueue.main.async { [weak self] in
                    if let value { self?.finish(.success(value)) }
                    else { self?.finish(.failure(.invalid)) }
                }
            }
        }
    }

    private func finish(_ result: Result<String?, AirQuickQRError>) {
        guard let completion else { return }
        self.completion = nil
        scanning = false
        dismiss(animated: true) { completion(result) }
    }
}
#endif
#endif
