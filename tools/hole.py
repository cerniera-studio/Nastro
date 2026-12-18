"""How much silence lies between two tracks, from a recording of what the phone played (Continuo, 18 Dec 2026).
The test tracks are steady tones, so the join is where one tone gives way to the
other and any hole is the silence there. Prints: <ms of silence at the join> <longest silence elsewhere, ms>,
or "none <why>". Usage: hole.py <recording.wav> <first tone, Hz> <second tone, Hz>"""
import array, math, sys, wave

F1, F2 = float(sys.argv[2]), float(sys.argv[3])
w = wave.open(sys.argv[1], "rb")
rate, ch = w.getframerate(), w.getnchannels()
if w.getsampwidth() != 2: print("none sample-width"); sys.exit()
raw = array.array("h"); data = w.readframes(w.getnframes()); raw.frombytes(data[:len(data) // 2 * 2])
x = raw[0::ch]
if len(x) < rate * 5: print("none too-short"); sys.exit()

top = max(map(abs, x))
if top < 20: print("none silent", f"peak={top}"); sys.exit()

def tone(i, n, f):
    """Strength of frequency f in n samples from i."""
    re = im = 0.0; k = 2 * math.pi * f / rate
    for j in range(0, n, 4):
        s = x[i + j] * (0.5 - 0.5 * math.cos(2 * math.pi * j / n)); re += s * math.cos(k * j); im += s * math.sin(k * j)
    return math.hypot(re, im) * 8 / n

step, win = rate // 10, rate // 10
which = []
for i in range(0, len(x) - win, step):
    a, b = tone(i, win, F1), tone(i, win, F2)
    which.append(1 if a > top * 0.2 and a > 3 * b else 2 if b > top * 0.2 and b > 3 * a else 0)
if 1 not in which or 2 not in which[which.index(1):]: print("none", "no-join", f"{len(x) / rate:.1f}s", f"peak={max(map(abs, x))}", "tones=" + "".join(map(str, which))[::5]); sys.exit()
second = next(i for i in range(len(which) - 4) if which[i:i + 5].count(2) >= 4 and 1 in which[:i])
first = max(i for i in range(second) if which[i] == 1)

# loudness in 5 ms windows, every millisecond
hop, n = rate // 1000, rate // 200
sq = [0]
for s in x: sq.append(sq[-1] + s * s)
rms = [math.sqrt((sq[i + n] - sq[i]) / n) for i in range(0, len(x) - n, hop)]
loud = sorted(r for r in rms if r > top * 0.1); level = loud[len(loud) // 2]
quiet = [r < level * 0.15 for r in rms]
ms = lambda frames: frames * step * 1000 // rate
lo, hi = ms(first) - 200, ms(second) + 400
join = sum(quiet[max(0, lo):hi])
start = quiet.index(False)
longest = run = 0
for i in range(start, ms(second) + 5000):
    if i >= len(quiet): break
    run = run + 1 if quiet[i] and not lo <= i < hi else 0
    longest = max(longest, run)
print(join, longest)
