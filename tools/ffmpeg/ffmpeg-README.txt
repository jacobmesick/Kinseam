ffmpeg.exe in this folder
=========================

Kinseam uses ffmpeg (https://ffmpeg.org) to make videos: the replay buffer (Session > Replay
Buffer / Save Replay) and Session > Render Video.

This is a small build of FFmpeg 7.1.1 with x264, made with Kinseam's script
tools/ffmpeg/build-ffmpeg-windows.sh (https://github.com/jacobmesick/Kinseam). It holds only what
Kinseam uses: H.264 (x264, NVIDIA NVENC, AMD AMF), AAC, MP4 / MPEG-TS, and reading WAV, MP3, FLAC,
AAC/M4A, OGG and MKV audio.

FFmpeg is licensed under the GNU General Public License version 3 in this configuration (with
x264, which is GPL version 2 or later): see ffmpeg-LICENSE.txt. Its source code:
  FFmpeg  https://github.com/FFmpeg/FFmpeg  tag n7.1.1 (db69d06eeeab4f46da15030a80d539efb4503ca8)
  x264    https://github.com/mirror/x264    c24e06c2e184345ceb33eb20a15d1024d9fd3497
  nv-codec-headers  https://github.com/FFmpeg/nv-codec-headers  f2053071ea93137255b6dcf42e9b4c9e0965a44e
  AMF headers       https://github.com/GPUOpen-LibrariesAndSDKs/AMF  57ee0cfb0e1a08d9041f77435653794c1b012be0
and the build script above. FFmpeg is a trademark of Fabrice Bellard.
