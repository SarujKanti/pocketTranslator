#!/bin/bash
# Sings every spoken rhyme from the rhymes-out-<Lang>-<shard> branches and writes, for the app,
# out/<lang>/<name>.ogg (sung, voice only), <name>_music.ogg (with tabla, harmonium and flute)
# and their .timing files. Usage: sing_all.sh Hindi|Telugu
set -u
L=$1; short=$([ "$L" = Hindi ] && echo hi || echo te)
# You picked the gentle sing-song for Telugu (her own voice, notes bent a little toward the tune)
style=$([ "$L" = Hindi ] && echo sing || echo chant)
mkdir -p spoken out/$short work
for s in $(seq 0 19); do
  git fetch -q origin "rhymes-out-$L-$s" && git archive FETCH_HEAD | tar -x -C spoken || echo "missing shard $s"
done
# Lines that were said again more clearly replace the first try
for s in $(seq 0 7); do
  git fetch -q origin "rhymes-fix-$L-$s" 2>/dev/null && git archive FETCH_HEAD | tar -x -C spoken || true
done
for s in 0 1; do
  git fetch -q origin "rhymes-fix2-$L-$s" 2>/dev/null && git archive FETCH_HEAD | tar -x -C spoken || true
done
for txt in poems/$short/*.txt; do
  n=$(basename "$txt" .txt)
  if [ -n "${ONLY:-}" ] && ! echo " $ONLY " | grep -q " $n "; then continue; fi
  if [ ! -f "spoken/$n.mp3" ]; then echo "NO SPOKEN $n"; continue; fi
  rm -f out/*" - "*
  SING_STYLE=$style TIMING_TEXT="$txt" python sing_indic.py "spoken/$n.mp3" "spoken/$n.txt" "$n" "$n" tabla 2>&1 | tail -3 || { echo "FAILED $n"; continue; }
  if [ ! -f "out/$n - voice.timing" ]; then echo "FAILED $n"; continue; fi
  ffmpeg -loglevel error -y -i "out/$n - voice only.mp3" -ac 1 -ar 24000 -c:a libvorbis -q:a 2 "out/$short/$n.ogg"
  ffmpeg -loglevel error -y -i "out/$n - with tabla, harmonium and flute.mp3" -ac 1 -ar 24000 -c:a libvorbis -q:a 2 "out/$short/${n}_music.ogg"
  cp "out/$n - voice.timing" "out/$short/$n.timing"; cp "out/$n - music.timing" "out/$short/${n}_music.timing"
  cp "out/$n - voice only.mp3" "work/$n.mp3"
done
ls out/$short | wc -l
