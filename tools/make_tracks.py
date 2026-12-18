"""Four 45-second test tracks for the emulator (19 Nov 2026), tagged as one album ("Summer Sessions"
by "Sample Artist", 4 Dec 2026: the tape on the studio site's pictures) like a real library, so Nastro makes a tape of them. Four, so each side holds two and
a tape has a join to test (Continuo, 18 Dec 2026). Quiet sine tones, written as
MP3 with ffmpeg where it is installed (it is on GitHub's Ubuntu runners), WAV otherwise.
Usage: make_tracks.py <out dir>"""
import math, os, shutil, struct, subprocess, sys, wave

out = sys.argv[1]
os.makedirs(out, exist_ok=True)
rate = 44100
TITLES = ("Open Road", "Long Light", "Late Swim", "Last Boat")
for n, freq in enumerate((220.0, 277.18, 329.63, 440.0), 1):
    wav = os.path.join(out, f"{n:02d}.wav")
    with wave.open(wav, "wb") as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(rate)
        w.writeframes(b"".join(struct.pack("<h", int(3000 * math.sin(2 * math.pi * freq * i / rate))) for i in range(rate * 45)))
    if shutil.which("ffmpeg"):
        # the last is AAC at 48 kHz, the rest MP3 at 44.1: a side that mixes them must run on just the same
        aac = n == 4
        mp3 = os.path.join(out, f"{n:02d} {TITLES[n - 1]}.{'m4a' if aac else 'mp3'}")
        subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-i", wav, *(("-codec:a", "aac", "-ar", "48000") if aac else ("-codec:a", "libmp3lame")), "-b:a", "128k",
                        "-metadata", f"title={TITLES[n - 1]}", "-metadata", "artist=Sample Artist", "-metadata", "album_artist=Sample Artist",
                        "-metadata", "album=Summer Sessions", "-metadata", f"track={n}", "-metadata", "genre=Sample", mp3], check=True)
        os.remove(wav)
print("\n".join(sorted(os.listdir(out))))
