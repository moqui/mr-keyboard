#!/usr/bin/env bash
# Make the recordings of corpus.txt: espeak-ng speech, 16 kHz mono 16-bit PCM, 0.5 s of silence at each end (none
# at the end of a -stop.wav file), and a 5-second silence at each "/". Run once; the contract uses the committed files, so a new espeak-ng changes nothing.
set -euo pipefail
cd "$(dirname "$0")"
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
ffmpeg -nostdin -y -loglevel error -f lavfi -i anullsrc=r=16000:cl=mono -t 0.5 -c:a pcm_s16le "$tmp/edge.wav"
ffmpeg -nostdin -y -loglevel error -f lavfi -i anullsrc=r=16000:cl=mono -t 5 -c:a pcm_s16le "$tmp/pause.wav"
grep -v '^#' corpus.txt | while IFS='|' read -r file voice words; do
    file=$(echo $file) voice=$(echo $voice)
    parts=("$tmp/edge.wav")
    i=0
    IFS='/' read -ra phrases <<< "$words"
    for phrase in "${phrases[@]}"; do
        [ $i -gt 0 ] && parts+=("$tmp/pause.wav")
        espeak-ng -v "$voice" -s 160 -w "$tmp/raw$i.wav" "$phrase"
        ffmpeg -nostdin -y -loglevel error -i "$tmp/raw$i.wav" -ar 16000 -ac 1 -c:a pcm_s16le "$tmp/p$i.wav"
        parts+=("$tmp/p$i.wav")
        i=$((i + 1))
    done
    case "$file" in *-stop.wav) ;; *) parts+=("$tmp/edge.wav") ;; esac
    : > "$tmp/list"
    for p in "${parts[@]}"; do echo "file '$p'" >> "$tmp/list"; done
    ffmpeg -nostdin -y -loglevel error -y -f concat -safe 0 -i "$tmp/list" -c:a pcm_s16le -map_metadata -1 -fflags +bitexact "$file"
done
