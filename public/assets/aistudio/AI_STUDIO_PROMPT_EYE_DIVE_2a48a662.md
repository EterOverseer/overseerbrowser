# TrueSeekr: new mode switch animation, "Eye Dive"

## Rules for the AI
- Repository `main` (last reviewed `5309b19`). Replace only the visuals inside `BlackHoleModeTransitionOverlay` (`ui/components/IncognitoTransitions.kt`). Keep its triggers, snapshot capture and fallback, input blocking, when the mode actually switches (while fully covered), and bitmap recycling.
- Draw with Compose `Canvas`/`graphicsLayer` only. No video, GIF, Lottie or new library. Precompute random geometry once per run (`remember`), never allocate per frame where avoidable.
- Build, test, and report honestly, including what was not verified on a device (especially frame smoothness).

## Colour
Accent = destination: amber #E9A866 going into incognito, teal (theme primary) going back.

## Timeline (~2.15s; put all durations in one place so they are easy to shorten)
1. **TV off (450ms).** The old screen snapshot squashes vertically into a bright horizontal line (brighten as it goes), then the line shrinks into the centre. Background black.
2. **Glass breaks from the edges (~640ms).** A black "glass" sheet covers the screen, made of jittered triangles (5 x 8 grid, two per cell). Cracks glow first at the screen edges and spread inward; then triangles fall off edge-first, centre-last, flying toward the viewer while rotating, scaling and fading. Scene 3 is already visible through the holes.
3. **Dive through the eye (runs under step 2, ~1250ms total).**
   - Radial background: black centre, accent ring, black outside.
   - ~150 curved iris fibres streaming outward, accelerating.
   - 4 broken (dashed) iris rings growing and counter-rotating.
   - ~11 small **manga pages** (white rectangle with black panel lines) flying out of the pupil, growing and rotating.
   - Black pupil with a white glint in the middle; in the last 28% it grows to swallow the screen.
4. **Switch mode here** (screen is black).
5. **TV on (450ms).** A line in the destination accent opens from the centre to full width, then the new screen unfolds vertically with a slight overshoot.

## Rules
- Animation disabled or system animations off: a short crossfade only.
- A second trigger during the run is ignored. Back press does nothing during the run.
- If the app goes to background mid-run, finish cleanly with the mode switched at most once.
- If the device cannot keep it smooth, reduce fibres and triangles before removing a step, and tell me.

## Phone checklist
Switch both ways from swipe up, bubble and menu; no flash of the wrong mode; input works right after; repeat 10 times with no stutter build-up or crash.
