#!/bin/bash
# Every kind of command Kinseam gives ffmpeg, against one ffmpeg (a build from build-ffmpeg-windows.sh
# needs a Windows machine, or the same configuration built for Linux). Needs a full ffmpeg + ffprobe on
# the PATH to make the test inputs and read the results.
#   tools/ffmpeg/check-ffmpeg.sh <ffmpeg to check>
set -u
F=$1; T=$(mktemp -d); cd "$T"; fails=0
ok() { if eval "$2"; then echo "ok   $1"; else echo "FAIL $1"; fails=$((fails+1)); fi; }
ffmpeg -v error -f lavfi -i testsrc2=s=640x360:r=30:d=6 -f rawvideo -pix_fmt bgra frames.raw
ffmpeg -v error -f lavfi -i "sine=f=220:d=6" -ac 1 -ar 44100 sound.wav
ffmpeg -v error -f lavfi -i "sine=f=220:d=4" mix.mp3; ffmpeg -v error -f lavfi -i "sine=f=220:d=4" mix.flac
ffmpeg -v error -f lavfi -i "sine=f=220:d=4" -c:a aac mix.m4a; ffmpeg -v error -f lavfi -i "sine=f=220:d=4" -c:a libvorbis mix.ogg 2>/dev/null
# 1. the replay buffer records: raw frames on stdin, two-second MPEG-TS pieces
"$F" -v error -y -f rawvideo -pix_fmt bgra -s 640x360 -r 30 -i - -c:v libx264 -preset veryfast -crf 18 -pix_fmt yuv420p -g 60 -sc_threshold 0 \
  -force_key_frames "expr:gte(t,n_forced*2)" -f segment -segment_time 2 -segment_time_delta 0.05 -segment_format mpegts -segment_wrap 40 \
  -segment_list list.csv -segment_list_type csv -segment_list_size 40 -segment_list_flags +live "piece%03d.ts" < frames.raw
ok "replay: records pieces and their list" '[ -s list.csv ] && [ $(ls piece*.ts | wc -l) -ge 3 ]'
cat piece*.ts > clip.ts
# 2. Save Replay: cut, Fit or Crop to a social size, H.264 + AAC
"$F" -v error -y -ss 0.500 -i clip.ts -i sound.wav -t 5.000 -map 0:v:0 -map 1:a:0 \
  -vf "scale=1080:1920:force_original_aspect_ratio=decrease:flags=lanczos,pad=1080:1920:(ow-iw)/2:(oh-ih)/2:color=0x203040,setsar=1" \
  -r 30 -c:v libx264 -preset fast -crf 20 -maxrate 10M -bufsize 20M -pix_fmt yuv420p -profile:v high -level 4.1 \
  -c:a aac -b:a 192k -ar 44100 -ac 2 -movflags +faststart fit.mp4
ok "replay: a Fit 9:16 clip with sound" '[ "$(ffprobe -v error -show_entries stream=codec_name,width,height -of csv=p=0 fit.mp4 | tr "\n" " ")" = "h264,1080,1920 aac "  ]'
"$F" -v error -y -ss 0 -i clip.ts -t 4 -map 0:v:0 -vf "scale=720:720:force_original_aspect_ratio=increase:flags=lanczos,crop=720:720,setsar=1" \
  -r 30 -c:v libx264 -preset fast -crf 23 -pix_fmt yuv420p -an -movflags +faststart crop.mp4
ok "replay: a Crop square without sound" '[ "$(ffprobe -v error -show_entries stream=codec_name,width,height -of csv=p=0 crop.mp4)" = "h264,720,720" ]'
# 3. Render Video reads the mix as samples
for m in mix.mp3 mix.flac mix.m4a mix.ogg sound.wav; do
  [ -f $m ] || continue
  n=$("$F" -v error -ss 0.5 -i $m -f s16le -ac 1 -ar 44100 - | wc -c)
  ok "render: reads $m ($n bytes)" '[ $n -gt 100000 ]'
done
# 4. Render Video writes frames with the mix as the sound
"$F" -v error -y -f rawvideo -pix_fmt bgra -s 640x360 -r 30 -i - -ss 0.000 -i mix.mp3 -map 0:v:0 -map "1:a:0?" -c:v libx264 \
  -preset veryfast -crf 18 -pix_fmt yuv420p -c:a aac -b:a 256k -t 3.000 -movflags +faststart render.mp4 < frames.raw
ok "render: the video with the mix" '[ "$(ffprobe -v error -show_entries stream=codec_name -of csv=p=0 render.mp4 | tr "\n" " ")" = "h264 aac " ]'
# 5. the encoder probe (Kinseam asks for the graphics card's encoder this way)
head -c $((256*256*4*5)) /dev/zero > probe.raw
ok "the encoder probe runs" '"$F" -v error -f rawvideo -pix_fmt bgra -s 256x256 -r 30 -i - -c:v libx264 -pix_fmt yuv420p -f null - < probe.raw 2>/dev/null'
"$F" -hide_banner -encoders 2>/dev/null | grep -q h264_nvenc && echo "ok   NVENC is in the build" || echo "--   no NVENC in this build"
cd /; rm -rf "$T"
[ $fails = 0 ] && echo "FFMPEG CHECK OK" || echo "FFMPEG CHECK FAILED $fails"
exit $fails
