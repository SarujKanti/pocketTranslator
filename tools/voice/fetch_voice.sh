#!/usr/bin/env bash
# Puts the on-phone storyteller voice into the app before a build:
#  - sherpa-onnx's Android libraries (v1.13.8, Apache 2.0) for 64-bit and 32-bit ARM phones
#  - the free Piper voice "hfc_female" (medium, int8) with only the English pronunciation data
# Create my story reads its made-up story with this voice, on the phone, without the internet.
set -euo pipefail
VERSION=v1.13.8
VOICE=vits-piper-en_US-hfc_female-medium-int8
APP=app/src/main
work=$(mktemp -d)
curl -sfL --retry 4 -o "$work/libs.tar.bz2" "https://github.com/k2-fsa/sherpa-onnx/releases/download/$VERSION/sherpa-onnx-$VERSION-android.tar.bz2"
curl -sfL --retry 4 -o "$work/voice.tar.bz2" "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/$VOICE.tar.bz2"
mkdir -p "$work/libs" "$work/voice"
tar xjf "$work/libs.tar.bz2" -C "$work/libs"
tar xjf "$work/voice.tar.bz2" -C "$work/voice"
for abi in arm64-v8a armeabi-v7a; do
  mkdir -p "$APP/jniLibs/$abi"
  cp "$work/libs/jniLibs/$abi/libonnxruntime.so" "$work/libs/jniLibs/$abi/libsherpa-onnx-jni.so" "$APP/jniLibs/$abi/"
done
# Emulator checks (TV and old Android images are x86): only packed with ./gradlew -PwithX86
for abi in x86 x86_64; do
  [ -f "$work/libs/jniLibs/$abi/libsherpa-onnx-jni.so" ] || continue
  mkdir -p "$APP/jniLibs/$abi"
  cp "$work/libs/jniLibs/$abi/libonnxruntime.so" "$work/libs/jniLibs/$abi/libsherpa-onnx-jni.so" "$APP/jniLibs/$abi/"
done
v="$work/voice/$VOICE"
rm -rf "$APP/assets/tts" && mkdir -p "$APP/assets/tts/espeak-ng-data"
# The voice itself is a Play download pack, fetched the first time Create my story is used
rm -rf packs/story_voice/src/main/assets && mkdir -p packs/story_voice/src/main/assets/tts
cp "$v/en_US-hfc_female-medium.onnx" packs/story_voice/src/main/assets/tts/voice.onnx
cp "$v/tokens.txt" "$APP/assets/tts/tokens.txt"
(cd "$v/espeak-ng-data" && cp -r en_dict phondata phondata-manifest phonindex phontab intonations lang voices "$OLDPWD/$APP/assets/tts/espeak-ng-data/")
# A list of the pronunciation files, so the app can copy them out of the APK
(cd "$APP/assets/tts" && find espeak-ng-data -type f | sort > espeak-files.txt)
du -sh "$APP/jniLibs" "$APP/assets/tts" packs/story_voice/src/main/assets
rm -rf "$work"
