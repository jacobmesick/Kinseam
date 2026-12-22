#!/bin/bash
# Kinseam's small ffmpeg.exe for Windows (cross-compiled on Linux with mingw-w64): only what the
# replay buffer and Render Video use - H.264 (x264, plus NVIDIA NVENC and AMD AMF when the computer
# has them), AAC, MP4 / MPEG-TS, scale / pad / crop, and reading the audio of a DJ's mix
# (WAV, MP3, FLAC, AAC/M4A, OGG). HEVC decoding comes along: the H.264 decoder needs a part of it in
# this version. About 10 MB instead of the 200 MB of a full build.
#
# ffmpeg with x264 is GPL (version 3 with this configuration), like Kinseam. The exact sources are
# pinned below; this script and those commits are its corresponding source.
#
#   sudo apt-get install mingw-w64 nasm git make pkg-config
#   tools/ffmpeg/build-ffmpeg-windows.sh <work folder>      -> <work folder>/out/ffmpeg.exe
set -eu
W=$(realpath "${1:-ffmpeg-build}")
mkdir -p "$W" && cd "$W"
FFMPEG_TAG=n7.1.1            # db69d06eeeab4f46da15030a80d539efb4503ca8
X264_COMMIT=c24e06c2e184345ceb33eb20a15d1024d9fd3497
NVH_COMMIT=f2053071ea93137255b6dcf42e9b4c9e0965a44e
AMF_COMMIT=57ee0cfb0e1a08d9041f77435653794c1b012be0
get() {   # url folder commit-or-tag
  [ -d "$2" ] || git clone -q --filter=blob:none "$1" "$2"
  git -C "$2" fetch -q --depth 1 origin "$3" 2>/dev/null || true
  git -C "$2" -c advice.detachedHead=false checkout -q "$3" 2>/dev/null || git -C "$2" -c advice.detachedHead=false checkout -q FETCH_HEAD
}
get https://github.com/FFmpeg/FFmpeg ffmpeg "$FFMPEG_TAG"
get https://github.com/mirror/x264 x264 "$X264_COMMIT"
get https://github.com/FFmpeg/nv-codec-headers nvh "$NVH_COMMIT"
get https://github.com/GPUOpen-LibrariesAndSDKs/AMF amf "$AMF_COMMIT"
P="$W/prefix"
mkdir -p "$P/include" "$P/lib/pkgconfig"
HOST=x86_64-w64-mingw32
# x264 (static)
(cd x264 && ./configure --host=$HOST --cross-prefix=$HOST- --prefix="$P" --enable-static --disable-cli \
   --disable-opencl --enable-strip --bit-depth=8 >/dev/null && make -s -j"$(nproc)" && make -s install)
# NVENC and AMF: headers only (the drivers are loaded when the computer has them)
make -s -C nvh PREFIX="$P" install
cp -r amf/amf/public/include "$P/include/AMF"
cd ffmpeg
PKG_CONFIG_PATH="$P/lib/pkgconfig" PKG_CONFIG_LIBDIR="$P/lib/pkgconfig" ./configure \
  --prefix="$W/out-install" --arch=x86_64 --target-os=mingw32 --cross-prefix=$HOST- --pkg-config=pkg-config \
  --pkg-config-flags=--static --extra-cflags="-I$P/include" --extra-ldflags="-L$P/lib -static" \
  --enable-gpl --enable-version3 --enable-static --disable-shared --enable-small --disable-debug \
  --disable-doc --disable-ffplay --disable-ffprobe --disable-network --disable-autodetect --enable-w32threads \
  --disable-everything \
  --enable-libx264 --enable-ffnvcodec --enable-nvenc --enable-amf \
  --enable-encoder=libx264,h264_nvenc,h264_amf,aac,pcm_s16le,rawvideo \
  --enable-decoder=h264,hevc,aac,aac_latm,mp3,mp3float,flac,vorbis,opus,alac,pcm_s16le,pcm_s24le,pcm_s32le,pcm_f32le,pcm_s16be,pcm_s24be,rawvideo \
  --enable-demuxer=rawvideo,mpegts,mov,mp3,wav,flac,aac,ogg,concat,pcm_s16le,aiff,matroska,lavfi \
  --enable-muxer=mp4,mov,mpegts,segment,null,pcm_s16le,rawvideo,wav \
  --enable-parser=h264,aac,aac_latm,mpegaudio,flac,vorbis,opus \
  --enable-bsf=h264_mp4toannexb,aac_adtstoasc,extract_extradata \
  --enable-protocol=file,pipe,fd,concat \
  --enable-indev=lavfi \
  --enable-filter=scale,pad,crop,setsar,format,null,anull,aresample,aformat,color,anullsrc,volume,volumedetect,trim,atrim,fps,setpts,asetpts,copy,acopy \
  --enable-swscale --enable-swresample --enable-avdevice --enable-avfilter
make -s -j"$(nproc)"
mkdir -p "$W/out"
$HOST-strip -o "$W/out/ffmpeg.exe" ffmpeg.exe
cp COPYING.GPLv3 "$W/out/ffmpeg-LICENSE.txt"
ls -la "$W/out"
