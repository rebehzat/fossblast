# FOSSBlast asset provenance

The code, visuals and sound cues were created for FOSSBlast. The project uses common block placement rules and independently written code. It contains no extracted game files, copied game source, screenshots, third-party art packs, stock sounds, downloaded typefaces or third-party game branding.

| Material | Origin and method |
| --- | --- |
| Name | FOSSBlast is the project name. The wordmark is drawn by the game. |
| Mark and launcher | The original three-face crystal, facet paths and glint are drawn in `res/drawable/gem.xml` and `Studio.logo`. The two-tone wordmark is typeset at runtime. |
| Puzzle pieces | Original coordinate catalogue in `Pieces.java` using ordinary geometric polyominoes. The 36 silhouettes and their English labels are data in the source. |
| Visuals | `Studio.java` generates the palette, reflections, beveled tiles, wells, star field, translucent folds, crown and controls with Android Canvas primitives. `GameView.java` computes the highlights, score feedback, particles, rotations, the moving Hyper rim, beat-driven side rails, braided ribbon, rainbow trails, snap markers, expanding rings, line blooms and confetti. A cached Canvas shader draws six opaque Pride stripes in the traditional color order, with soft edges at the top and bottom. The game draws the flag last and clips it to the app content inside the system bars. `PrideSweep.java` controls their motion. |
| Sound | `scripts/tones.py` renders thirteen original short cues as 32 kHz mono PCM. Four retain the Classic synthesis. Hyper uses a short layered impact and tuned mallet placement sound, four D-major chord voicings and four multi-line variations with upper-register flourishes. Deterministic filtered noise, pitch-swept contact bodies, damped resonant partials and subtle reflections are synthesized locally. A bounded output peak and PCM fades leave room for overlapping cues. No recordings, external samples, downloaded music or sound libraries are used. |
| Music | `scripts/beat.py` synthesizes a four-bar 120 BPM electro-house loop from oscillators and deterministic filtered noise. The kick, layered clap, hats, syncopated bass, soft keys and sparse melodic motif are original. Circular reflections and note tails wrap across the boundary of the eight-second mono buffer, rendered at 32 kHz. No samples or recordings are bundled. |
| Type and touch feedback | Android supplies system sans-serif fonts and standard haptic feedback at runtime. No font or device-specific vibration asset is redistributed. |
| Tools | AI-assisted development with Astra for design, implementation and review, and DeepSeek V4.1 Flash for the initial shape catalogue, shuffle and related tests. Android platform APIs, the Android SDK, JDK and Python are build or system tools under their respective licenses. They are not vendored into the source archive. |

The MIT license in this directory covers the project source, original graphics, authored text and synthesized effects. No affiliation with another game or publisher is implied. The name has not undergone trademark clearance.
