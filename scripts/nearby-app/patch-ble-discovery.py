#!/usr/bin/env python3
"""Replace only the pinned SDK's discovery callbacks in the app overlay."""
import hashlib
from pathlib import Path
import sys

path = Path(sys.argv[1]) / 'connections/implementation/base_pcp_handler.cc'
source = path.read_text()
start = source.index('void BasePcpHandler::OnEndpointFound(')
end = source.index('Status BasePcpHandler::UpdateAdvertisingOptions(', start)
expected = 'e1b9bbc443f53d356332391b4937832af380d78d236f5d6b2a9b50a46e608af7'
if hashlib.sha256(source[start:end].encode()).hexdigest() != expected:
    raise SystemExit('Unexpected Nearby discovery callbacks; review the app overlay')
callbacks = Path(__file__).with_name('endpoint-discovery.inc').read_text()
includes = '#include <CoreFoundation/CFCharacterSet.h>\n#include <CoreFoundation/CFString.h>\n#include <os/log.h>\n'
path.write_text(includes + source[:start] + callbacks + '\n' + source[end:])
