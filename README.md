# ZSwitch

Hold your earbud and talk to Claude in your project. For Android, hands-free.

It takes the phone's assistant slot. A long press on the headset opens your project in the Claude app and presses the voice button. With more than one project it asks which, and hears what you say. Nothing is sent anywhere: it has no internet permission, and speech is turned into words on the phone.

## Set up

1. Install the app and open it. **Set up** shows what is still needed: the microphone, the accessibility service that presses the voice button, the assistant slot, and the headset's long press.
2. **Projects.** Share a project's link to ZSwitch, or paste a list with one name and link per line. The name has to be the one it has in Claude.
3. Press **Try** on a project. If the voice button isn't found, press **Show it the button** and press it once yourself.

A name that isn't a real word is matched by its sound. If one still isn't understood, **Say its name** records how you say it.

## What to say

With a single project, nothing: holding the earbud goes straight there, and ZSwitch doesn't need the microphone. With more:

- A project's name, or any word that only that project has: "Caldera", "go to Caldera", "Montana".
- A word that several have: it asks which one.
- "New chat" or "Claude": a new chat outside any project.
- "Never mind".

## Switching while you are talking

To Android, talking to Claude through a headset is a call, and during a call it ignores a long press. ZSwitch watches for the other thing a headset can do then: hang up. On many headsets that is a double press. The line to the headset closes while Claude goes on listening, and ZSwitch asks for a project. **Headset check** in the app shows what yours sends.

## Limits

- **A locked phone has to be unlocked before Claude can open.** Android lets no app past the lock. A longer delay before the lock keeps it open: Settings, Security & privacy, Device unlock, the gear at Screen lock. Extend Unlock, with the headset as a trusted device, does so for up to four hours after unlocking once; it is Google's.
- **A Claude update can move or rename the voice button.** ZSwitch looks for the button it was shown, then for one that is called voice. If it finds neither, or voice doesn't start, it says so and can be shown the button again. That needs no new version.
- **It starts voice only on the project's own page:** the name has to stand there by itself, and no other project's name with it.
- **Spoken answers need a speech engine on the phone.** Any will do. Without one it beeps.

## How it is built

- **`android/core`** decides what was meant: names, links, buttons. Plain Kotlin, tested on a computer, also with the real speech model.
- **`android/app`** is the app. `ListenActivity` asks and listens, `Ears` turns speech into words with [Vosk](https://alphacephei.com/vosk/), `Jump` opens the project, `Hands` presses the button.
- **`android/standin`** is a stand-in for the Claude app on the virtual phone in tests.

Every push to `main` is tested, also on a virtual phone, and then put on the `unsigned` branch. Sign it with the key in `ZSWITCH_signing-key_secret_v01.txt` and install it. Keep that file safe: without it no update can install over the app you have.

```
cd android && ./gradlew :core:test :app:assembleDebug
```
