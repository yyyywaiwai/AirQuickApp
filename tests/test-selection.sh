#!/bin/sh
set -eu
cd "$(dirname "$0")/.."
output="$(mktemp -d "${TMPDIR:-/tmp}/airquick-selection.XXXXXX")"
trap 'rm -rf "$output"' EXIT
swiftc AirQuickCore/Sources/AirQuickCore/AQFolderTransfer.swift iosApp/AirQuickApp/Transport/AirQuickCommand.swift iosApp/AirQuickApp/AirQuickSelection.swift iosApp/SelectionTests/main.swift -o "$output/tests"
"$output/tests"
python3 - <<'PY'
from pathlib import Path

source = Path('iosApp/AirQuickApp/AirQuickApp.swift').read_text()
assert 'UIAdaptivePresentationControllerDelegate' in source
assert source.count('picker.presentationController?.delegate = self') == 2
dismiss = source.split('func presentationControllerDidDismiss', 1)[1].split('func documentPicker(', 1)[0]
assert 'selectionPending = false' in dismiss
document = source.split('didPickDocumentsAt urls:', 1)[1].split('func picker(', 1)[0]
assert 'guard !urls.isEmpty else { selectionPending = false; return }' in document
picker = source.split('func picker(', 1)[1].split('private func selectionCompleted', 1)[0]
assert 'picker.dismiss(animated: true)\n' in picker
assert 'guard !results.isEmpty else { selectionPending = false; return }' in picker
assert 'AirQuickSelection.loadPhotos' in picker
selection = source.split('private func selectionCompleted', 1)[1]
assert 'AirQuickThumbnails.first' not in selection
assert selection.index('self.bridge.update(json: json)') < selection.index('AirQuickThumbnails.load(urls)')
print('Picker dismissal, cancellation and nonblocking selection publication checks passed')
PY
