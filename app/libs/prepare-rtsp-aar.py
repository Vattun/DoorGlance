#!/usr/bin/env python3
"""Strip only the original Opus reader from Media3 1.8.0 for our source replacement."""
import io
import sys
import zipfile
from pathlib import Path
src, dest = map(Path, sys.argv[1:3])
target = "androidx/media3/exoplayer/rtsp/reader/RtpOpusReader.class"
with zipfile.ZipFile(src) as original:
    data = io.BytesIO()
    removed = 0
    with zipfile.ZipFile(io.BytesIO(original.read("classes.jar"))) as classes:
        with zipfile.ZipFile(data, "w", zipfile.ZIP_DEFLATED) as patched_classes:
            for info in classes.infolist():
                if info.filename == target:
                    removed += 1
                else:
                    patched_classes.writestr(info, classes.read(info))
    assert removed == 1, "Expected exactly one RtpOpusReader in the original 1.8.0 AAR"
    with zipfile.ZipFile(dest, "w", zipfile.ZIP_DEFLATED) as patched_aar:
        for info in original.infolist():
            patched_aar.writestr(info, data.getvalue() if info.filename == "classes.jar" else original.read(info))
with zipfile.ZipFile(dest) as patched:
    assert patched.testzip() is None
