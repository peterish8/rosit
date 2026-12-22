# Last light

The design of Rosit 2.x. The owner approved it as an HTML prototype and asked for the same screens and motion in the app. The prototype files are on the owner's computer and are not in this repository. The app's own code now holds the exact values.

## The idea

The app is one place at the hour it is now: a sky, a sun or moon, slow clouds and a moving sea. Your photo is the largest thing on screen. Everything else keeps out of its way.

## How it looks

- Drawn in units 390 wide. A wide screen widens the sky, not the stage.
- Text is Hanken Grotesk in regular, medium and semibold (`Kit.kt`). Icons are one drawn set at one line weight (`Icons.kt`).
- One white button does the main thing on each screen. It stretches and moves; it is never replaced.
- Sheets have large round corners and take their colour from the photo. Lists sit on dark night blue (`NIGHT_SHEET`).
- Frosted panels keep text readable over photos. Text never collides with the voice waves or a photo.
- Home does not write out the time.

## How it moves

- Calm but alive: slow and physical. Sun, clouds and water always move a little.
- A photo travels from the grid to the letter to the card. It is never swapped for a copy.
- Pieces rise in and leave quickly. Anything can turn round halfway.
- A drag follows the finger. A spring finishes it.
- Reduced motion shows the final state at once and stops the reel.

## The letter

- Swipe down: the photo opens to fill the screen. Swipe up: it goes back. Swipe up again: the whole letter, even a short one. One pull does one thing.
- With several photos, each comes slowly closer for 5.5 seconds and fades into the next, in both views. A sideways swipe takes over. After 15 seconds without a touch it goes on from that photo.

## Words on screen

Short, plain and kind. "Your voice is safe. Try again." No error codes and no technical names.

## Always

Targets of at least 48 dp, large text, a spoken name for every icon, and a designed state for empty, loading, failed and full.

The 1.x design, "Cherry Letters", is in [archive/v1/DESIGN.md](archive/v1/DESIGN.md) and does not apply.
