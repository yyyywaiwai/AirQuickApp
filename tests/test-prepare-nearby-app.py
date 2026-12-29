#!/usr/bin/env python3
"""Exercise verified legacy migration and safe replacement of the app SDK."""
import hashlib
from difflib import unified_diff
import os
from pathlib import Path
import shutil
import subprocess
import tempfile

repo = Path(__file__).resolve().parents[1]
script = (repo / 'scripts/prepare-nearby-app.sh').read_text()
hotspot = 'internal/platform/implementation/apple/Mediums/Hotspot/GNCHotspotMedium.m'
wifi = 'internal/platform/implementation/apple/wifi_hotspot.mm'
bwu = 'connections/implementation/mediums/wifi_hotspot/wifi_hotspot_bwu_handler.cc'
pcp = 'connections/implementation/base_pcp_handler.cc'
manager = 'connections/implementation/bwu_manager.cc'
params = 'internal/platform/implementation/apple/Mediums/WiFiCommon/GNCNWParameters.m'
gate = 'connections/implementation/aq_ble_peer_ready_gate.h'
wait_discoverer = 'connections/swift/NearbyConnections/Sources/Discoverer.swift'
package = 'Package.swift'
old = [hotspot, wifi, bwu, 'connections/implementation/endpoint_channel.h',
       'connections/implementation/base_endpoint_channel.h',
       'connections/implementation/base_endpoint_channel.cc', pcp, gate,
       'connections/implementation/mediums/ble.cc',
       'internal/platform/implementation/apple/ble_medium.mm',
       'internal/platform/implementation/apple/Mediums/BLE/GNCBLEMedium.h',
       'internal/platform/implementation/apple/Mediums/BLE/GNCBLEMedium.m']
previous_lan = [hotspot, pcp, manager, params]
tracker = 'connections/implementation/mediums/ble/discovered_peripheral_tracker'
previous = old + [params, wait_discoverer, package]
payload_manager = 'connections/implementation/payload_manager.cc'
ble_leaks = 'internal/platform/implementation/apple/Mediums/BLE/GNCLeaks.m'
previous_tracker = previous + [tracker + '.cc', tracker + '.h']
previous_payload = previous_tracker + [payload_manager]
diagnostics = ['connections/implementation/p2p_cluster_pcp_handler.cc',
               'internal/platform/implementation/apple/Mediums/WiFiCommon/GNCNWFramework.m']
previous_diagnostics = previous_payload + diagnostics
platform = 'internal/platform/implementation/apple/platform.mm'
aware = 'internal/platform/implementation/apple/wifi_aware.mm'
aware_swift = 'internal/platform/implementation/apple/Mediums/Aware/WiFiAwareMedium.swift'
aware_paths = [platform, aware, manager, 'connections/implementation/aq_ingress_policy.h',
               'connections/implementation/offline_service_controller.cc']
current = previous_diagnostics + [aware_swift] + aware_paths
digest = lambda data: hashlib.sha256(data).hexdigest()


def tree_manifest(tree):
    return ''.join(f'{digest(p.read_bytes())}  ./{p.relative_to(tree)}\n'
                   for p in sorted(tree.rglob('*')) if p.is_file())

with tempfile.TemporaryDirectory() as tmp:
    root = Path(tmp)
    for d in ('AirQuickCore/scripts', 'AirQuickCore/vendor/google-nearby', 'scripts/nearby-app', 'baseline'):
        (root / d).mkdir(parents=True)
    baseline = root / 'baseline'
    for name in set(old + current + previous_lan + [ble_leaks, 'other/file']) - {gate}:
        p = baseline / name
        p.parent.mkdir(parents=True, exist_ok=True)
        p.write_text('base ' + name + '\n')
    manifest = tree_manifest(baseline)
    vendor = root / 'AirQuickCore/vendor/google-nearby'
    (vendor / 'source-files.sha256').write_text(manifest)
    (vendor / 'source-symlinks.tsv').write_text('')
    legacy = b'legacy stub'
    prepare = root / 'scripts/prepare-nearby-app.sh'
    def bake(manifest_text):
        s = script.replace('21353e5330dd4b905919e40296a4eb64c9a7b234dffce683c8ab8c8f0774c0a0', digest(manifest_text.encode()))
        s = s.replace('3ead27cda666a395fafcd05f7b070ab3347f092a2a74d7a5e0adc14efc3c34be', digest(b''))
        s = s.replace('440c6a388a8a579f9f6218a42439972aee5cc5fff7c06f77e810f9aa8608d601', digest(legacy))
        prepare.write_text(s)
    bake(manifest)
    (root / 'AirQuickCore/scripts/prepare-nearby-sdk.sh').write_text('''#!/bin/bash
set -eu
root="$(cd "$(dirname "$0")/.." && pwd)"
mkdir -p "$root/.build"
cp -R "$AQ_NEARBY_SOURCE" "$root/.build/nearby-sdk-product"
''')
    app = root / 'scripts/nearby-app'
    (app / 'GNCHotspotMedium.m').write_text('stub')
    (app / 'aq_ble_peer_ready_gate.h').write_text('peer gate')
    def make_patch(name, paths):
        chunks = []
        for path in paths:
            text = (baseline / path).read_text()
            chunks.extend(unified_diff(text.splitlines(keepends=True),
                (text + name + '\n').splitlines(keepends=True),
                fromfile='a/' + path, tofile='b/' + path))
        (app / name).write_text(''.join(chunks))
    make_patch('peer-recovered.patch', old[3:7])
    make_patch('ble-peripheral-lifecycle.patch', [old[9]])
    make_patch('discovery-diagnostics.patch', diagnostics)
    make_patch('parallel-ble-discovery.patch', previous_tracker[-2:])
    make_patch('wait-for-file-wifi.patch', [payload_manager])
    make_patch('wifi-aware.patch', aware_paths)
    def fake_script(name, paths):
        (app / name).write_text(f"""from pathlib import Path
import sys
root = Path(sys.argv[1])
for name in {paths!r}:
    p = root / name
    p.write_text(p.read_text() + {name!r} + '\\n')
""")
    fake_script('redact-hotspot.py', [wifi, bwu])
    fake_script('patch-ble-discovery.py', [pcp])
    fake_script('patch-lan-cache-wait.py', [wait_discoverer])
    fake_script('patch-network.py', [params])
    fake_script('patch-aware.py', [aware_swift])
    fake_script('patch-package.py', [package])
    output = root / '.build/airquick-app'
    output.mkdir(parents=True)
    target = output / 'nearby-sdk-product'
    state = output / 'nearby-app-overlays.sha256'
    saved_files = output / 'nearby-app-tree.sha256'
    saved_links = output / 'nearby-app-tree-symlinks.tsv'
    env = dict(os.environ, AQ_NEARBY_SOURCE=str(baseline))
    def run(ok=True):
        r = subprocess.run(['bash', str(prepare), '--offline'], env=env, capture_output=True, text=True)
        assert (r.returncode == 0) == ok, r.stdout + r.stderr
        return r
    def install_previous(paths):
        shutil.rmtree(target, ignore_errors=True)
        shutil.copytree(baseline, target)
        for name in paths:
            p = target / name
            p.parent.mkdir(parents=True, exist_ok=True)
            p.write_text('old overlay ' + name)
        state.write_text(''.join(f'{digest((target / n).read_bytes())}  ./{n}\n' for n in paths))
    def verify_current():
        assert (target / hotspot).read_text() == 'stub'
        assert (target / gate).read_text() == 'peer gate'
        assert (target / old[9]).read_text().endswith('ble-peripheral-lifecycle.patch\n')
        assert (target / params).read_text().endswith('patch-network.py\n')
        assert (target / pcp).read_text().endswith('patch-ble-discovery.py\n')
        assert (target / wait_discoverer).read_text().endswith('patch-lan-cache-wait.py\n')
        assert (target / package).read_text().endswith('patch-package.py\n')
        for path in aware_paths:
            assert (target / path).read_text().endswith('wifi-aware.patch\n')
        assert (target / aware_swift).read_text().endswith('patch-aware.py\n')
        for path in previous_tracker[-2:]:
            assert (target / path).read_text().endswith('parallel-ble-discovery.patch\n')
        assert (target / payload_manager).read_text().endswith('wait-for-file-wifi.patch\n')
        for path in diagnostics:
            assert (target / path).read_text().endswith('discovery-diagnostics.patch\n')
        assert len(state.read_text().splitlines()) == len(current)
    # An incomplete Aware overlay must not masquerade as an older SDK of the same size.
    install_previous(old[:-1] + [aware])
    run(False)
    for paths in (old[:3], old, previous_lan, old + [params], old + [params, wait_discoverer], previous, previous_tracker, previous_payload, previous_diagnostics, current):
        install_previous(paths)
        edit = target / 'other/file'
        original = edit.read_bytes()
        edit.write_bytes(original + b' edited')
        prevstate = state.read_bytes()
        run(False)
        assert edit.read_bytes() == original + b' edited' and state.read_bytes() == prevstate
        edit.write_bytes(original)
        (target / '.DS_Store').write_bytes(b'finder')
        scheme = target / '.swiftpm/xcode/xcuserdata/test.xcuserdatad/xcschemes/xcschememanagement.plist'
        scheme.parent.mkdir(parents=True)
        scheme.write_bytes(b'scheme')
        run()
        verify_current()
        assert (target / '.DS_Store').read_bytes() == b'finder' and scheme.read_bytes() == b'scheme'
        run()
    # The previous App build tracked GNCLeaks.m as an overlay; Core now owns that file.
    install_previous(current + [ble_leaks])
    saved_files.write_text(tree_manifest(target))
    saved_links.write_text('')
    leaks = target / ble_leaks
    old_leaks = leaks.read_bytes()
    leaks.write_bytes(old_leaks + b' user edit')
    run(False)
    assert leaks.read_bytes() == old_leaks + b' user edit'
    leaks.write_bytes(old_leaks)
    assert 'changed; rebuilding' in run().stdout
    verify_current()
    assert leaks.read_bytes() == (baseline / ble_leaks).read_bytes()
    assert ble_leaks not in state.read_text()
    assert 'Verified pinned Nearby app source' in run().stdout
    # Legacy untracked state, arbitrary subsets, local modifications and symlinks.
    state.unlink()
    shutil.rmtree(target)
    shutil.copytree(baseline, target)
    (target / hotspot).write_bytes(legacy)
    run()
    verify_current()
    saved = state.read_bytes()
    state.write_bytes(saved.splitlines(keepends=True)[0])
    saved_files.unlink()
    saved_links.unlink()
    run(False)
    state.write_bytes(saved)
    for name in current + ['other/file']:
        p = target / name
        before = p.read_bytes()
        p.write_bytes(before + b' changed')
        run(False)
        assert p.read_bytes() == before + b' changed'
        p.write_bytes(before)
    rogue = target / 'unexpected-link'
    rogue.symlink_to(target / hotspot)
    run(False)
    rogue.unlink()
    rogue = target / 'unexpected-file'
    rogue.write_text('keep')
    run(False)
    assert rogue.read_text() == 'keep'
    rogue.unlink()
    # Failed state replacement rolls the entire tree and state back.
    failbin = root / 'failbin'
    failbin.mkdir()
    (failbin / 'mv').write_text('''#!/bin/bash
for last; do :; done
if [[ "$last" == "$AQ_TEST_BLOCK_STATE" ]]; then exit 1; fi
exec /bin/mv "$@"
''')
    (failbin / 'mv').chmod(0o755)
    env['PATH'] = str(failbin) + os.pathsep + env['PATH']
    env['AQ_TEST_BLOCK_STATE'] = str(state)
    (app / 'GNCHotspotMedium.m').write_text('updated')
    run(False)
    verify_current()
    assert state.read_bytes() == saved
    env['PATH'] = os.environ['PATH']
    del env['AQ_TEST_BLOCK_STATE']
    run()
    assert (target / hotspot).read_text() == 'updated'
    # A base manifest change marks the prepared tree stale; the saved manifest
    # distinguishes an unmodified earlier build from a modified one.
    def regen_base(path, extra):
        (baseline / path).write_bytes((baseline / path).read_bytes() + extra)
        new_manifest = tree_manifest(baseline)
        (vendor / 'source-files.sha256').write_text(new_manifest)
        bake(new_manifest)
    # Stale and unmodified: rebuilt, then a no-op verify.
    regen_base('other/file', b' base-changed')
    r = run()
    assert 'changed; rebuilding' in r.stdout
    assert (target / 'other/file').read_bytes() == (baseline / 'other/file').read_bytes()
    assert (target / hotspot).read_text() == 'updated'
    assert len(state.read_text().splitlines()) == len(current)
    assert saved_files.exists() and saved_links.exists()
    assert not list(output.glob('.nearby-app.*'))
    r = run()
    assert 'Verified pinned Nearby app source' in r.stdout
    # Stale but user-modified: still fails without touching tree or state.
    regen_base('other/file', b' base-changed-2')
    edit = target / manager
    before = edit.read_bytes()
    state_before = state.read_bytes()
    edit.write_bytes(before + b' user edit')
    run(False)
    assert edit.read_bytes() == before + b' user edit'
    assert state.read_bytes() == state_before
    assert not (output / '.nearby-app.lock').exists()
    # Backfill: an up-to-date tree recreates missing saved manifests.
    edit.write_bytes(before)
    run()
    assert (target / hotspot).read_text() == 'updated'
    saved_files.unlink()
    saved_links.unlink()
    r = run()
    assert 'Verified pinned Nearby app source' in r.stdout
    assert saved_files.exists() and saved_links.exists()
    # Stale with no saved manifests: fails, tree and state untouched.
    saved_files.unlink()
    saved_links.unlink()
    regen_base('other/file', b' base-changed-3')
    old_other = (target / 'other/file').read_bytes()
    state_before = state.read_bytes()
    run(False)
    assert (target / 'other/file').read_bytes() == old_other
    assert state.read_bytes() == state_before
print('SDK migration, integrity and rollback: PASS')
