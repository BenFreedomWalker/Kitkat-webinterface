#!/usr/bin/env python3
"""ADB screen capture bridge for Android 4.4. Run on the connected PC."""
import subprocess
import time
import urllib.request

DEVICE_URL = "http://127.0.0.1:27183/frame"
ADB = "adb"

def capture():
    return subprocess.check_output([ADB, "exec-out", "screencap", "-p"])

def main():
    print("Streaming device screen to", DEVICE_URL, "(Ctrl+C to stop)")
    while True:
        try:
            frame = capture()
            req = urllib.request.Request(DEVICE_URL, data=frame, headers={"Content-Type": "image/png"}, method="POST")
            urllib.request.urlopen(req, timeout=5).read()
        except KeyboardInterrupt:
            break
        except Exception as exc:
            print("capture:", exc)
            time.sleep(1)

if __name__ == "__main__":
    main()
