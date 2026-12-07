"""Builds PhoneRecorder-Magisk.zip: this folder plus the Phone APK as a privileged system app.

Usage: python magisk/build.py path/to/Phone.apk out.zip
"""
import os, sys, zipfile

here = os.path.dirname(os.path.abspath(__file__))
apk, out = sys.argv[1], sys.argv[2]
with zipfile.ZipFile(out, 'w', zipfile.ZIP_DEFLATED) as z:
    for root, _, files in os.walk(here):
        for f in files:
            if f in ('build.py', '.gitattributes'):
                continue
            full = os.path.join(root, f)
            rel = os.path.relpath(full, here).replace(os.sep, '/')
            data = open(full, 'rb').read().replace(b'\r\n', b'\n')
            info = zipfile.ZipInfo(rel)
            info.external_attr = (0o755 if rel.endswith(('update-binary', '.sh')) else 0o644) << 16
            info.compress_type = zipfile.ZIP_DEFLATED
            z.writestr(info, data)
    info = zipfile.ZipInfo('system/priv-app/ShaPhone/ShaPhone.apk')
    info.external_attr = 0o644 << 16
    z.writestr(info, open(apk, 'rb').read(), zipfile.ZIP_STORED)
print('built', out)
