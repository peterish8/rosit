# How finding by meaning was measured

`final.py` holds the formula. `gemq.py` scores the shorter large model that ships, and `finalq.py` writes the constants for it (kept here as `constants.npz`) and the app's `meaning.bin`. `ref.py` writes `ref.json`: every cut and every answer, for the app's own test.

To compare the phone's code with these numbers, put the files named in `Net.kt` in `<folder>/Mini`, `<folder>/Many` and `<folder>/Gemma`, with `ref.json` beside them, then:

```powershell
./gradlew.bat testDebugUnitTest "-Prosit.models=<folder>" --tests "*MeaningTest*"
```

Without the folder that one test is skipped. The books and questions are made up.

These scripts are kept as they were when the numbers were taken. Read them with this in mind:

- `latency.py` times one model. The figure for Balanced is the two models added together.
- `costs.py` "random halves" keeps all 50 books in the running and only halves the questions.
- `fallback.py` sometimes swaps a letter for the same letter, so the typing-mistake score is a little kind.
- `final.py` takes any argument to mean `fresh`. `features.py` is used by the others and does nothing alone.
- `lex.py` treats Indian punctuation as part of a word. The app does not.
