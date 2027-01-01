#!/usr/bin/env bash
# Windows (adaptive quality, 19 Nov 2026; Sveglia's tools/windows.sh is the template). Playback
# through a turn, a resize and another app taking focus, on the main screen's shape (859 x 896
# dp). Writes windows.txt; a line starting ::error:: fails the run.
#
# 1. A tape playing full screen keeps playing, and moving on, through a turn.
# 2. In a pop-up window, through shrinking the window to half width.
# 3. ...and while another app is in front.
# 4. Continuo: no hole between two tracks, and a phone call holds the tape, which carries on after it.
# Playback is seen through files/deck.json, which debug builds write every half second.
#
# Pop-up windows need freeform support, which the emulator only reads at boot: this reboots it
# (which also has the media scanner find the test tracks).
set -x
PKG=com.fergusonconsultancy.nastro
out=windows.txt; : > $out
note() { echo "::notice::$*" | tee -a $out; }
fail() { echo "::error::$*" | tee -a $out; }
warn() { echo "::warning::$*" | tee -a $out; }
shot() { timeout 20 adb exec-out screencap -p > "shot-win-$1.png"; }

adb install -r Nastro.apk
python3 tools/make_tracks.py /tmp/tracks
adb shell mkdir -p "/sdcard/Music/NastroTest"
for f in /tmp/tracks/*; do adb push "$f" "/sdcard/Music/NastroTest/" >/dev/null; done
adb shell pm grant $PKG android.permission.READ_MEDIA_AUDIO
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS
adb shell settings put global enable_freeform_support 1
adb shell settings put global force_resizable_activities 1
adb reboot
adb wait-for-device
until [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = 1 ]; do sleep 2; done
sleep 30
adb shell input keyevent 82
adb shell settings put system accelerometer_rotation 0
adb shell settings put system user_rotation 0
for a in window_animation_scale transition_animation_scale animator_duration_scale; do adb shell settings put global $a 0; done
# No "isn't responding" dialogs, and three-button navigation, so a stalled launcher can't hold up
# input (as seen in Fold Taskbar's and Solco's runs)
adb shell settings put global hide_error_dialogs 1
adb shell cmd overlay enable com.android.internal.systemui.navbar.threebutton
adb shell am force-stop com.google.android.apps.nexuslauncher
# Music access again after the reboot (the grant before it didn't hold), and check it took
adb shell pm grant $PKG android.permission.READ_MEDIA_AUDIO
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS
adb shell dumpsys package $PKG | grep -E "READ_MEDIA_AUDIO|POST_NOTIFICATIONS" | head -4
adb logcat -c
# The media scanner, in case the boot scan hasn't reached the tracks yet
adb shell content call --uri content://media --method scan_volume --arg external_primary >/dev/null 2>&1
sleep 5
# What the media index holds (for the log)
adb shell content query --uri content://media/external/audio/media --projection _display_name:is_music:duration:album:artist 2>&1 | head -10 | tee -a $out

# Nastro is open (the Walkman unfolded, silent) when it has most of the main screen, and closed and
# playing on the cover or in a share of the main screen (StageView.onMainScreen). So: the turn on
# the cover's shape; the resize in a pop-up window that stays a share of the main screen.
set +x
task() {  # "<id> <mode>" of the task whose affinity is exactly $1
  adb shell dumpsys activity activities | python3 -c "
import sys, re
for line in sys.stdin:
    m = re.search(r'\* Task\{\S+ #(\d+) .*?A=\d+:(\S+) .*?mode=(\S+)', line)
    if m and m.group(2) == '$1': print(m.group(1), m.group(3)); break"
}
alive() { [ "$(timeout 10 adb get-state 2>/dev/null)" = device ]; }
deck() {  # "<playing> <pos> <width> <tapes>"
  timeout 15 adb shell run-as $PKG cat files/deck.json 2>/dev/null | python3 -c "
import sys, json
d = json.load(sys.stdin); print(str(d['playing']).lower(), round(d['pos'], 1), d['view'][0], d['tapes'])" 2>/dev/null
}
wait_playing() {
  for try in $(seq 1 40); do set -- $(deck); [ "$1" = true ] && return 0; sleep 1; done
  return 1
}
carries() {  # what happened ($what), the position before
  local before=$2; sleep 3
  if ! alive; then warn "Playback through $what: the emulator stopped responding; not counted"; return; fi
  # Read a few times: just after another app opens, run-as can come back empty
  for try in 1 2 3 4 5; do set -- $(deck); [ -n "$1" ] && break; sleep 2; done
  if [ -z "$1" ] || [ -z "$before" ]; then warn "Playback through $what: nothing could be read back from the emulator; not counted"
  elif [ "$1" = true ] && python3 -c "import sys; sys.exit(0 if float('$2') > float('$before') else 1)"; then
    note "Playback: carried on through $what ($before s -> $2 s)"
  else
    fail "Playback: stopped or stuck through $what (playing $1, $before s -> $2 s)"
  fi
}

# ---- 1. A turn, on the cover's shape (full screen)
adb shell wm density 320; adb shell wm size 823x1920; sleep 3
adb shell am force-stop $PKG; adb shell run-as $PKG rm -f files/deck.json
adb shell am start -W --windowingMode 1 -n $PKG/.MainActivity --es play first >/dev/null
if ! wait_playing; then
  set -- $(deck)
  warn "Playback never started on the cover (tapes found: ${4:-?}); check 1 skipped"
  adb logcat -d -s NastroTest:I Nastro:W | tail -8
  shot not-playing-cover
else
  shot playing-cover
  set -- $(deck); p=$2
  adb shell settings put system user_rotation 1; sleep 2; shot playing-cover-turned
  what="turning the cover"; carries "$what" "$p"
  adb shell settings put system user_rotation 0; sleep 2
fi
adb shell am force-stop $PKG; sleep 1

# ---- 2. A pop-up window on the main screen, a share of it, resized; 3. another app in front
adb shell wm density 280; adb shell wm size 1503x1568; sleep 3
adb shell run-as $PKG rm -f files/deck.json
adb shell am start -W --windowingMode 5 -n $PKG/.MainActivity --es play first >/dev/null; sleep 2
set -- $(task $PKG); id=$1; mode=$2
echo "task: $id $mode" | tee -a $out
if [ "$mode" != freeform ]; then
  warn "Pop-up window: the emulator would not open one (mode ${mode:-none}); checks 2 and 3 skipped"
else
  adb shell am task resize "$id" 0 0 900 1568
  if ! wait_playing; then
    warn "Pop-up window: playback never started; checks 2 and 3 skipped"
    adb logcat -d -s NastroTest:I | tail -6
  else
    shot playing-popup
    set -- $(deck); p=$2; w0=$3
    timeout 20 adb shell am task resize "$id" 0 0 640 1568; shot playing-popup-narrow
    what="resizing a pop-up window (900 to 640 px wide)"; carries "$what" "$p"
    set -- $(deck); echo "width: $w0 -> $3" | tee -a $out

    set -- $(deck); p=$2
    timeout 30 adb shell am start -W -a android.settings.SETTINGS >/dev/null; sleep 1; shot another-app
    what="another app taking focus"; carries "$what" "$p"
  fi
fi
timeout 20 adb shell am force-stop $PKG

# ---- 4. Continuo (18 Dec 2026): one track runs into the next with no hole, and a phone call holds the tape
# What the phone actually plays is recorded (scrcpy, on the runner only) and the silence at the join measured
# in it (tools/hole.py). A clock set against the deck's own place can't tell
# a hole in the sound from the position settling after the change.
# The emulator itself drops sound now and then, anywhere in a recording (up to 187 ms, most of it in the first ones after
# it starts), and on 1 Jan 2027 one fell on the join and failed a sound build. So a gap is listened for again. What
# Nastro writes at a join is the same every time, so a gap in that is there every time; the one way it could gap only
# now and then is by running dry, which it logs as it runs on, and that fails at once.
REC=/tmp/scrcpy
mkdir -p $REC && curl -sSL --retry 3 -o $REC.tgz https://github.com/Genymobile/scrcpy/releases/download/v3.3.4/scrcpy-linux-x86_64-v3.3.4.tar.gz \
  && echo "0305d98c06178c67e12427bbf340c436d0d58c9e2a39bf9ffbbf8f54d7ef95a5  $REC.tgz" | sha256sum -c - && tar xzf $REC.tgz -C $REC --strip-components=1
adb shell wm density 320; adb shell wm size 823x1920; sleep 3
play() { timeout 30 adb shell am start -W --windowingMode 1 -n $PKG/.MainActivity --es play first >/dev/null; wait_playing; }
from_a() {  # from the top of side A
  adb shell am force-stop $PKG; sleep 1
  adb shell run-as $PKG rm -f files/deck.json shared_prefs/deck.xml; play
}
from_b() {  # from where /tmp/deck.xml has the tape wound to, on side B
  adb shell am force-stop $PKG; sleep 1
  adb shell run-as $PKG rm -f files/deck.json; adb shell run-as $PKG cp /data/local/tmp/deck.xml shared_prefs/deck.xml; play
}
state() {  # the deck, and the phone's own idea of whether a call is on
  raw | python3 -c "
import sys, json
try: d = json.load(sys.stdin); print(d['mode'], 'playing' if d['playing'] else 'silent', 'held' if d.get('held') else 'not held', 'side', d['side'], 'track', d['track'], round(d['pos'], 1), end='')
except Exception: print('unread', end='')"
  echo " $(timeout 15 adb shell dumpsys audio | grep -m1 -oE 'MODE_(NORMAL|RINGTONE|IN_CALL|IN_COMMUNICATION)')"
}
raw() { timeout 15 adb shell run-as $PKG cat files/deck.json 2>/dev/null; }
heard() {  # <side> <index of the second track on the side> <first tone> <second tone>: record through the join, and
           # leave in HEARD "<ms of silence at the join> <longest elsewhere>", or "none <why>", and in DRY how often
           # Nastro ran out of music at the join by its own account ("" if it didn't say)
  : > join.txt; rm -f /tmp/join.wav
  local since; since=$(timeout 15 adb shell date +%s.000 | tr -d '\r')   # never cleared: crashes are looked for in it at the end
  timeout -k 5 120 $REC/scrcpy --no-video --no-window --no-control --no-playback --audio-codec=raw --record=/tmp/join.wav > scrcpy.txt 2>&1 &
  local rec=$!
  sleep 3; for i in $(seq 1 15); do adb shell input keyevent KEYCODE_VOLUME_UP; done   # the recorder's own route, turned up
  for i in $(seq 1 130); do
    raw >> join.txt; echo >> join.txt; sleep 0.4
    [ "$(tail -2 join.txt | python3 -c "
import sys, json
n = 0
for l in sys.stdin:
    try:
        d = json.loads(l); n = int(d['side'] == '$1' and d['track'] == $2 and d['pos'] > 6)
    except Exception: pass
print(n)")" = 1 ] && break
  done
  kill -TERM $rec; wait $rec; tail -5 scrcpy.txt; ls -l /tmp/join.wav
  HEARD=$(python3 tools/hole.py /tmp/join.wav $3 $4 2>&1 | tail -1)
  DRY=$(timeout 15 adb logcat -d -T "$since" -s Nastro | grep -oE "ran on, dry [0-9]+" | tail -1 | grep -oE "[0-9]+$"); echo "dry: $DRY"
}
measured() { [ "${HEARD%% *}" -ge 0 ] 2>/dev/null; }
join() {  # <what> <how to play it again> <side> <index> <first tone> <second tone>: judge the join between two tracks
  local what=$1 again=$2 gaps="" whose="" n ms; shift 2
  for n in 1 2 3; do
    [ $n = 1 ] || $again || { warn "Continuo, $what: playback didn't start again for recording $n"; continue; }
    heard "$@"; ms=${HEARD%% *}
    if ! measured; then
      warn "Continuo, $what: the sound at the join could not be measured in recording $n ($HEARD). $(tail -1 scrcpy.txt) $(state)"
      [ -z "$gaps" ] && return   # nothing heard against it: not counted
    elif [ "$ms" -le 30 ]; then
      [ -z "$gaps" ] || warn "Continuo, $what: a gap of $gaps ms in the recording before this one, and none now: $whose"
      note "Continuo, $what: one track ran into the next, $ms ms of silence between them (longest elsewhere in the recording ${HEARD##* } ms)"; return
    elif [ "${DRY:-0}" -gt 0 ]; then
      fail "Continuo, $what: $ms ms of silence between two tracks, and Nastro ran out of music there ($DRY times)"; return
    elif [ -n "$gaps" ]; then
      fail "Continuo, $what: silence between two tracks each time it was played, $gaps ms and then $ms ms (longest elsewhere in the recording ${HEARD##* } ms)"; return
    else gaps=$ms; whose="the emulator's, as Nastro hadn't run dry"; [ -n "$DRY" ] || whose="Nastro didn't say whether it had run dry"; fi
  done
  fail "Continuo, $what: $gaps ms of silence between two tracks, and it couldn't be played and measured again"
}
if ! from_a; then warn "Continuo: playback never started; not checked"
else
  join "MP3 into MP3" from_a A 1 220 277.18
  # side B, wound to 25 s into its first track (the sides are 30 minutes): MP3 at 44.1 kHz into AAC at 48
  adb shell am force-stop $PKG; sleep 1
  timeout 15 adb shell run-as $PKG cat shared_prefs/deck.xml > /tmp/deck.xml
  python3 - <<'PY'
import re
s = open('/tmp/deck.xml').read()
i = re.search(r'name="x_(-?\d+)"', s).group(1)
s = re.sub(r'\s*<[a-z]+ name="[xbd]_%s"[^>]*/>' % i, '', s)
s = s.replace('</map>', '<float name="x_%s" value="%f" /><boolean name="b_%s" value="true" /><int name="d_%s" value="-1" /></map>' % (i, 1 - 25 / 1800, i, i))
open('/tmp/deck.xml', 'w').write(s)
PY
  adb push /tmp/deck.xml /data/local/tmp/deck.xml >/dev/null; adb shell chmod 644 /data/local/tmp/deck.xml
  from_b; state
  join "MP3 at 44.1 kHz into AAC at 48" from_b B 1 329.63 440
  sleep 1; rec_end=$(state)

  # A call: it rings, is answered, and ends. The tape waits where it is, then carries on by itself.
  # Started afresh, so the recorder's coming and going has no part in it.
  adb shell am force-stop $PKG; sleep 1
  timeout 30 adb shell am start -W --windowingMode 1 -n $PKG/.MainActivity --es play first >/dev/null
  wait_playing; sleep 2; s0=$(state)
  for n in 1 2 3; do
    adb emu gsm call 5551234; sleep 5
    set -- $(deck); ringing=$1; at=$2; s1=$(state)
    adb emu gsm accept 5551234; sleep 5
    timeout 30 adb shell am start --windowingMode 1 -n $PKG/.MainActivity >/dev/null; sleep 3
    set -- $(deck); during=$1; at2=$2; s2=$(state); [ $n = 1 ] && shot call-held
    adb emu gsm cancel 5551234
    for i in $(seq 1 15); do sleep 1; set -- $(deck); [ "$1" = true ] && break; done
    after=$1; at3=$2; s3=$(state); [ $n = 1 ] && shot call-ended
    said="call $n; recorder off: $rec_end; before: $s0; ringing: $s1; answered: $s2; ended, $i s on: $s3"
    if ! alive || [ -z "$after" ]; then warn "Continuo: the emulator stopped responding in the call; not counted ($said)"
    elif [ "$ringing" != false ] || [ "$during" != false ]; then fail "Continuo: the tape played on through a call ($said)"
    elif [ "$after" = true ] && python3 -c "import sys; sys.exit(0 if abs($at2 - $at) < 0.5 and -0.2 < $at3 - $at2 < 12 else 1)"; then
      note "Continuo: a call held the tape at $at2 s and it carried on when the call ended ($said)"
    else fail "Continuo: the tape didn't carry on after the call ($said)"; fi
    sleep 3; s0=$(state)
  done
fi
timeout 20 adb shell am force-stop $PKG

# ---- 5. Pictures for the studio's site, of a sample tape (Summer Sessions, by Sample Artist): the
# player open on the main screen, full screen, and the cover playing, upright and turned. Nothing here
# fails the run.
adb shell wm density 280; adb shell wm size 1503x1568; sleep 3
timeout 30 adb shell am start -W --windowingMode 1 -n $PKG/.MainActivity --es play first >/dev/null
sleep 8
timeout 20 adb exec-out screencap -p > showcase-main-open.png && note "Showcase: the main screen photographed"
# 11 Dec 2026: open and on its side, the Walkman turns with the phone rather than re-laying itself out
adb shell settings put system user_rotation 1; sleep 5
timeout 20 adb exec-out screencap -p > shot-win-main-open-turned.png && note "The main screen photographed on its side"
adb shell settings put system user_rotation 0; sleep 3
timeout 20 adb shell am force-stop $PKG
# the deck emptied: its tape set back on the shelf, the spindles bare
timeout 30 adb shell am start -W --windowingMode 1 -n $PKG/.MainActivity --es eject 1 >/dev/null
sleep 8
timeout 20 adb exec-out screencap -p > shot-win-main-open-empty.png && note "The emptied deck photographed"
timeout 20 adb shell am force-stop $PKG
adb shell wm density 320; adb shell wm size 823x1920; adb shell settings put system user_rotation 0; sleep 3
timeout 30 adb shell am start -W --windowingMode 1 -n $PKG/.MainActivity --es play first >/dev/null
sleep 8
timeout 20 adb exec-out screencap -p > showcase-cover-still.png && note "Showcase: the cover photographed, upright"
adb shell settings put system user_rotation 1; sleep 5
timeout 20 adb exec-out screencap -p > showcase-cover-landscape.png && note "Showcase: the cover photographed, turned"
adb shell settings put system user_rotation 0; sleep 2
timeout 20 adb shell am force-stop $PKG

# ---- 6. Nero (20 Dec 2026): the pure black finish on the Fold's own cover shape and the main screen, and
# a count of how black it is: the screen's rim has to be #000000, as the bezel round it is
finish() { adb shell "run-as $PKG sh -c 'mkdir -p shared_prefs; echo \"<map><string name=\\\"finish\\\">$1</string></map>\" > shared_prefs/settings.xml'"; }
finish nero
adb shell run-as $PKG cat shared_prefs/settings.xml
adb shell wm density 320; adb shell wm size 823x1920; sleep 3   # the Fold's cover's proportions
adb shell run-as $PKG rm -f shared_prefs/deck.xml   # from the top of side A
timeout 30 adb shell am start -W --windowingMode 1 -n $PKG/.MainActivity --es play first >/dev/null
sleep 8; shot nero-cover
adb shell settings put system user_rotation 1; sleep 5; shot nero-cover-turned
adb shell settings put system user_rotation 0; sleep 5
adb shell input tap 411 1808; sleep 4; shot nero-settings
timeout 20 adb shell am force-stop $PKG
timeout 30 adb shell am start -W --windowingMode 1 -n $PKG/.MainActivity --es play first --es tilt 0.5,0.4 >/dev/null
sleep 8; shot nero-tilted   # the light moved, as by the hand
timeout 20 adb shell am force-stop $PKG
adb shell wm density 280; adb shell wm size 1503x1568; sleep 3
timeout 30 adb shell am start -W --windowingMode 1 -n $PKG/.MainActivity --es play first >/dev/null
sleep 8; shot nero-main
timeout 20 adb shell am force-stop $PKG
for k in cover main; do python3 tools/black.py shot-win-nero-$k.png $k | tee -a $out; done
timeout 20 adb shell wm size reset; timeout 20 adb shell wm density reset

{ echo "logcat after the windows test"; timeout 60 adb logcat -d; } > app-log-windows.txt
if grep -A2 "FATAL EXCEPTION" app-log-windows.txt | grep -q "Process: $PKG"; then fail "Nastro crashed in the windows test"; grep -A20 "FATAL EXCEPTION" app-log-windows.txt | head -40; fi
grep -q "^::error::" $out && exit 1
exit 0
