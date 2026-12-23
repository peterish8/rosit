# Rosit

**A private diary that listens.** Pick a photo, talk about it, and Rosit writes the letter.

[![Android checks](https://github.com/peterish8/rosit/actions/workflows/android.yml/badge.svg?branch=main)](https://github.com/peterish8/rosit/actions/workflows/android.yml)
[![Latest release](https://img.shields.io/github/v/release/peterish8/rosit?display_name=tag&sort=semver)](https://github.com/peterish8/rosit/releases/latest)

Rosit is an Android app for photos, voice and small everyday memories. It works offline, and everything stays on your phone unless you choose to send something.

## What it does

- **Talk, and it becomes a letter.** Your words turn into a "Dear Diary" page. You can change it before you keep it.
- **A call at night.** Choose the hours, and your phone rings once to ask about your day. It is an alarm on your phone; nobody is on the other end.
- **Look back.** Open days, months and buckets. Several photos in one memory play like a slow reel.
- **Make a card.** Choose a style and share just the photo or the whole page.
- **Quick Camera.** Take photos from Android's Quick Settings without opening your diary.
- **A sky that follows your clock.** Dawn, noon, dusk and night, with a moving sea.

## Your privacy

- Photos, voice and letters are private files on your phone. No account is needed.
- Open Rosit with its own PIN, your phone's lock, or no lock. Screenshots are blocked until you allow them.
- Speech is turned into words on the phone. Writing letters online is off until you turn it on, and sends only that letter's words.
- Encrypted backups go to a file or folder you choose. Keep the password: without it they cannot be opened.

## Get it

Download `rosit.apk` from the [latest release](https://github.com/peterish8/rosit/releases/latest). It works on every phone with Android 8 or newer. Later updates are smaller, because Rosit then picks the file made for your phone. Later updates are in **Settings**. An update keeps your memories. If Play Protect offers to scan the app, let it finish.

Versions 1.1.0 to 1.3.2 used a test signature, so Android cannot update them directly. Export an encrypted backup and check it before you move to a new version.

## Build it

You need JDK 17 or 21 and Android SDK 36.

```powershell
./gradlew.bat assembleDebug
./gradlew.bat testDebugUnitTest
```

A debug build installs beside the real app under its own name and never touches its memories.

## Find your way around

| Start here | For |
|---|---|
| [AGENTS.md](AGENTS.md) | Rules for anyone, person or AI, who changes the code |
| [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) | How it is built |
| [DESIGN.md](DESIGN.md) | How it looks and moves |
| [docs/decisions.md](docs/decisions.md), [docs/lessons.md](docs/lessons.md) | Why things are this way, and what went wrong |
| [docs/README.md](docs/README.md) | Every document |
| [CHANGELOG.md](CHANGELOG.md) | What changed |
| [archive/v1](archive/v1/README.md) | The 1.x app, kept as history |

There is no licence file yet, so terms for reuse have not been set.
