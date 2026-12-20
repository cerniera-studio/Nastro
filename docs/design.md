# Nastro: design note

Ferguson Consultancy Designs, 25 Oct 2026. Tested against Bellezza Necessaria (claude/bellezza-necessaria.md).

## Verdict

Bellezza Necessaria keeps the motion; the material pivots to retro. The doctrine's three principles describe how things move, and a cassette is a machine whose movement is all physics, so they fit it better than either Fold app. Its materials (smoked green-black, champagne, Alfa red, Italiana) do not: on a Walkman they would be ornament that answers to no force, which fails the charter's own test. The skin is the WM-EX610 in light blue (Mechack's own, 2001) and the tapes are the shells from his photos.

## The fold is the door

Mechack's idea, 25 Oct. The Fold's hinge is on the left, so the cover screen sits on the panel that swings open like a book cover: exactly a Walkman door.

| State | Screen | What it is |
|---|---|---|
| Folded | Cover | The face: tape behind smoked acrylic, readout, round keys, printed switches |
| Unfolding | Main | The face swings open on the crease (750 ms, ease in-out), shading as it turns |
| Unfolded | Main, right half | The open compartment: tape at full colour on its spindles, head, pinch roller, capstan |
| Unfolded | Main, left half | The inside of the door, hinge knuckles at the crease: the shelf |
| Folding | Cover | The door has shut: a heavy click and a small settle |

**Departure, on purpose (25 Oct; reversed 13 Nov):** opening a real Walkman stops the tape. At first it played on with the door open, so unfolding to browse wouldn't cut the music. On 13 Nov Mechack called that illogical, and the door now stops the tape (see the seventh review).

## Principle by principle

**Membrane.** The tape is a literal membrane between two reels. Pack radii follow equal areas, and each reel turns at tape speed over its own radius, so the nearly empty hub spins fastest. Taking a tape off the shelf makes the tapes in its column lean into the gap, nearest most, and spring back.

**Concentrato.** Above about 4× speed the deck starts to empty, and by about 22× it is bare: the readout's time and title, the printed legends, the cassette's small print and the shelf fall away. The reels, the moving tape and the counter stay.

**Giulietta, with one refusal.** The transport keys never hide. Walkman keys were round and spaced to be found blind in a pocket; hiding them adds friction. Instead the printed words under the window are the switches (Auto reverse, Mega Bass, Hold), and they brighten as the finger nears.

## From the real machine

- 4.76 cm/s; fast wind 30× with motor spin-up (τ 0.28 s); play starts almost at once (τ 0.06 s)
- The counter counts take-up reel turns, geared 2:1
- Music sensor: ▶▶ or ◀◀ during play winds to the next gap or the start of the track
- Blank skip: the unrecorded end of a side winds past before auto reverse
- Each album goes on the shortest tape that holds it, split at the track nearest half way
- Every tape keeps its own position and side
- Tactile dot on ▶; amber LED beside it while playing
- Winding by hand: a reel turned under a finger pulls tape by angle × that reel's radius

## Whimsy that passes the test

- Spinning a reel with a finger, the pencil trick, made a gesture. The physics justifies it.
- Swiping the tape over to side B.
- The empty case left on the shelf, showing its card, while its tape is in the deck.

## Left out

Makers' logos and wordmarks on the shells, Sony's name and the Walkman mark, and Deck-Man's tape-tangling joke (friction dressed as fun).

## First recording, 25 Oct: the shelf at scale

Mechack's library made 808 tapes, most of them singles. A shelf you cannot get through is friction, so:

- **Singles tapes.** An artist's singles (one or two tracks each) share one tape labelled Singles, the way songs were taped off the radio. A lone single keeps its own tape.
- **The index (Giulietta).** A–Z sits hidden in the door's trim on the hinge side. Touching the edge wakes it; sliding jumps to each letter with a tick, and the letter is written large across the shelf while held. It blends back 1.2 s after release.
- **Fixes.** The heading scrolls with the tapes instead of sliding under them; the hinge knuckles, which read as scrollbars, became a single moulded groove; the play LED moved into the key strip.

## Second review, 25 Oct: two states, two identities

Mechack's verdict on the folded screen: it looked low effort, and the app was "neither here nor there". Folded showed a tape through a window, unfolded showed the same tape in a compartment. He offered two directions: make the whole app a cassette, or make the face a real player and save the tape for the unfolded screen.

**Chosen: the player outside, the tape inside.** A cassette alone has no controls, so play keys on a tape would be ornament no force put there, and the fold-as-door idea would be lost.

- **Folded: the player.** A lid brushed the other way from the body, with a seam; a slim chrome-ringed lens showing only the two hubs turning; a recessed reflective readout with the title as a marquee; four keys in a recessed channel moving as one membrane (the pressed key sinks, its neighbours tilt towards it); a knurled volume wheel standing proud of the right edge, driving the phone's media volume; a Hold slide that shows orange when locked; an operation lamp; "OPEN" with an arrow to the hinge; a battery door with the settings behind it.
- **Unfolded: the tape.** The compartment takes all of the right half except a slim readout and the keys.
- **Finishes.** Light blue and grey (the WM-EX610's own), graphite, rosso. Type etched through the dark finishes shows bright metal, as real etching does.
- **Sounds.** Synthesised from the mechanism's parts because recordings could not be used (tools/synth_sounds.py): key strike, mechanism drop, latch and pinch roller make the play key's ka-chunk; the door pops on its spring; the tape slides, drops on its spindles and the door shuts with a thunk and a catch; the motor's whirr follows the reels; optional tape hiss. Awaiting Mechack's ear.
- **Settings** behind the battery door (and on the shelf's heading when unfolded): finish, sounds, hiss, fast wind (real 30× or quick 60×), auto reverse, Mega Bass, Concentrato, door swing, singles tapes, shelf order (artist, album, newest), haptics.

## Third review, 25 Oct: the remote's readout, round keys, no false labels

- **Readout made like the WM-EX610 remote's**, from Mechack's photo of it: warm grey reflective glass (sampled and corrected against the white cloth in the photo) sunk under its glass in a black and silver surround; upright 14-segment characters with square-ended strokes reading PLAY F, FF F, REW R, STOP, OPEN or HOLD, where F/R is the tape's direction; each segment casts a faint shadow on the reflector behind it; no ghost segments; icons for the tape, auto reverse, Mega Bass and battery; the track title steps along the bottom row like a real LCD marquee.
- **Round keys.** The pills were not good enough. The EX610's keys were round and spaced for blind use (verified), and the charter already calls the circle "the perfect graphic shape" through the Audi TT's round aluminium parts, so the original and the mandate agree: spun aluminium discs with a polished chamfer, each in its own well, play the largest.
- **The Alfa bead ring around play** replaces the separate OPR lamp: lit while the tape runs, a bright head travelling at the take-up reel's speed and in its direction, unlit beads holding an ember.
- **Removed: "▲ OPEN"** (Mechack circled it). It pointed the wrong way and opened nothing; the door opens by unfolding. **Removed: the tactile dot on play**, by the same logic: a bump you cannot feel on glass is ornament.
- **Convex, sunken keys** (Mechack, 25 Oct): domed caps, folded and unfolded alike since they are the same keys on the same body, sunk into the body as on the WM-EX610. Each sits in a deep round hole: the upper lip in shadow and shading the top of the cap, the lower lip catching the light, the wall dark above and lit below. A sunken key throws no shadow outwards, only a tight contact shadow on the floor, and less light reaches the dome. A latched key (play while the tape runs) sits lower and dimmer.
- **The tape faces the hinge** (Mechack, 25 Oct): in portable players the heads sit by the door's hinge and the tape goes in open edge first towards them, so it drops onto the heads as the door closes (general knowledge, not confirmed for the EX610 specifically). The crease is the hinge, so the tape's open edge, the head, pinch roller and capstan now face the crease when unfolded, and the label runs down the far side. The lens on the folded face shows the tape the same way round.

## Fourth review, 25 Oct: Visconti

Mechack: the light blue, though his own Walkman's colour, lacked sleekness; apply Visconti green and make it slick.

- **Visconti is the default finish**, using the green the Fold apps already use (an approximation of Alfa Romeo's Verde Visconti; Alfa publishes no value), so the portfolio stays one family.
- **Brushed, not lacquered** (Mechack, 25 Oct; a clear-coat lacquer version came first and was replaced). The green is anodised metal brushed like the rest of the player: the body horizontally and the lid vertically, so the lid reads as its own panel. Brushed metal stretches its highlight into a soft streak across the grooves, a vertical streak on the body and a horizontal one on the lid, and that streak is the one highlight; the round shoulder highlight used on the other finishes is dropped.
- **Champagne** (the mandate's #D9BB86) for the engraving, the keys' satin aluminium, the Hold slide and a fine coachline round the lid's seam, as on an Alfa.
- The inside of the door turns dark green to match. Light blue, grey, graphite and rosso remain in settings.

## Sounds, 25 Oct: the traditional cassette sound

Mechack: placing the cassette did not sound like the traditional cassette sound. The first version was built round a low 104 Hz thump, which reads as a drum. A cassette is a hollow plastic box with two loose reels, so it was rebuilt from that: the shell drops into the holder with a hollow tap (resonances 0.9 to 4.7 kHz), its reels shift and rattle, the door shuts with a sharp plastic clack and only a small body knock (260 and 410 Hz), the catch clicks twice, and the reels settle. About 90% of its energy now sits between 500 Hz and 4 kHz; 6% lies below 300 Hz. Folding the phone and closing the settings now play a door-shut-only sound, since no tape is being placed.

## Sounds, second generation (25 Oct)

Still "way off" (Mechack), and he played reference recordings of a real cassette mechanism (buttons, play, motor off, unlatching, rewind and stop) to show it. The first set used modal synthesis, tuned resonances ringing at fixed pitches, which reads as synthetic. Measured over 42 click onsets in the reference, a real click is broadband and barely rings: its power peaks around 315-400 Hz with a separate knock near 63 Hz and rolls off towards 16 kHz; it falls 20 dB in a median 15 ms; a typical event carries a large share of its energy below 200 Hz; actions come as clusters, a main click then smaller settling clicks; the rewind motor is a high whine near 1,465 Hz over a hum near 312 Hz, not the 220 Hz drone used before.

Every sound was rebuilt from noise shaped to that measured spectrum, with the measured decay and a low knock, in clusters per action, and checked against the reference: decay 15.0 ms against 15.4, spectrum within a few dB per third-octave band. Only statistics were taken from the reference recordings (licensed Soundsnap effects); no audio from them is used.

## Full bleed, 27 Oct

Mechack: both screens would look better if the shell and the compartment used the whole screen. Agreed: a player drawn as a rounded object floating on a black ground reads as a picture of a Walkman, not the Walkman.

- **Folded:** the brushed body is the cover screen, edge to edge, with no outer radius and no drop shadow. The display's own rounded corners do the work the body's corners did. The lid runs taller to fill the length. The volume wheel sits on the screen's right edge, as on the real body.
- **Unfolded:** the right half is the compartment's metal to the screen's edges; the left half is the inside of the door to the edges, meeting at the crease. The shelf scrolls inside that panel.
- **System bars** are transparent and the metal runs under them; the readout, keys and tapes keep clear of the status and navigation bars.
- **Known trade-off:** on the light finishes (blue, grey) the white status icons sit on pale metal. Visconti, graphite and rosso are unaffected.

## Fifth review, 11 Nov: every orientation, a deck with depth, mixtapes

Mechack, from four screenshots: the player was cut off on the cover screen turned on its side; the open deck looked flat, a "paper copy" round a tape he loves; and he wanted mixtapes.

**Orientation.**
- *Cover screen on its side.* There was only an upright face, so turned sideways it was laid out to the screen's length and everything below the lens fell off the foot. It now has its own layout: the lid and lens on the left with the tape lying flat behind the glass, and a column on the right holding the readout, the keys and the switches (Hold, Mega Bass, Auto rev, the battery door). The volume wheel stays on the right edge.
- *Open phone on its side.* The whole upright frame was turned a quarter onto the screen, so the type and the tape lay on their sides. Now the crease runs across: the deck takes the top half, tape lying flat with its label up and its open edge down at the hinge, readout and keys in a column on the right; the inside of the door, with the shelf, takes the bottom half. The door swings down on the crease when unfolding.
- *Squat windows* (a split screen) shrink the upright face to fit rather than lose its foot.
- The shelf takes as many columns as fit at a comfortable size: two on a half screen, four across the open phone on its side.

**Depth in the open deck.** A real compartment is a hole in a machine, and the deck now draws it that way:
- a raised lip of the lid's metal round the hole, chamfered down into it, held by four screws;
- four walls falling to the floor: dark where they face away from the light (top, left), lit where they face it (bottom, right);
- a pressed-steel floor with moulding grain, the chassis plate with its rib, lightening slots, spindle bosses, locating posts and screws; the lip's shadow falling into the hole; darkness gathering in its corners;
- the cassette standing on its spindles with a deeper shadow;
- the readout's housing standing on the body with a shadow, and the keys sunk into their own raised plate, screwed at each end;
- the body's light falling off towards its edges, and a machined edge where the door's hinge meets it.
The compartment keeps the shell and the heads clear of its walls, so the tape is about 13% smaller than before in the upright half; previously its label edge ran over the compartment's edge.

**Mixtapes.** Songs of your choosing, in your order, on one tape under a name you write:
- the first tape on the shelf is a blank in a clear shell labelled "+ new mixtape"; picking it opens the mixtape sheet;
- the label is written on in biro (Caveat), and any of the nine shells can be chosen, drawn as the real shell with your name on it;
- songs are found by title, artist or album and added in order; on the tape they can be moved up or down or taken off;
- the tape fills as you go: a bar for each side shows every song as a length of tape and what is left blank. It goes onto the shortest tape that holds it, C60, C90 or C120, split at the song nearest half way, the same rule as every album;
- mixtapes sit at the head of the shelf, newest first, ahead of the A–Z index. Its J-card in the shelf, while the tape is in the deck, is the label's colour with the name written along it;
- hold a mixtape on the shelf to write on it again or throw it away (two taps). Rewriting the tape in the deck starts it from the top of side A; throwing it away loads the next tape;
- the readout shows each song as "title - artist", since a mixtape mixes artists; the notification splits them back out;
- saved as song ids, so a song that leaves the phone is simply skipped.

## Sixth review, 11–13 Nov: the hi-fi, tried and dropped

Unfolded became a home hi-fi stack for a day (option A of two mockups, from Mechack's Denon D-F10, Teac W-1200 and Pioneer Elite references), with a hinge-driven deck door. Seen on the phone, a Walkman outside and a hi-fi inside were two machines with no story between them, and tape playing on with the doors open had no logic. Both commits were reverted; the mixtapes, crash report and orientation work stay. Mockups and the two whole-app pairs remain on the design canvas "Nastro unfolded: the hi-fi".

## Seventh review, 13 Nov: back to the Walkman, the phone as the Walkman

Mechack: back to option 1, the Walkman on both screens. What he wants is the open screen not to look flat. From his two Deck-Man recordings (iPhone Duo): the app looks lifelike because of its scale, so the phone itself seems to have become a Walkman, and the hinge reads as real hardware. Use the full chassis, follow the mandate, and keep the continuity, logic and detail of the original Walkman version.

**The door's logic (his choice of three):** unfolding opens the door, so the tape stops where it is, its play key popping up. With the door open you can turn the tape over, wind it by hand, or choose another, which drops in; folding shuts the door and plays. The keys and transport do nothing with the door open; play pressed from the notification is remembered for when it shuts. The shelf's heading says "fold shut to play" while a tape waits. A door left open for more than 30 minutes shuts without playing.

**The face is the door.** Its readout, keys and switches are on its outside, so with it open they have swung away: the body half is all compartment, the tape at the largest size that fits and never bigger than a real one (read from the screen's own pixels per millimetre), and at its foot the battery bay, one AA lying between its coil spring and plate, matching the face's 1.5V AA battery door (that the WM-EX610 itself took one AA is general knowledge, not confirmed).

**The fold is the hinge.** Two chrome knuckles on their pin sit on the crease, each with a leaf screwed to the door and one to the body.

**The inside of the door** is the back of the face: the face's own brushed metal runs round the rim, a moulded panel steps down inside it with a chamfer and the rim's shadow, screwed through the outer rim, with the moulded groove on the hinge side where the index lives. The shelf is kept on it.

Phone on its side: the same, the body above the crease with the battery bay beside the tape, the door below, the knuckles across.

## Eighth review, 13–14 Nov: life size, light in the hand, the AA, the mechanism, carrying a tape

Mechack, from the first build on his Fold: the finish is loved but reads a little flat, the player meeting the phone's bezel artificially, with little emotion; the tape too small, with dead space round it (it should look life-size, on both screens); the battery has no purpose; more mechanism, and its relationship to the tape; and dragging a tape from the shelf into the deck would be more analogue. The repo moved to cerniera-studio/Nastro.

**Life size.** The tape is drawn at its real size, read from the screen's own pixels per millimetre, wherever it fits. Open, the compartment is cut to it as a real Walkman's is: 1.6 mm clear round the shell, the head assembly's 7.5 mm along its open edge, then the AA bay, the pair centred in the body. Folded, the controls give up a little height so the lid grows, and the hubs show behind the lens at their real 42.5 mm apart where the screen allows.

**Light in the hand.** Anodised metal is never still in the hand. The phone's gravity sensor moves the light: the brushing's streak, the lid's sheen, the lens's glare and the cassette's glazing slide as the phone tilts. Only the change counts; the rest position follows the hand over a few seconds, so however it is held the light sits upper left until it moves. Round the whole screen, following the glass's own corner radius, the metal now turns down under the bezel: a soft shade at the edge and a thin machined chamfer just inside it, lit on the side the light comes from. The phone's frame reads as the Walkman's edge, not a frame round a picture.

**The AA is the way in.** Folded, the settings are behind the battery door; open, they are under the battery itself: tap the AA and it springs up on its coil, its shadow spreading, and the settings open. SETTINGS has gone from the shelf.

**The mechanism**, drawn now in the shell's own millimetres so each part meets the tape where a real one does: the head's face in the head opening pressing the tape into the pad; the capstan up through the shell's capstan hole behind the tape; the pinch roller on a pressed arm, swung on a pivot screw and pulled by its spring, coming in through its notch to press the tape against the capstan; the head plate screwed down on its slots, the head on its azimuth screw with tape-guide forks either side, its amber flex running away. Inside the shell the tape's path is drawn as the real one runs: from each pack to the guide roller in its corner, round it, and along the open edge (seen through clear shells).

**Carrying a tape.** Open, hold a tape on the shelf, or upright slide it sideways off the shelf towards the deck, and it comes away in your fingers; it grows to life size and turns to lie as the compartment holds it as it nears the hole; let go over the hole and it falls onto the spindles. Let go elsewhere and it goes back to its place. A tap still loads it; holding a mixtape and letting go unmoved still opens it to write on.

## Ninth review, 24 Nov: lost and restored, a bigger tape, the cover turns with the phone

The eighth review had stayed on its branch (life-size) and never reached main, so builds after the new signing key went out without it. It was merged back in.

**A bigger tape.** Mechack: there is room to spare; make the tape bigger. Upright, the half screen's width is all that limits it, and the lips, clearances, head strip and margins took about a fifth of that width. Now the hole runs across the body's whole width, its lip showing only above and below and running on under the hinge and the bezel at the sides. The head assembly is packed under the shell's foot as a real deck's is, within 4.4 mm of it (head plate, head, pinch roller, its arm and spring), and the clearance is cut to a real deck's. The tape is about 15% larger, close to its real size.

**One size, the real one.** The tape had been matched in pixels across the two screens on the belief that they share one density. They don't seem to: the open phone's 1880 px span a screen about 136 mm wide, roughly 350 ppi, against the cover's roughly 420 (estimates from the screenshots and the phone's published size, not measured). Equal pixels made the open tape the physically smaller one. Each screen now draws the tape as near its real size as it has room for, so the size the two share is the real one.

**The cover on its side turns with the phone** (Mechack, from the iPhone Duo's Duoman). A Walkman doesn't rearrange itself when turned: the face stays as it is on the hardware, readout at the camera end, and the whole of it turns with the phone. Touches are turned back to match, and the light stays fixed to the face.

## Tenth review, 24 Nov: controls that adapt

Mechack: Nastro is a fusion of the 90s and 00s with something forward-looking, so the controls should be dynamic and adaptive. The body keeps its hardware logic; the controls answer to how the phone is held, what the deck is doing and the room. From six ideas he chose four (thumb-following keys and keys rising to the finger were left out).

**On its side, the controls turn upright.** Folded and turned, the face stays fixed to the hardware, but each key's symbol swivels to stand upright, then the keys glide along their channel so the column reads rewind, play, stop, fast forward from the top. The readout turns with them: its rows fade into a stacked readout across the strip (icons, what the deck is doing, direction and counter, then the title rising a line at a time like a ticker board).

**Keys that answer to what's going on.** Hold sinks the keys flush and dims them, a lock you can see. A tape waiting, stopped, makes play glow faintly, breathing. With auto reverse on, its legend and lamp wake in a side's last 20 seconds of music.

**The tabletop deck.** Open, on its side and stood half open (read from the hinge's angle sensor, between about 30° and 145°), the phone is a deck: the compartment stands in the upper half, the lower half lies flat as a front panel with the readout and switches across the top and a full-width bank of keys below. A deck's compartment is shut behind its window, so the door reads as shut: the tape plays and the keys work. Laid flat, the door is open again and the tape stops, as unfolding does. The shelf is not reachable in tabletop; lay it flat to change tapes.

**Readout on its side, second version** (Mechack, from a recording: the stacked readout was clumsy, its title broken into five-letter lines). Only what is read at a glance turns upright, in a block at the strip's top end: a pictogram of what the deck is doing (▶ ■ ▶▶ ◀◀, a lock for Hold, eject for Open) with the tape's direction beside it, and a large counter. The title runs along the strip in one line, as the NASTRO wordmark and the legends do, read like a spine, divided from the block by a fine rule.

**Low light, second version** (Mechack: the symbols were hard to make out in low light). The glow had turned the symbols amber on the cream caps, which barely differ in tone. Now the caps dim with the room, as they would with its light gone, and the symbols are lit from behind in warm white within an amber halo: light on a dark key. A waiting tape rings play's cap with a breathing light rather than tinting its symbol, which had the same problem in daylight.

**Keys lit by the room.** The light sensor, smoothed over about a second: below about 40 lux the keys' symbols are backlit with a warm glow, like a car's dashboard at night, fully by 4 lux; from about 1,500 lux (daylight) to 15,000 (sun) their engraving reads deeper.

## Eleventh review, 27 Nov: no readout, a window onto the whole tape, the J-card

Mechack: the readout repeats what the now-playing notification already says. Take it off and give the cassette the room, at the size it has when the phone is open, and show what's playing in the tape window.

**The readout has gone from the face.** It was the WM-EX610's remote, not its body, and the body had a window onto the tape. What it carried is shown elsewhere: playing by the lit bead ring and the latched play key; the side by the large A or B on the tape's own label; winding by the reels. The counter goes with it, since as far as known the EX610's body had none (general knowledge, not confirmed) and the packs on the reels show how far through the side you are. The tabletop deck's front panel keeps its readout, as a deck's front panel has one.

**A window onto the whole cassette.** The lid now runs from the top of the face to the keys. The slim lens over the hubs is now a window with rounded corners showing the whole face of the shell (56 by 92 mm where it fits, the label included), at the tape's real size, the same size and position as in the open compartment. Where the lid is shorter, the window shows less of the shell's ends first, keeping clear of AUTO REVERSE above and the wordmark below.

**The J-card, on touch.** Hold the window still and the J-card slides up over the glass inside the window: its spine in the album's colour, written with the album (or the mixtape's name) and the cover in the corner, then SIDE A or B and that side's tracks written in biro, a pencil tick by the one playing. A long side scrolls so the playing track is in view. Let go and it slides away. Turned on its side, the face still turns with the phone but the card turns to stand upright, as the keys' symbols do. A finger that moves instead winds the reel it is on (which now starts once the finger moves about 8 dp rather than at the first touch, so a held finger doesn't stop the tape) or turns the tape over. Folded only: open, the tape is in your hand's reach and the card stays in its case.

## Twelfth review, 28 Nov: the cover's tape is the reference

Mechack, from two recordings: the window onto the whole shell was far too big, and the tapes on the two screens still didn't line up. The cover's tape should be as big as physically possible, and the open compartment's tape should follow it.

**Why they didn't line up.** The cover drew the tape at life size from the cover's reported density, while the open half, barely wider than a cassette, drew it as big as its width allowed: two different sizes. The position was carried across in pixels between screens of different densities.

**Now.** The cover's tape is as big as its lid holds, the whole shell inside the lid. Its size and how far down the screen it sits are kept as shares of the screen's height (assuming the cover and inner screens are about the same height on the phone: general knowledge, not measured), and the open compartment takes both, its drive ends shortening to make room. The open half also records the most it has room for, so the cover never draws a tape the open phone can't match. Across the phone the two can't both be at their largest and on the same line unless the screens are the same width, so each is centred in its own width.

**The window** is a pill over the reels and their packs again (34 by 80 mm of the shell), as on the WM-10. Holding it brings the J-card up over the whole lid, since the pill is too narrow to read a card in.

Concepts for the cover face pushed to the mandate's edges are on the design canvas "Nastro: pushing the mandate": Batteria, Fanale, Catenaria, Nastro libero and Colonna.

## Thirteenth review, 28 Nov: Fanale

Mechack chose Fanale from the five concepts in the studio ("Nastro studio: pushing the mandate"). The Alfa rear lamp, a ring of beads with a beaded bar running inboard, becomes the counter the readout took with it.

- **The bar.** A dark lamp housing runs up the lid's hinge edge (the left, folded). Its beads are the side, bottom to top: lit beads are what has played, one bright head where the tape is now (glowing more while the tape moves, and more again in a dark room), unlit beads holding an ember.
- **The gaps.** A bead is left out wherever a track starts, so the music sensor's gaps can be seen; beads past the end of the music, the blank tail, are dark.
- **Ring and bar, one lamp.** A fine beaded line runs from the bar's foot under rewind into the ring round play, lit while the tape plays. Turned on its side, it follows play as the keys glide into their reversed order.
- **Nothing written under the window** (Mechack, 28 Nov). A first build engraved SIDE A · TRACK 3 OF 7 there; an engraving is permanent, so words that change with the tape had no logic, and the bar and its gaps already say it.

## Fourteenth review, 30 Nov: clear, smoked and opaque

Mechack, from a recording of the open deck and the shelf: clear, smoked and opaque shells need a clearer distinction. Every see-through shell was painted over a near-black backing with its colour on top, so the clear M1 tape and the smoked ones were the same dark grey slab. Each shell now has a material:

- **Clear** (clear, yellow): water-white with a faint cool cast and no backing, so the deck floor or the shelf shows through. The plastic is read the way real clear plastic is: by its moulding catching the light (the wall's thickness round the edge, the rings round the hub openings, the screw bosses, the window's frame between the hubs, the posts the guide rollers stand on) and a crisp glint. The clear shell's small print is light, as it now lies on a dark floor.
- **Smoked** (oval, stripe, index, darkI): a coloured filter, from light grey smoke (oval) through blue-grey and violet to near-black (darkI, the Sony HF of the photos). The hubs sit behind the tint and show bare only through their openings; the moulding shows faintly; the reflection is strongest, as smoked plastic acts as a dark mirror.
- **Opaque** (ferric, silver, chrome): unchanged, the tape seen only through the window.

Shadows weaken with how much light the plastic passes. Main 4e9c675, Build APK 75.

## Fifteenth review, 3 Dec: a longer tape, the phone's battery, touch keys, a sliding Hold

Mechack, from screenshots of both screens and Gemini's view that the open tape is 20 to 25% smaller than a real one (an estimate from a photo, not a measurement).

**A longer tape.** A cassette can't be stretched in length alone without distorting it, so its scale is one number. On the cover it was the lid that held it back, and the window stopped at 80 mm with the wordmark's band below. Now the window runs the shell's whole length, nearly the lid's. AUTO REVERSE and NASTRO stand in the column beside it and read up the face, as the print on the tape's own edge does. Only the window shows the shell, so it is the shell's length the lid limits, not its width: its sides pass behind the lid either side of the window. The size now goes between the screens in real millimetres, from each screen's reported density (trusted only near its density bucket), and never exceeds a real cassette. Where a phone doesn't report density believably, it falls back to a share of the screen's height. Open and upright, the half screen's width is now the only limit.

**The phone's battery is Nastro's.** A printed label can't change, so the open AA carries an e-paper panel. It shows a battery icon's five segments, the charge, and the play time left, or CHARGING. The play time comes from a drain rate learned while tapes play on battery the whole way between two charge steps, kept between sessions. Until enough steps have been learned, a starting rate of 6% an hour stands in (an estimate), and the time always reads as approximate (≈). Folded, the battery door has five charge beads in the bead ring's light. Charging, the next bead breathes; nearly flat, the last one does.

**Touch keys.** Mega Bass and Auto Rev gave no sign they could be touched. They are touch keys now, as a 00s player's were: a pad of smoked glass flush in a polished ring, the legend lit from behind, a light bar that glows while the function is on, and a tick under the finger. They still wake as the finger nears, and Auto Rev's bar pulses in a side's last 20 seconds.

**Hold slides.** The knob follows the finger along its slot, with a tick at the detent. Let go past half way and it latches; short of it, it springs back. A tap only nudges it a little way and back, to show it slides. The orange is painted on the slot's floor and shows as the knob uncovers it.

## Sixteenth review, 4 Dec: lamps at Fanale's ends, a battery meter, a tester, the print put right

Mechack, from a screenshot of the cover on its side. The glass touch keys looked out of place beside the keys and behaved inconsistently (Auto Rev's went black, Mega Bass's didn't). The charge beads and the e-paper panel felt lazy, without the detail found elsewhere. Something about the battery didn't look right. NASTRO was upside down, and AUTO REVERSE printed on the lid repeated the Auto Rev key. He chose the first of two layouts (the other put the side's progress into play's ring) and the first of three battery ideas.

**Lamps at Fanale's ends.** Mega Bass and Auto Rev are lamps at the two ends of Fanale's housing, as an Alfa rear cluster carries its indicators at the ends of its light. The bead bar is shortened between them, and the side still runs bottom to top. Each lamp is a smoked lens moulded with fine optic ribs, its legend on the reflector behind, reading down the bar. Off, the legend holds an ember, as the unlit beads do. On, it lights warm white through the ribs. A nearing finger brightens it, and Auto Rev pulses in a side's last seconds. One function draws both, so they always behave alike. The glass pads remain only where the face has no Fanale (split windows and the tabletop panel).

**The print.** AUTO REVERSE has gone from the lid. NASTRO reads down the face, as a book's spine does, so it is the right way up with the phone on its side.

**What didn't look right: the print itself.** The tape's and the cell's print is set in millimetres, 2 to 4 units high, on a canvas scaled up many times. Laid out at that size, thin glyphs collapsed and spacing broke: "1.2V" printed as "12V", "POSITION" as "POSITDN", "WINDOW" as "WNDOW". The font was complete. Small text is now laid out at a proper size and scaled down.

**The battery meter.** The folded battery door carries a meter, as portables' battery checks did: a cream scale from E to F with a red zone, behind its own glass. Its needle is a moving coil on a spring, a little under-damped, so it swings to the phone's charge and settles, and it leans as the phone tilts. In a dark room the face is lit from behind. A CHG lamp in the pivot's shroud breathes while charging.

**The tester.** The open AA carries a battery tester, as 90s cells did: two gold dots marked PRESS beside a black thermochromic strip scaled REPLACE, GOOD, FULL. Press the dots (or the strip) and it warms, filling from red through yellow to green up to the charge. Above it, "BATTERY TESTER" gives way to the play time left, rising out of heat-revealed ink (or CHARGING and the charge). Let go, and three seconds later it cools away. The rest of the cell still springs up to open the settings.

## Seventeenth review, 4 Dec (later): the wordmark at the top, clearer lamps, a light-pipe gauge

Mechack, from a recording of the cover upright.

- **The wordmark at the top.** The face balances better with NASTRO at the top of the column beside the window, opposite the keys, still reading down.
- **Clearer lamps.** The legends on Fanale's lamps were too small, and in ember on dark glass Auto Rev's all but vanished. The lamps are longer, the legends set larger, and off they are printed in warm white on the lens, so both read plainly lit or unlit. Lit, the lens glows warm white with the legend dark on it, as before.
- **A light-pipe gauge.** The needle meter was interesting but didn't belong on the face: a cream instrument stuck on brushed metal. The charge is now shown in the face's own language. A fine slot is machined across the battery door, as Hold's slot is, with a light pipe in it lit to the phone's charge: the bead bar's amber, its bright head where the charge stands, the rest holding an ember. E and F are engraved at its ends. Charging, light runs along the pipe to the head; nearly flat (15% or less), it turns red. The open AA keeps its tester.

## Eighteenth review, 4 Dec (late): lamps that can be seen, a lamp gauge, the window follows the lid

Mechack, from a screenshot of the cover upright in Visconti.

- **Why Auto Rev was hard to see: a fault, not the design.** Fanale's lamps drew their glass, glow and highlight as gradients with whatever opacity the paint held from the last thing drawn. Mega Bass, drawn after the housing, came out at full strength. Auto Rev, drawn after the beads, came out nearly clear, a dark lens with dark lettering. The glass pads before them had the same fault ("Auto Rev goes black, Mega Bass doesn't"). Every gradient there is now drawn at full strength.
- **Lit like the keys.** Off, the legends are lit as the transport keys' symbols are: crisp cream by day, deeper in sunlight, lit from behind after dark in the keys' warm-white core and amber halo. On, the whole lens glows warm white with the legend dark on it. The lamps are a little shorter.
- **No trail.** The beaded line from the bar's foot to play's ring cut across rewind's well. It has gone: the bar ends at its Auto Rev lamp, and play keeps its own ring.
- **The lid and the window.** The lid reaches closer to the player's top edge and to the keys. The window is now a rectangle with corners following the lid's bezel instead of a pill, and a little wider (44 mm across against 34), so window and lid read as one shape. The wordmark's column is narrower, so NASTRO is set a little smaller.
- **A lamp gauge.** The battery gauge is a lamp of Fanale's make laid across the door: a ribbed smoked lens in a black housing, lit from E towards F to the phone's charge. Its colour follows thresholds, as a dashboard's warnings do: above half the lamps' warm white, from half to a fifth amber, below a fifth red. The unlit length holds an ember. Charging, light runs along it, and after dark the lit length glows into the door.

## Nineteenth review, 4 Dec (evening): a polished chamfer, a framed window

Mechack, with photographs of the HTC 10 (2016) and its wide diamond-cut chamfer circled: the window shorter and narrower, and the lid given a thicker, chamfered edge, so the player reads wider.

- **The chamfer.** A wide bevel is cut round the lid's brushed face and polished bright, as the HTC 10's diamond-cut edge is: polished against brushed, as the mandate's Audi TT details are. It is lit from the upper left, so its top and hinge sides shine and the far sides fall darker. The light follows the hand as the phone tilts, and a glint runs along its top. Where it meets the face, a crisp bright cut line, with the face's edge a shade darker just inside.
- **A framed window.** The window is shorter (80 mm) and narrower (38 mm), so brushed metal frames it above and below, and its corners follow the face's inside the chamfer. The tape keeps its size, which the open screen's width sets; the window shows its middle, and the shell's ends pass behind the lid, as on the WM-EX610's body.
- Fanale sits inside the chamfer. NASTRO goes across the brushed band above the window, centred on it, as a maker's name sits above a screen (Mechack's choice of the two places offered; the other was the column beside the window). Upright it reads as a mark should; on its side it turns with the face, as all the face's print does.

## Twentieth review, 4 Dec (night): the metal pulled taut, the shelf in a tray

Mechack, from screenshots of both screens and a recording of the shelf, with photographs of the Alfa Romeo Giulia Quadrifoglio and a coupé rendering. Open, the tape fills its cradle to the edges and the body looks muscular, the metal seemingly pulled over it as a well-cut suit shows an athlete's build. He wants the cover's exterior to carry the same width. The window should be sleeker, as the player looked a tad bulky. The bead bar should be shorter and aligned, with its lamps, to the window. On the open screen the tapes scrolled past the chassis, like a fault, and the shelf should match the compartment and the battery bay in length.

- **The metal pulled taut.** The window shows only the tape's middle, so the metal shows the rest. The whole shell, at its real size, swells the lid from beneath. Its outline is raised in the brushed face, lit along the shoulders that face the light and shadowed along the others, with a crisp line where the metal turns over each edge, bright on the lit side and dark on the other. Its sides run out to the lid's edges, as the shell meets its cradle's lips when open. The light follows the hand.
- **Sleeker.** The lid runs nearer the sides. The chamfer is thinner and quieter, and the window slimmer (34 mm across, 80 mm long). NASTRO sits on the swelling above the window.
- **Fanale to the window.** The bead bar is cut to the window's length: Mega Bass level with the window's top, Auto Rev with its foot, the beads between.
- **The shelf in a tray.** The shelf is a tray sunk into the door, running from the compartment's top lip to the battery bay's foot, so the two halves line up. The tapes scroll inside it, no longer past the chassis or under the status bar.

## Twenty-first review, 5 Dec: one lid

Mechack, with the cover in all five finishes: the main controls looked separate from the tape, almost an MP3 player's pad under a display. Despite the progress, the face lacked the cohesion Alfa Romeo and Bauhaus designs can't be accused of lacking. He asked whether lengthening the lid so the keys sit inside it would help.

- **One lid.** The lid runs on round the key row, so the window, Fanale and the four keys sit inside one polished outline, as one line runs through an Alfa from nose to tail. The key row's edges line up with Fanale's outer edge and its mirror on the other side. Hold and the battery door stay on the body below, as hardware switches.
- **The swelling removed.** The "pulled taut" swelling of the twentieth review didn't work: with the shell wider than the lid, only its top and bottom edges showed, faint lines across the lid that read as stray seams in every finish. The single lid does more for width and solidity.
- **The chamfer tinted to the finish.** On the light finishes (silver, blue) the near-white polish read heavy, so the lighter the metal, the less it is lifted towards white, and the cut line is softer there. Graphite, Visconti and rosso keep their bright edge.
- **One radius family.** The battery door's corners take the window's radius.

## Twenty-second review, 5 Dec: a slot onto the reels, Ocra

Mechack, with a screenshot marking a narrower window and photographs of Alfa Romeo's ochre on the Giulia and Stelvio.

- **A slot onto the reels.** The window narrows to the reels' width, 24 mm across (it was 34), still 80 mm long: a slim slot onto the hubs. The lid reads wider round it.
- **Ocra.** A sixth finish, Alfa Romeo's ochre (Ocra GT Junior), chosen for its richness: deep brushed ochre-gold with the brushing's streak, and dark keys with light symbols, as the ochre cars wear black wheels against it. The values are approximate; Alfa publishes none.
- **Clearer words.** The finish row named only Visconti and the WM-EX610, whichever finish was chosen. It now names the finish chosen and says what it is, changing as a swatch is tapped.

## Twenty-third review, 5 Dec (later): one gap, a window cut like the lid

Mechack, circling the face's foot on build 101 as untidy, and asking for a window as sleek as design integrity allows. He reminded us that Bauhaus and Gaudí are integral to cerniera-studio, alongside Alfa Romeo's fluidity, with photographs of Alfa's recent concepts and their slim light signatures cut into the body.

- **One gap.** The foot of the face had no rhythm: the window ran almost into play's bead ring, the keys sat tight on the lid's edge, and the lid's edge sat on Hold and the battery door. The face is now laid out to one gap, as a Bauhaus grid is. The same space separates the window from the keys, the keys from the lid's foot, and the lid from the switches below. The window's foot is fixed by that gap, and the wordmark takes the band above the window.
- **A window cut like the lid.** The window narrows to the hubs (22 mm across) and is cut through the lid with the lid's own polished bevel, tinted to the finish and lit as the chamfer is. Window and lid share one edge: one fluid line, as Alfa cuts its light signatures into the body. Its corners stay in the lid's radius family.

## Twenty-fourth review, 5 Dec (evening): a black body, a smoked slot, a raised name

Mechack, from the Kenwood CP-D7, the WM-F102 and the WM-J501:

- **Black edges.** The face's body is satin black, the brushed lid set into it in an even frame, as the WM-F102's black edges hold its brushed panels. On the Fold the black runs on into the black round the cover screen, so the player's edge and the phone's are one. Hold and the battery door sit on the black, their print light.
- **One smoked window.** The window narrows to a 13 mm slot over the spindles, in smoked glass, and Fanale's bar comes up into the same pane: its beads and the Mega Bass and Auto Rev lamps lit behind the glass's black print on the hinge side. Tape and light read as one window, as on the Kenwood. The tape keeps its size.
- **The name on a raised bar.** NASTRO is embossed into a bar of the lid's metal standing proud of it, its edge and shadow moving with the tilt, as WALKMAN stands on the WM-J501's lid.
- **No status bar.** Nastro hides it while in front; a swipe down from the top shows it for a moment.

## Twenty-fifth review, 5 Dec (night): jet black, a stamped bridge, the keys under the window

Mechack, with a mockup and the WM-J501 again:

- **Jet black.** The body is pure black, as deep as the black round the Fold's own screen, so the two can't be told apart. The lid runs to within a thin, even frame of it on every side, behind the camera too.
- **The bridge.** NASTRO stands big and bold on a stamped metal bridge rising out of the lid: its shadow on the lid, a side wall showing its depth, a polished rim, the name stamped in bright metal.
- **The order down the face.** The bridge, the darker smoked window with its lights, the keys right under it, and Hold and the battery door at the foot, on the lid, where the keys were.

## Twenty-sixth review, 5 Dec (late): the cover laid out for landscape; the bridge pressed from the lid

- **Landscape.** On its side the cover no longer shows the upright face turned (the Duoman idea of 24 Nov). It is laid out for the wide screen: the bridge above the window, the window with its lights along its foot, the keys right underneath and as long as the window, and Hold and the battery door in a column at the right, where the keys stood. Upright is unchanged.
- **The bridge.** Not a badge laid on the lid but the lid's own metal pressed up, as the WM-J501's: the same brushed top face, a darker front face for its depth, a crisp lit crease, its shadow on the lid, nearly the lid's width. NASTRO is stamped big and bold in bright metal with fine stamping lines.

## Twenty-seventh review, 6 Dec: one face; the bridge along the lid's edge

Mechack: a Walkman does not rearrange itself when you turn it. On its side the cover is again the upright face turned, as on 24 Nov; the separate landscape layout of 5 Dec is gone.

The bridge, as on the WM-J501 and not a plaque: the lid's own metal pressed up along its edge and running straight off it, a rounded shoulder facing the window, the ends sweeping down into the lid, its shadow on the lid. It runs down the right edge, opposite the hinge, where the tape would go in (the tape's open edge faces the hinge and its heads); turned on its side, it runs along the top. NASTRO is stamped into it in Jost at a heavy weight, big and widely spaced as WALKMAN is, bright metal with the stamping's fine slanted lines.

## Twenty-eighth review, 6 Dec: three bands

Mechack's markup: the face is three bands side by side along its length. The keys on the hinge side, the window centred on the lid both ways (so it sits over the tape as the tape sits on the open screen), and the bridge along the right edge, centred on the window and longer than it, its swept ends running past the window's. On its side, turning with the phone: the bridge across the top, the window, the keys along the bottom, rewind to fast forward left to right; Hold and the battery door at the end. One gap between every part; NASTRO spaced out over half the bridge's length, as WALKMAN is.

## Twenty-ninth review, 6 Dec (evening): the family's name, a machined wheel, the compartment under the lid

- **NASTRO in Italiana**, the studio's naming face, as every cerniera-studio app's name is set (Mechack, after Luxman's lettering). Stamped, it is given a little body. Nudged towards the bridge's upper end.
- **The bridge is even end for end**: one end's shading was lighter, which made it look fuller.
- **The window** narrows to an 11 mm slot and its smoke darkens.
- **The volume wheel** is machined: a satin champagne-aluminium drum, diamond-knurled, rolling with the volume, polished bevels, a glint that moves with the tilt, a black slot where it leaves the body.
- **Open, the compartment's rim rises to where the cover's lid begins**, so unfolding shows the hole the lid covered, edge for edge; the floor above the tape shows the motor. The shelf's tray rises with it, so the empty panel above the shelf is gone, and the tapes slide under the tray's lips instead of being cut off.

## Thirtieth review, 8 Dec: measured, not eyed

Mechack, from two marked-up screenshots: design integrity; the name looked skewed, the bridge possibly off centre and uneven, the wheel overlapping the bridge, the battery door out of balance with Hold, the lower hinge over the battery bay, and the playing tape's place on the shelf an afterthought. Every claim was measured on his screenshot before anything changed.

- **The bridge was centred and even**: on the cover on its side the lid's centre is 1259.5 px, the window's 1259.5, the bridge's ~1261, and its two swept ends mirror each other to within 1–2 px. Left as it is.
- **The name was not**: its letters' centre was 1203 px, 57 px left, from the 6 Dec nudge towards the bridge's upper end. It is centred now by the ink of the letters, not the text's box (letter spacing leaves air after the O). On the emulator it went from 46 px off to under 1 px.
- **The wheel** is shorter (0.29 of the face's width, from 0.36) and slimmer, starts where the lid's corner straightens, and stops a full gap short of the bridge.
- **The window is a slit**: the slot over the spindles is 7.5 mm (from 11), still showing each hub's teeth turning. The band it stands in keeps the old pane's width, so the keys, the bridge and the tape's size don't move.
- **Hold and the battery door are twins**: two doors of one make, the same depth, on one centre line; the battery door lined up with the window, Hold's with the keys; Hold's slot and the gauge the same height at the same place; HOLD and 1.2V NI-MH on one line. The whole door takes the finger for Hold.
- **The hinges hang on the tape**: they were at a fifth and four fifths of the screen, which put the lower one across the battery bay's lip. Now a pair centred on the tape, level with the shell's end screws (46 mm out), inside the compartment's rim.
- **The motor is on the spindles' line**: it sat 4 mm off it.
- **The tape's own case on the shelf**: in place of a bare card in a dashed outline, the empty clear box, tray side up, holding the same J-card the cover's window slides up (spine in the album's colour, the name and both sides' tracks in biro, the playing one ticked), with the tray's rails and its two hub posts, at the tape's own hub spacing, holding nothing, and the box's hinge knuckles.

## Thirty-first review, 11 Dec: turned with the phone, one bezel, a lined shelf, tapes put back, the engine room

Mechack, from a recording of the open screen turned, a screenshot of each screen marked up, and photographs of clear-shelled cassette players with their copper drive wheels showing.

- **On its side, open, the Walkman turns with the phone.** Turned, it re-laid itself out (deck across the top, shelf below) and looked terrible. A Walkman doesn't rearrange itself when you turn it, as the cover already knows: it is the upright Walkman turned, the crease drawn where the phone's own crease is. Only the tabletop deck, stood half open, is still laid out across the screen.
- **One bezel.** The cover's black frame and polished lid carried onto both halves of the open screen: each half jet black, its brushed lid set in within an even frame (1 mm), the polished chamfer round it (0.6 mm). The compartment, the battery bay and the shelf's tray are cut through the lids with the lid's own polished bevel, as the cover's window is, in place of raised plates screwed on. The holes moved in from under the bezel, so the tape is drawn about 8% smaller across the width; the cover follows, so the two screens still match.
- **The battery clear of the hinge.** The hinge is its knuckles alone, in the black between the two lids' frames; their leaves had lain over the battery bay's edge and the lids.
- **The shelf, lined.** As a watchmaker lines a case: the tray cut into the door's lid, lined in charcoal suede, matt with a fine nap, each tape resting in a pocket pressed into it. The heading is set in the studio's Italiana in champagne, the count in tracked capitals beneath a hairline. The dashed outline round the blank tape is gone; it has a pocket like the rest.
- **Tapes go back.** Open, hold the tape in the compartment still for a moment and it comes out in your fingers (a reel is now caught when the finger moves, not at the first touch, so a held finger can lift the tape). Set it down anywhere but the hole and it goes back to its place on the shelf, into its case, where it is left; let go over the hole and it drops back on its spindles. The deck then stands empty: the bare brass reel tables with their splined spindles and the capstan's pin, here and through the cover's window. Keys do nothing until a tape goes in; an empty deck is remembered.
- **The engine room.** The strip above the tape is the drive, each part doing a job: the motor's pulley drives a spun-copper idler by a flat belt, and a second belt runs on from the idler under the chassis to the capstan's flywheel; across the spindles' line, the auto reverse solenoid, its coil wound in copper, its plunger on a return spring, pulled in while a side turns over; at the edge, the motor board, green with gold traces, its parts and a blue trim pot that sets the speed, the motor's wires landing on its pads.

## Thirty-second review, 12 Dec 2026: one clean bezel, and the mockup's detail

Mechack, from his Fold: the open screen's bezel overlapped its frame here and there, one side clean and another not. Then a mockup of a deck, for its level of detail in the cassette area and the battery: not a new panel, its craft carried into what Nastro already has.

- **The frame is the edge.** The 14 Nov turn-down (a shade and a lit chamfer round the whole glass) was still drawn over the black frame, laying a grey line and a shade across it, lit on one side and dark on the other. It now shows only where metal runs to the glass (the tabletop deck, and the cover's shelf as it slides in).
- **The tray mirrors the compartment.** The shelf's tray had kept its old lip under the new cut's, so its bevel ran over the lid's chamfer to the frame at top and foot, with tighter corners. It is now the compartment and battery bay reflected in the crease, edge for edge and corner for corner.
- **Knuckles in the black.** Sized to the gap between the two lids (two frames) and clipped to it, shadows included; they had lain over both chamfers.
- **Holes filled to their corners** (the floor's rounded corners had left the bevel's tint showing in small triangles), and the cover's lit seam line now runs round the open lids too.
- **The tape packs:** satin oxide, finely grooved layer on layer, with the two opposed sheens of a turned disc standing still in the light as the pack turns, the outer turn catching a bright edge.
- **The hubs:** moulded, a raised flange lit on the light's side, a groove down to a ribbed web, the bore sunk in shadow, each drive tooth lit by where it faces as it turns.
- **The shell's screws** domed turned steel, sunk in their bosses, the cross cut with a lit edge.
- **The head** stands on a pressed bracket with ears, screwed down one side and on its azimuth screw the other; polished can, chamfered shoulders, a lapped face where the tape runs. **The pinch arm** is a pressed, tapering plate with rolled edges and a lightening hole. **The guide posts** are flanged, turned collars with polished posts.
- **The cell:** drawn at full strength (it had kept a shadow's opacity and showed a dull olive); a shrink wrap crimped over its shoulders, the label printed under it in a warm white that rounds with the pack, a laminate gloss over everything (a crisp band on the upper shoulder, a reflected one below, a streak sliding with the tilt), nickel caps with their weld dots, a wound coil at the negative and a dimpled plate at the positive. **The tester:** domed gold contacts in pressed rings, a glazed, ten-cell strip set into the label.

## Continuo, 18 Dec 2026: the tape never stops between tracks, and a call holds it

Mechack's words: "Continuo. unbroken; the bass line that never stops. Tracks run into each other as they do on tape, with no hole where the player changes over, and a phone call holds the tape instead of stopping it: when the call ends, the music carries on."

On for everyone, with no setting and no new permission.

- **Tracks run into each other.** Each track's player used to be made only once the last had finished: 1.8 s of hole on the emulator. Android's own answer (`setNextMediaPlayer`) was built and recorded first, and still left 337 ms of silence, because it starts the second player only when the first has run dry. So Nastro now decodes the music itself into one unbroken stream (`TapePath.kt`): the last sample of one track is followed by the first of the next. The next file is opened about twelve seconds ahead, and a second of sound is kept in hand.
- **Padding cut.** MP3 and AAC encoders add a little silence at both ends of a file. It is taken off by the file's own figures, or, where a file carries none, as up to 60 ms of true silence. Silence recorded on the album stays, and nothing is cross-faded.
- **Mixtapes too.** A song recorded at another rate is fitted to the stream (a windowed sinc; errors measured at -77 dB or lower in test tones), so it runs on like the rest.
- **The reels don't stumble.** The tape's place is tied to the track being heard, on a clock eased between the sound system's reports.
- **The end of a side is still the end of a side.** The blank winds past and auto reverse turns the tape, as it would.
- **A call holds the tape.** Play stays latched, breathing as it does for a waiting tape; the reels stand still; the bead ring and Fanale's head rest; the head stays in the cassette and the pinch roller lifts off the capstan, as a deck's pause does; the tabletop readout says PAUSE. The notification says held, and keeps the service alive so the tape can carry on with the screen off.
- **When the call ends** it carries on from the same place by itself. Press stop during the call and it stays stopped. Open the phone during a call and the door stops the tape, as ever; shut it and it plays, or waits for the call to end.
- **App calls** may take the sound for good rather than lend it, so the call itself is watched too (the phone's audio mode, which needs no permission). A car or headset that sends "pause" as the call comes in no longer turns the hold into a stop.
- **Anything else that borrows the sound for a moment** (a spoken direction, the assistant) holds it the same way. Another music or video player starting stops the tape, as before, about a second later. Pulling the headphones out still stops it.
- **Tested** on the emulator every build (tools/windows.sh, check 4): what the phone plays is recorded and the silence at the join measured (tools/hole.py), MP3 into MP3 and MP3 at 44.1 kHz into AAC at 48; then three calls ring, are answered and end. First passing run, build 140: 0 ms at both joins, and the tape carried on 3 to 4 s after each call was ended.
- **Not measured:** battery. Android may play a MediaPlayer's MP3 on the phone's low-power sound chip with the screen off; a stream decoded by the app uses the processor instead.

## Nero, 20 Dec 2026: pure black, one with the phone

Mechack's words: "I've attached mockups created with chatgpt and gemini respectively. I want you to try something new and create a pure black finish, a finish which would blend seamlessly with the black bar around the screen of the Samsung Galaxy z fold 8 ultra."

The mockups: one in glossy piano black with steel keys, one in brushed black with champagne keys. Both draw a line all round the player, so both still show where the phone stops and the player starts.

- **Black with the pixels off.** Only #000000 turns an OLED's pixels off, as dark as the bezel. So Nero's metal has no colour, no grain and no fall-off of light. It is seen only by what it reflects.
- **One reflection.** A single soft window of light with one crisp edge lies across the face, as on black lacquer, and slides with the tilt. It dies to nothing inside the panel, so no light ever reaches the rim.
- **No outline.** Held still, the lid's edge isn't drawn. Tilted, its polished black chamfer catches the light at the corner facing the lamp, then lets it go as the hand settles.
- **The bridge** is a lit shoulder rising out of the black and running off into it at the phone's edge.
- **Steel, not champagne.** Keys and Hold in turned steel, the wheel in black chrome, NASTRO in its bright metal. The lamps' amber is the only colour on the face.
- **Open,** both halves' frames go the same way; the compartment, battery bay and tray keep a fine polished cut, lit on the far side; the shelf is lined in black suede.
- **Measured** (tools/black.py, every build): the pixels in the screen's outer rim that aren't exactly #000000. It must be none, the volume wheel apart.
- **Settings:** the Finish row's swatches now sit beneath its words, as seven were too wide to sit beside them on the cover.
- **Not seen on the Fold yet:** how the black meets the real bezel in daylight, where the glass reflects and the bezel may not match it, and whether the moving reflection smears, as dark greys can on OLED.
