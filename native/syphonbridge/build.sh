#!/bin/sh
# Builds lib/libsyphonbridge.dylib and lib/Syphon.framework (universal: arm64 + x86_64,
# macOS 12+) on a Mac with Xcode, from the official Syphon framework source (BSD licence,
# https://github.com/Syphon/Syphon-Framework). GitHub Actions runs this (.github/workflows/mac.yml).
# Also builds test/roundtrip (a Syphon client used by CI).
set -e
cd "$(dirname "$0")"
SYPHON_REF=${SYPHON_REF:-f4761677a45b8034a3c2069ec0f3d2553da81fba}
if [ ! -d Syphon-Framework ]; then
  git clone -q https://github.com/Syphon/Syphon-Framework.git
  (cd Syphon-Framework && git checkout -q "$SYPHON_REF")
fi
xcodebuild -project Syphon-Framework/Syphon.xcodeproj -target Syphon -configuration Release \
  ARCHS="arm64 x86_64" ONLY_ACTIVE_ARCH=NO MACOSX_DEPLOYMENT_TARGET=12.0 SYMROOT="$PWD/build" -quiet
LIB=../../lib
rm -rf "$LIB/Syphon.framework"
cp -R build/Release/Syphon.framework "$LIB/"
JH=${JAVA_HOME:-$(/usr/libexec/java_home)}
CF="-arch arm64 -arch x86_64 -mmacosx-version-min=12.0 -fobjc-arc -O2 -F$LIB"
FW="-framework Syphon -framework Metal -framework OpenGL -framework Foundation -framework AppKit -framework IOSurface"
clang $CF -dynamiclib -I"$JH/include" -I"$JH/include/darwin" $FW \
  -Wl,-rpath,@loader_path -install_name @rpath/libsyphonbridge.dylib \
  syphonbridge.m -o "$LIB/libsyphonbridge.dylib"
codesign -f -s - "$LIB/libsyphonbridge.dylib"
clang $CF $FW -Wl,-rpath,"$PWD/$LIB" test/roundtrip.m -o build/roundtrip
echo "built lib/libsyphonbridge.dylib + lib/Syphon.framework"
