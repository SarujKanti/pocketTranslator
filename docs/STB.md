# WordBloom TV (set-top box)

This branch (`android-stb`) is the whole WordBloom app built for Android set-top boxes and
Android TVs, used from the sofa with a remote.

## What is different from the phone app

| | Phone app | WordBloom TV |
|---|---|---|
| App id | `com.saruj.dictionary` | `com.saruj.dictionary.tv` (installs beside the phone app) |
| Name on the home screen | WordBloom | WordBloom TV, with its TV banner |
| Google Play | phones and tablets | Android TV boxes and TVs only (`leanback` required) |
| Screen | any way round | always sideways |
| Edges | full screen | keeps clear of the outer 5% sideways and 3% top and bottom, as many TVs cut the edges off |
| Getting about | touch | remote arrows and OK; the item in focus grows and gets a gold ring (also on boxes that say they are phones) |
| Learn | letters with the toy car, and tracing other scripts | letters with the toy car, driven with OK; tracing other scripts needs a finger, so it is hidden |
| Sign-in | Gmail sign-in after the splash | none: the box goes straight to the app |

Everything else is the same app: Numbers, colouring, stories with their card, rhymes, Play, Quiz,
Create my story, coins.

## How each part works with a remote

- **Tabs, tiles, buttons, answers, story activities:** arrows move, OK picks.
- **Learn (toy car):** hold OK and the car drives along the letter.
- **Numbers, writing numbers:** "Show me" writes the number, and that counts as done.
- **Colouring:** left and right pick a crayon, OK takes it; then left and right pick a part of the
  picture and OK fills it.
- **Colour balloons and word balloons:** left and right pick a balloon, OK pops it.
- **Create my story:** the TV's on-screen keyboard types the name.
- An air mouse, or a mouse plugged into the box, works like a finger.

## Build and install

```
bash tools/voice/fetch_voice.sh          # the offline storyteller voice
./gradlew assembleDebug                  # ARM boxes (almost all)
./gradlew assembleDebug -PwithX86        # also x86, for the Android TV emulator
adb connect <box-ip>:5555                # the box with network debugging on
adb install -r app/build/outputs/apk/debug/*.apk
```

For Google Play, `./gradlew bundleRelease` makes the bundle; it is shrunk the same way as the phone
app's.
