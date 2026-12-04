DAW TUTOR - a voice tutor that works over LiteDAW (and BandLab) on Android
==========================================================================

WHAT IT DOES
An AI voice chat tutor that floats over your music app as a purple mic bubble. You talk to it
while you work in LiteDAW. It hears you, sees your screen, and answers out loud. No lessons, no
script: ask anything ("how do I record a vocal?", "what does this button do?", "why is my track
quiet?"). When it walks you through something, say "done" and it checks your screen before the
next step.

Music app: LiteDAW (default, works offline). BandLab is also in the picker for later.

Bubble: tap = talk (tap again or stop talking to send); tap while it speaks = interrupt;
drag = move; long-press = menu:
  Check my screen   (moves on without using your voice, for when the mic is busy)
  What's this?      (explains what's on screen)
  Repeat last, Hands-free on/off, Show last caption, End tutor
Colours: purple ready, red listening, amber thinking, green speaking, grey quiet.


INSTALL
1. On your phone open the APK link from the GitHub Release
   (https://github.com/<account>/<repo>/releases/latest/download/DAW-Tutor.apk).
2. Open the downloaded file. If Android asks, allow "Install unknown apps" for your browser.
3. Install LiteDAW from the Play Store if you don't have it yet.


SETUP (once)
1. Open DAW Tutor. Allow the mic, "Display over other apps" and notifications.
2. Tap "Get a free key", sign in with Google, tap Create API key, copy it, paste it in.
3. Music app: LiteDAW. Tap START TUTOR + OPEN LITEDAW.
4. When Android asks to share your screen, choose LiteDAW (or Entire screen) and tap Start.
   About 3 seconds later the tutor says hi and asks what you want to do.


BACKUP: GROQ (optional)
Paste a free Groq key (console.groq.com/keys) in the second key box. If Gemini hits its free limit,
the tutor switches to Groq by itself (Whisper for your voice, a vision model for the screen).


TWO BUDGETS
$0 path: Gemini API free tier (default model gemini-3.5-flash). Requests per minute and per day
are capped; if you hit a cap the tutor says to wait a minute. On the free tier Google may use
what you send (voice clips and screenshots) to improve its products.

Paid path: turn on billing for the same Google AI Studio project; the app doesn't change. You
get more headroom, and your data isn't used for training. Optional: tap Pick and choose a Pro
model. Rough cost: 1 to 2 cents per tutor turn, about $1 to $2 per hour of active tutoring.
That's far under your $1,000/month budget, so rented GPUs aren't needed.

OFFLINE: LiteDAW itself runs fully offline. The tutor needs internet, because each turn goes to
Gemini. A fully offline tutor would need an on-device vision and speech model, which is a
separate, much bigger project.


LIMITS (Android rules, not bugs)
- While LiteDAW records, it owns the mic and the tutor can't hear you. Stop recording, or
  long-press the bubble and press Check my screen. If LiteDAW keeps the mic even when you're not
  recording, use Check my screen and What's this for the whole session.
- Headphones: with headphones the tutor talks normally. Through the phone speaker it goes
  captions-only while LiteDAW is capturing, so its voice doesn't land in your take.
- When the tutor speaks, LiteDAW may pause playback, and LiteDAW never resumes on its own. Press
  Play again.
- Hands-free won't auto-listen while music is playing (so music isn't sent as speech). Tap
  the bubble instead.
- Turn-based: about 2 to 5 seconds from when you stop talking to the reply.
- If you stop screen sharing (status bar chip), the tutor keeps working voice-only. Reopen DAW
  Tutor and press Start to share again.


TROUBLESHOOTING
- "Gemini rejected the API key": paste it again, with no spaces.
- "Gemini error 404": that model was retired. The app switches to the newest Flash model on its
  own, or you can tap Pick.
- No bubble: allow "Display over other apps" for DAW Tutor.
- Tutor stops after a while: Settings > Apps > DAW Tutor > Battery > Unrestricted.


BUILD
GitHub Actions builds the APK on every push to main (.github/workflows/build.yml) and publishes
it as a Release. The signing key app/tutor.keystore is kept in the repo on purpose, so every
build installs over the previous one. That's fine for a personal sideloaded app; never use it for
a Play Store release.
Source: Java, Android 10+ (minSdk 29, targetSdk 35), no third-party libraries.
