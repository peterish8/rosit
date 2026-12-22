# How finding by meaning was measured

`final.py` holds the formula. `gemq.py` scores the shorter large model that ships, and `finalq.py` writes `constants.npz` and the app's `meaning.bin` from it. `ref.py` writes `ref.json`: every cut and every answer, for the app's own test.

To compare the phone's code with these numbers, put the files named in `Net.kt` in `<folder>/Mini`, `<folder>/Many` and `<folder>/Gemma`, with `ref.json` beside them, then:

```powershell
./gradlew.bat testDebugUnitTest "-Prosit.models=<folder>" --tests "*MeaningTest*"
```

Without the folder that one test is skipped. The books and questions are made up.
