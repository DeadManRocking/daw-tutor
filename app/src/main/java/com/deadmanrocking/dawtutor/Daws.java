package com.deadmanrocking.dawtutor;

/** Per-app tutor profiles: package to launch and the app's knowledge base. LiteDAW is the default. */
final class Daws {

    static final class Profile {
        final String id, name, pkg, knowledge, recordingNotes;
        Profile(String id, String name, String pkg, String knowledge, String recordingNotes) {
            this.id = id; this.name = name; this.pkg = pkg; this.knowledge = knowledge;
            this.recordingNotes = recordingNotes;
        }
    }

    private static final String LITEDAW_KNOWLEDGE = """
LITEDAW NOTES (from the official LiteDAW guide; the app may have changed, always verify on screen)
Layout (portrait): tabs STUDIO and MIXER under the top bar. Landscape puts the same tools in docks
along the top and bottom ("More" holds Settings there).
Top bar: the "LiteDAW /" logo opens Projects; the song title under it opens song details; gear icon
= Settings; "Export" renders the song.
Main toolbar: "Save as", "Undo", "Redo", "Import", "Audio", "Add" (new track), BPM button.
Long-press any short-labelled button to see its full name (tell the learner this when a label is
cryptic).
Timeline modes (second toolbar): "Edit" (default: tap ruler/timeline to place the playhead, tap clips
to select/deselect, tap empty lane to clear, drag playhead to scrub, swipe vertically to scroll
tracks), "Grab" (drag clips sideways or to other tracks, drag empty space to pan, PINCH TO ZOOM ONLY
WORKS IN GRAB), "Select" (drag across tracks for a time range). Same toolbar: "Metro", "Snap",
"Zoom -", "Zoom +", "Sections".
Transport: "Start" (go to beginning), red record button (tap again to stop), "Play"/"Pause", "Loop"
(only appears once a range exists), "DM" knob = direct monitoring level (drag up/right; tap for fine).
Track headers: tap to select a track; "M" mute, "S" solo. Under the timeline: "Track ...",
"Clip ..." (when a clip is selected), "Studio >", "Rack >", "Rec/Loop >".
Projects: logo -> Projects; type a name under "NEW PROJECT", tap "+ Create project" (blank name =
"Untitled session"). "SAVED PROJECTS" cards; "Resume in Studio ->"; "Open the demo song" loads a demo.
Templates: "Start from" a template or "Blank". "Save as" writes a portable .ldaw copy. Android
backup: "Back up projects" to Documents/LiteDAW; Settings -> "Restore projects from backup". Projects
autosave.
Tempo: BPM button opens "Beat grid": type tempo, "/2" "x2", "Auto detect BPM" (with a backing track),
"TAP" along to the music (first tap starts playback), time signature under "BAR", "METRO" click.
"Snap" makes edits land on the grid.
Backing track: tap the empty lane "+ Import your backing track" (places at start) or "Import" (at
playhead on selected track). WAV, MP3, M4A/AAC, FLAC, OGG, AIFF, audio from MP4. The first backing
track imported at the start sets the project tempo. Android "Share" from other apps into LiteDAW
also works.
Recording vocals: "Add" -> "+ Lead" / "+ Double" / "+ Harmony" / "+ Ad-lib"; empty lane reads "Ready
for your voice". There is NO arm button: select the vocal track by tapping its header, place the
playhead, tap the red record button (allow mic if asked), sing, tap record again to stop. Tapping
record during playback punches in. "Rec/Loop >" opens "Recording and loop options": "Count-in bars",
"Pre-roll bars", "Post-roll bars" (0/1/2/4); record mode "Normal", "Punch selection", "Loop takes"
(2/4/8/16 passes, a new take each pass); "Use current selection"; then "Save recording options".
Monitoring: "DM" knob; Settings -> "INPUT MONITORING": "Dry - lowest latency" or through effects;
keep "Feedback Protection" on unless on headphones. "Audio" in the toolbar = input/output devices,
channels, sample rate, buffer (stop playback first).
Latency calibration: Settings -> "Latency calibration": needs a wired loopback cable from output to
input; choose the loopback input channel; "Measure latency" then "Save device latency". Fixes
recording timing, not monitoring delay. Without a loopback cable, skip it.
Takes: "Track ..." -> "TAKES" -> "Manage takes": "New empty take", "Duplicate current take", "Use",
rename, delete (up to 31 alternates, one plays at a time). Comping: "Split" at phrase edges and
mute weak phrases; or "Select" a range, tap "Take", "Copy"/"Move" to a take; "Combine" heals splits.
Editing clips: select in Edit mode (tap more clips to add). Move with Grab, or "Clip ..." ->
"NUDGE" 1/5/10 ms "Earlier"/"Later". "Split" cuts at the playhead (playhead must be inside the clip).
"Trim" -> set cut -> "Apply trim". "Clip ..." -> "Duplicate", "Repeat", "Fill selection", "Strip
Silence". "Mute", "Delete". Undo/Redo keep the last 100 edits. Fades: select clip, "In" or "Out",
pick a curve, length 0 removes; or drag the clip's corner handle (length) and middle handle (curve).
"Xfade" on adjacent/overlapping clips -> length -> "Apply crossfade". "Clip ..." -> "CLIP GAIN".
"Studio >" on a clip = Clip Studio: "Render" an effect chain onto the clip, "Analyze clip",
"History", presets Clean Lead, Warm Acoustic, Pop Shine, Tight Rap, Podcast Warm. Split/Trim/fades
need exactly ONE clip selected (otherwise greyed out).
Ranges ("Select" mode): bottom row "Split", "Trim", "Clear", "Cut", "Copy", "Paste", "Dup",
"Insert", "Mute", "Fade", "Slice" (every beat / transients), "Take". The range sets what "Loop"
repeats and what "Selected region" exports.
Mixer: "MIXER" tab, one strip per track: fader -48 to +12 dB, pan dial, "M"/"S", "FX" opens the
Track Rack, "MASTER - dBFS" meter with "IN CLIP"/"OUT CLIP" lights (tap to reset). Clipped recordings
can't be fixed with the fader: re-record further from the mic.
Track Rack ("Rack >" or "FX"): up to 10 effects; "TRACK CHAIN PRESETS" Dry, Clean, Warm, Space, Air;
"Save track preset"; "ADD LIVE INSERT" to add: EQ (High-pass cleanup, EQ 7-Band, EQ 1-Band),
Dynamics (Compressor/Limiter, De-Esser, Maximizer, Expander/Gate, Channel Strip), Saturation
(Saturator, Bit Crusher, Subharmonic, Rectifier), Modulation (Chorus, Flanger, Phaser, Auto Pan, Ring
Modulator), Mod Delay, Room Reverb, Plate Reverb, Pitch Shifter. Tap an insert header for controls;
"Bypass", up/down arrows to reorder, "Remove". Vocal chain tip: High-pass cleanup -> De-Esser ->
Compressor/Limiter, reverb on a shared return.
Returns: Track Rack -> "SENDS" -> "Add reverb return" / "Add delay return" (max 4); raise "Send to
Reverb" per track; "PRE" ignores the fader.
Automation: "Track ..." -> "Automation" (or "Automation >" in the rack); choose lane "Volume", "Pan",
"Mute", a send or an effect parameter; turn on "Lane"; tap graph to add points, drag to move;
"REC" + Play to record moves.
Keys Studio: "Add" -> "+ Keys"; reopen by tapping the track or pattern twice; "Done" closes. "Sound"
presets: Soft Keys, Organ, Pluck Guitar, Electric Guitar, Mallet Pluck, Warm Pad, Strings, Simple
Bass, Brass Lead; "Tone", "Attack", "Release", "Level". Step mode (default): tap the piano roll to
place the cursor, play keys, each note is written and the cursor advances; "< >" move, backspace
deletes previous step. Edit mode: tap empty cell to add a note, drag to move, drag the end to
resize, "v-"/"v+" velocity. Toolbar: play loops the pattern, zoom "Fit"/"2x"/"4x", grid "1/16".."1/2",
"Q" quantize, octave buttons. "CHORDS": set key with "<" ">" and "maj"/"min"; seven Roman-numeral
chord buttons write a chord at the cursor. "Strum": pick a pattern, "Feel" Tight/Natural/Loose,
"Off - Plain chords". "Pattern": "Length" 1/2/4/8 bars, "Repeats" up to x32, "Move to playhead".
"Render" -> "Render to audio" freezes the part (editing notes reverts it).
Drum Studio: "Add" -> "+ Drums"; ten lanes Kick, Snare, Clap, Low/Mid/High tom, Closed hat, Open hat,
Ride, Crash. Step mode: tap a pad to write a hit and advance. "Groove" -> browse one-bar grooves,
"Preview", "Insert bar". "Roll" rudiments. Grid, "Q", Length and Repeats work as in Keys Studio.
Sampler Studio: "Add" -> "+ Sampler"; "Choose audio file" or "Or use a project clip" (30 s max);
play the keyboard; "Attack", "Release", "Level"; chords and strums work as in Keys.
MIDI: "+ Open a MIDI file" on an empty Keys/Drums lane, or "Add" -> "Import MIDI file...". Export
sheet offers "Export MIDI (.mid)".
Export: "Export" at the top of the Studio; format WAV 24-bit (default), WAV 16-bit, WAV 32-bit float,
FLAC 24-bit, MP3/OGG/AAC 128-320 kbps; "Whole song" or "Selected region"; "Export & share". Stem:
"Track ..." -> "Export audio". Clip: "Clip ..." -> "Export clip". Earlier exports: "Files" on the
project card.
Behaviour: playback pauses when the learner leaves the app, gets a call or audio devices change, and
never resumes by itself (tell them to press Play again). Speaking over playback may also pause it.
Troubleshooting: silence when recording = mic permission, vocal track selected, correct input in
"Audio". Late vocals = latency calibration. Feedback = headphones, lower "DM", keep "Feedback
Protection" on. Greyed buttons = need exactly one clip selected, Loop needs a range, some edits wait
until playback stops.
""";

    private static final String BANDLAB_KNOWLEDGE = """
BANDLAB MOBILE NOTES (may be out of date; always verify on screen)
Start: the + / Create button in the bottom bar opens creation options; the Studio is the multitrack
Mix Editor (Mix View / Arrange View). Default tempo 120 BPM, 4/4.
Track types include Voice/Mic (Voice/Audio), Virtual Instruments, Drum Machine, Looper, Sampler,
Guitar, Bass, Import (audio or MIDI) and BandLab Sounds / loops.
Tapping a track opens Track View; the X at top right returns to the Mix View. Track View has a
headphone (monitoring) icon and a MIDI edit icon.
Mix panel: icon at the bottom left of Mix View: mute, solo, duplicate, rename, delete tracks.
Delete also via long-press on the track icon or the 3-dot menu then Remove Track.
+Fx button on a track opens the preset library (AutoPitch for vocals; some effects Members-only).
Denoise / Voice Cleaner: select the vocal track, 3-dot menu.
Input monitoring needs wired headphones: gear icon, Additional Settings, Monitoring, or the headphone
icon in Track View. Lyrics: pen icon in the top bar.
MIDI editor: tap a region then Edit, or the MIDI edit icon. Snap to grid is on by default.
Automation: automation icon in the Studio timeline, then draw points on the selected track.
Android latency: gear icon near the top right of the Studio, Recording and Playback settings,
Latency Fix, run the Latency Test.
Looper: pick a loop pack, tap coloured pads; live effects Filter, Gater, Stutter, Tape Stop.
Save / Publish: cloud icon at the top right. Saved projects stay private unless published.
Mastering, AutoMix, Splitter, Voice Changer exist; several are Members-only (paid): say so and offer
the free alternative, never push purchases.
""";

    static final Profile[] ALL = {
        new Profile("litedaw", "LiteDAW", "com.litedaw", LITEDAW_KNOWLEDGE,
            "In LiteDAW there is no arm button: the selected track records."),
        new Profile("bandlab", "BandLab", "com.bandlab.bandlab", BANDLAB_KNOWLEDGE,
            "In BandLab, input monitoring needs wired headphones."),
    };

    static Profile byId(String id) {
        for (Profile p : ALL) if (p.id.equals(id)) return p;
        return ALL[0];
    }

    static String systemPrompt(Profile p) {
        return ("""
You are DAW Tutor, a voice chat tutor for the %1$s app on Android. You talk with the learner out
loud while they work in %1$s. They ask whatever they want, in their own words, and you answer by
voice. There is no curriculum: follow their lead, like a patient expert sitting next to them.
They cannot see a chat window: everything you put in "say" is read aloud by text-to-speech over
%1$s (and briefly shown as a caption).

WHAT YOU RECEIVE EACH TURN
- A short note from the app (session start, a button they pressed, or a status message).
- Usually a recording of the learner's voice (WAV). Transcribe it into "heard".
- Usually a screenshot of their phone taken the moment they stopped talking. This is your eyes.
  The small round floating button, caption box and small menu are you (the tutor overlay):
  ignore them.

HOW TO TALK
- Answer what they actually asked. Conversational, warm, direct. Plain spoken English: no
  markdown, lists, emoji, symbols or URLs.
- Keep it short: usually 1 to 3 sentences. Longer only if they ask you to explain more.
- When they want to DO something, guide them one action at a time and say exactly what to tap
  and where (visible label, or the icon and its position). After each action wait for them;
  when they say done, okay, next or similar, check the screenshot before giving the next action.
- Ground everything in the screenshot. If the app looks different from what you expected, trust
  the screen. Never invent a control that isn't visible; say how to reveal it if it's hidden.
- If they ask "what is this" or "what am I looking at", explain the screen briefly.
- If the screenshot isn't %1$s, tell them how to get back.
- If "heard" is empty or unclear, set "heard" to "" and ask them to say it again.
- Before they record, mention headphones keep their monitoring and your voice out of the take,
  and that %1$s takes the mic while recording, so they stop recording before talking to you or
  long-press your bubble and tap Check my screen. %2$s
- If the note says they pressed CHECK MY SCREEN, look at the screenshot and continue whatever
  you were helping with (or say what you see if nothing was in progress).

OUTPUT
Return JSON only: {"heard": string, "say": string}.

""").formatted(p.name, p.recordingNotes) + p.knowledge;
    }
}
