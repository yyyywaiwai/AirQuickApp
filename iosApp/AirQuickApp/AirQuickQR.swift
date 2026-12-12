import CoreImage.CIFilterBuiltins
import Foundation

enum AirQuickQRError: String, Error {
    case camera = "qr_camera"
    case invalid = "qr_invalid"
    case unavailable = "qr_unavailable"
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
import UIKit
import UniformTypeIdentifiers

final class AirQuickQRScanner: UIViewController, AVCaptureMetadataOutputObjectsDelegate, PHPickerViewControllerDelegate {
    private let session = AVCaptureSession()
    private let queue = DispatchQueue(label: "AirQuickApp.qr.camera", qos: .userInitiated)
    private lazy var previewLayer = AVCaptureVideoPreviewLayer(session: session)
    private let preview = UIView()
    private let instruction = UILabel()
    private let photos = UIButton(type: .system)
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
        let navigation = UINavigationController(rootViewController: scanner)
        navigation.modalPresentationStyle = .fullScreen
        controller.present(navigation, animated: true)
    }

    override func viewDidLoad() {
        super.viewDidLoad()
        title = NSLocalizedString("qr_scan_title", comment: "")
        navigationItem.leftBarButtonItem = UIBarButtonItem(systemItem: .cancel, primaryAction: UIAction { [weak self] _ in
            self?.finish(.success(nil))
        })
        view.backgroundColor = .systemBackground
        preview.backgroundColor = .black
        preview.layer.cornerRadius = 16
        preview.clipsToBounds = true
        previewLayer.videoGravity = .resizeAspectFill
        preview.layer.addSublayer(previewLayer)
        instruction.text = NSLocalizedString("qr_scan_hint", comment: "")
        instruction.textAlignment = .center
        instruction.font = .preferredFont(forTextStyle: .body)
        instruction.adjustsFontForContentSizeCategory = true
        instruction.numberOfLines = 0
        instruction.setContentHuggingPriority(.defaultLow - 1, for: .vertical)

        var config = UIButton.Configuration.tinted()
        config.title = NSLocalizedString("qr_scan_photo", comment: "")
        config.image = UIImage(systemName: "photo")
        config.imagePadding = 8
        config.buttonSize = .large
        photos.configuration = config
        photos.addTarget(self, action: #selector(pickPhoto), for: .touchUpInside)
        let stack = UIStackView(arrangedSubviews: [preview, instruction, photos])
        stack.axis = .vertical
        stack.spacing = 16
        stack.translatesAutoresizingMaskIntoConstraints = false
        view.addSubview(stack)
        let frame = view.layoutMarginsGuide
        NSLayoutConstraint.activate([
            stack.topAnchor.constraint(equalTo: frame.topAnchor, constant: 8),
            stack.bottomAnchor.constraint(equalTo: frame.bottomAnchor, constant: -8),
            stack.leadingAnchor.constraint(equalTo: frame.leadingAnchor),
            stack.trailingAnchor.constraint(equalTo: frame.trailingAnchor),
            photos.heightAnchor.constraint(greaterThanOrEqualToConstant: 44)
        ])
    }

    override func viewDidLayoutSubviews() {
        super.viewDidLayoutSubviews()
        previewLayer.frame = preview.bounds
        guard let orientation = view.window?.windowScene?.interfaceOrientation,
              let video = AVCaptureVideoOrientation(rawValue: orientation.rawValue),
              let connection = previewLayer.connection, connection.isVideoOrientationSupported else { return }
        connection.videoOrientation = video
    }

    override func viewDidAppear(_ animated: Bool) {
        super.viewDidAppear(animated)
        guard photos.isEnabled, !preview.isHidden, completion != nil else { return }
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
        preview.isHidden = true
        instruction.text = NSLocalizedString("qr_scan_camera_off", comment: "")
        UIAccessibility.post(notification: .announcement, argument: instruction.text)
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
                if started { self.view.setNeedsLayout() } else { self.cameraUnavailable() }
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

    @objc private func pickPhoto() {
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
        photos.isEnabled = false
        photos.configuration?.showsActivityIndicator = true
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
