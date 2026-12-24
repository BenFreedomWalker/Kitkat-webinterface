#!/usr/bin/env python3
"""ADB screen capture bridge for Android 4.4. Run on the connected PC."""
import subprocess
import time
import urllib.request

DEVICE_PORT = 27183
DEVICE_URL = "http://127.0.0.1:%d/frame" % DEVICE_PORT
ADB = "adb"

def main():
    subprocess.check_call([ADB, "forward", "tcp:%d" % DEVICE_PORT, "tcp:%d" % DEVICE_PORT])
    print("Streaming device screen to", DEVICE_URL, "(Ctrl+C to stop)")
    while True:
        try:
            frame = subprocess.check_output([ADB, "exec-out", "screencap", "-p"])
            req = urllib.request.Request(DEVICE_URL, data=frame, headers={"Content-Type": "image/png"}, method="POST")
            urllib.request.urlopen(req, timeout=5).read()
        except KeyboardInterrupt:
            break
        except Exception as exc:
            print("capture:", exc)
            time.sleep(1)

if __name__ == "__main__":
    main()
