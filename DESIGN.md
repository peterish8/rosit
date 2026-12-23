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
- "Faster screens" plays the same curves in half the time. Anything timed with a spring uses `Motion.trip` or `ms()`, never a fixed length.
- "Small touches" gives the hand what the eye sees: `Touch.Land` when a piece comes to rest, `Touch.Kept` for a kept memory, `Touch.Tick` for a choice, `Touch.No` for a wrong PIN. One touch for one event, and none for plain navigation.
- The waves of a voice are its whole length. Sideways belongs to the voice, up and down to the page under it.
- The home-screen widget is the app's own sky, sun or moon and sea at this hour, one question and one white button.
- Reduced motion shows the final state at once and stops the reel.

## The letter

- Swipe down: the photo opens to fill the screen. Swipe up: it goes back. Swipe up again: the whole letter, even a short one. One pull does one thing.
- Home, pulled down: the panel follows the finger out of the way and every memory shows side by side in two straight columns. The same pull at the top brings Home back. "Lately" does it with a tap.
- Hold a memory on Home or in that wall to pin it to the top of Home, or to let it go. Five fit.
- Calendar: any day can be chosen. Hold a date and the other dates go into it; one plain frosted box opens where they were, with the date, Back and Add photos. The month name, the tabs and the card below stay. No particles, rings or glow. Swipe the card below to go through that day.
- Bucket: hold a memory to choose several, then move, copy or bin them together.
- A message with Undo also has a close button. Closing it keeps what was done.
- Every held or swiped action also has a tap, or a named action for screen readers.
- With several photos, each comes slowly closer for 5.5 seconds and fades into the next, in both views. A sideways swipe takes over. After 15 seconds without a touch it goes on from that photo.

## Talking, and telling it again

- A call looks like a call: the caller where the moon was, name, time, Mute and a red button to hang up. The Answer button itself turns red.
- While someone talks, the last two lines are bright and older ones step back. At the end every word is there again.
- After Done, Talk and Write stand side by side. The one chosen grows into the next screen's button.
- Three dots beside a kept voice: the voice slides away to the left and the ways to tell it come in. A soft light passes over the waiting words, then runs along each line and leaves the new ones behind. The exact words just fade in.

## Swiping

- What is under a finger follows it, slow at the start and the end, and heavier past the last stop. Let go, it goes a little too far, once, and settles. Never more than that.
- Home's sentence leaves the way it was pushed and the next one comes in from the other side. The rows below do not move.

## Words on screen

Short, plain and kind. "Your voice is safe. Try again." No error codes and no technical names.

## Always

Targets of at least 48 dp, large text, a spoken name for every icon, and a designed state for empty, loading, failed and full.

The 1.x design, "Cherry Letters", is in [archive/v1/DESIGN.md](archive/v1/DESIGN.md) and does not apply.
