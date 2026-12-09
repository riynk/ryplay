#!/usr/bin/env bash
set -euo pipefail

mkdir -p artifacts

# Create a small local PCM WAV file for a real MediaStore/Media3 playback test.
# This file exists only in the ephemeral emulator and is never bundled in RYPLAY.
python3 - <<'PY'
import math
import struct
import wave

sample_rate = 22050
duration_seconds = 35
with wave.open("/tmp/RYPLAY Visual QA Track.wav", "wb") as audio:
    audio.setnchannels(1)
    audio.setsampwidth(2)
    audio.setframerate(sample_rate)
    frames = bytearray()
    for index in range(sample_rate * duration_seconds):
        sample = int(5000 * math.sin(2 * math.pi * 440 * index / sample_rate))
        frames.extend(struct.pack("<h", sample))
    audio.writeframes(frames)
PY

adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell pm grant app.riynk.ryplay android.permission.READ_MEDIA_AUDIO
adb shell mkdir -p /sdcard/Music
adb push "/tmp/RYPLAY Visual QA Track.wav" "/sdcard/Music/RYPLAY Visual QA Track.wav"
adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE \
  -d file:///sdcard/Music/RYPLAY%20Visual%20QA%20Track.wav
# MediaScanner broadcasts are asynchronous; wait until MediaStore exposes the row.
# Capture the complete metadata, not just the filename: the app's repository
# currently filters out rows whose duration is zero.
FOUND=0
MEDIA_ROWS=""
for attempt in $(seq 1 20); do
  MEDIA_ROWS="$(adb shell content query --uri content://media/external/audio/media \
    --projection _id:_display_name:title:artist:album:is_music:duration:relative_path 2>&1 || true)"
  if printf '%s' "$MEDIA_ROWS" | grep -Fq "RYPLAY Visual QA Track"; then
    FOUND=1
    break
  fi
  sleep 2
done
echo "MediaStore audio rows (diagnostic):"
printf '%s\n' "$MEDIA_ROWS"
echo "READ_MEDIA_AUDIO permission for RYPLAY:"
adb shell pm check-permission android.permission.READ_MEDIA_AUDIO app.riynk.ryplay || true
if [ "$FOUND" -ne 1 ]; then
  echo "MediaStore did not index the QA audio file."
  exit 1
fi

adb shell am start -n app.riynk.ryplay/.MainActivity
sleep 10
adb shell screencap -p /sdcard/ryplay-library.png
adb pull /sdcard/ryplay-library.png artifacts/library.png
test -s artifacts/library.png

# Select the test track using its visible accessibility node.
adb shell uiautomator dump /sdcard/window.xml >/dev/null
adb pull /sdcard/window.xml artifacts/library-window.xml
python3 - <<'PY'
import re
import xml.etree.ElementTree as ET
from pathlib import Path

root = ET.parse("artifacts/library-window.xml").getroot()
candidates = []
for node in root.iter("node"):
    title = node.attrib.get("text", "") or node.attrib.get("content-desc", "")
    if "RYPLAY Visual QA Track" not in title:
        continue
    match = re.fullmatch(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", node.attrib.get("bounds", ""))
    if match:
        x1, y1, x2, y2 = map(int, match.groups())
        candidates.append(((x1 + x2) // 2, (y1 + y2) // 2))

if not candidates:
    print("Library accessibility tree:")
    for node in root.iter("node"):
        label = node.attrib.get("text", "") or node.attrib.get("content-desc", "")
        if label:
            print(label)
    raise SystemExit("MediaStore indexed the file, but RYPLAY did not expose the QA track in its Library list.")

x, y = min(candidates, key=lambda point: point[1])
Path("artifacts/library-tap.txt").write_text(f"tap={x},{y}\n")
print(f"Starting test track at {x},{y}")
PY

read -r X Y < <(sed 's/^tap=//; s/,/ /' artifacts/library-tap.txt)
adb shell input tap "$X" "$Y"
sleep 3

# Capture the Library with the active Mini Player visible.
adb shell screencap -p /sdcard/ryplay-library-mini-player.png
adb pull /sdcard/ryplay-library-mini-player.png artifacts/library-mini-player.png
test -s artifacts/library-mini-player.png

# Tap the lowest matching title: this is the persistent Mini Player, not the row.
adb shell uiautomator dump /sdcard/window.xml >/dev/null
adb pull /sdcard/window.xml artifacts/mini-player-window.xml
python3 - <<'PY'
import re
import xml.etree.ElementTree as ET
from pathlib import Path

root = ET.parse("artifacts/mini-player-window.xml").getroot()
candidates = []
for node in root.iter("node"):
    title = node.attrib.get("text", "") or node.attrib.get("content-desc", "")
    if "RYPLAY Visual QA Track" not in title:
        continue
    match = re.fullmatch(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", node.attrib.get("bounds", ""))
    if match:
        x1, y1, x2, y2 = map(int, match.groups())
        candidates.append(((x1 + x2) // 2, (y1 + y2) // 2))

if not candidates:
    raise SystemExit("Could not locate the active Mini Player title in the UI hierarchy.")

x, y = max(candidates, key=lambda point: point[1])
Path("artifacts/mini-player-tap.txt").write_text(f"tap={x},{y}\n")
print(f"Opening Mini Player at {x},{y}")
PY

read -r X Y < <(sed 's/^tap=//; s/,/ /' artifacts/mini-player-tap.txt)
adb shell input tap "$X" "$Y"
sleep 5
adb shell screencap -p /sdcard/ryplay-now-playing.png
adb pull /sdcard/ryplay-now-playing.png artifacts/now-playing.png
test -s artifacts/now-playing.png

adb shell wm size > artifacts/device-size.txt
adb shell wm density >> artifacts/device-size.txt
echo "Captured Library, Mini Player, and Now Playing screenshots."
