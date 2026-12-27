#!/bin/bash
# 手工打包 APK（不依赖 Gradle / Android Studio）
# 用法: ./build.sh
# 可选环境变量: ANDROID_BUILD_HOME（默认 ~/android-build）、ANDROID_HOME / ANDROID_SDK_ROOT、JAVA_HOME
set -e
cd "$(dirname "$0")"

# 1) 找 JDK 17
if [ -z "${JAVA_HOME:-}" ] || [ ! -x "$JAVA_HOME/bin/javac" ]; then
  JAVA_HOME=""
  for d in "$HOME"/android-build/jdk/*/Contents/Home "$HOME"/android-build/jdk/Contents/Home \
           "${ANDROID_BUILD_HOME:-$HOME/android-build}"/jdk/*/Contents/Home \
           "${ANDROID_BUILD_HOME:-$HOME/android-build}"/jdk/Contents/Home \
           "/Applications/Android Studio.app/Contents/jbr/Contents/Home"; do
    if [ -x "$d/bin/javac" ]; then JAVA_HOME="$d"; break; fi
  done
  if [ -z "$JAVA_HOME" ] && [ -x /usr/libexec/java_home ]; then
    JAVA_HOME="$(/usr/libexec/java_home -v 17 2>/dev/null || true)"
  fi
fi
if [ -z "$JAVA_HOME" ]; then echo "需要 JDK 17，请设置 JAVA_HOME" >&2; exit 1; fi
export JAVA_HOME
export PATH="$JAVA_HOME/bin:$PATH"

# 2) 找 Android SDK
BASE="${ANDROID_BUILD_HOME:-$HOME/android-build}"
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$BASE/sdk}}"
if [ ! -d "$SDK/build-tools/34.0.0" ]; then
  echo "找不到 Android SDK build-tools 34.0.0（当前: $SDK）。请设置 ANDROID_HOME" >&2; exit 1
fi
BT="$SDK/build-tools/34.0.0"
PLATFORM="$SDK/platforms/android-34/android.jar"

# 3) 版本号：实际以 AndroidManifest.xml 里的 versionCode/versionName 为准
VERSION_NAME="${VERSION_NAME:-2.8}"
VERSION_CODE="${VERSION_CODE:-9}"

rm -rf build dist && mkdir -p build/gen build/classes build/dex dist

echo "[1/5] aapt2 compile"
"$BT/aapt2" compile --dir res -o build/res.zip

echo "[2/5] aapt2 link"
"$BT/aapt2" link -o build/app-unsigned.apk -I "$PLATFORM" \
  --manifest AndroidManifest.xml --java build/gen \
  --min-sdk-version 30 --target-sdk-version 34 \
  --version-code "$VERSION_CODE" --version-name "$VERSION_NAME" \
  --auto-add-overlay build/res.zip

echo "[3/5] javac"
find src build/gen -name '*.java' > build/sources.txt
javac -encoding UTF-8 -source 11 -target 11 -nowarn -classpath "$PLATFORM" -d build/classes @build/sources.txt

echo "[4/5] d8 + package"
(cd build/classes && jar cf ../classes.jar .)
"$BT/d8" --release --lib "$PLATFORM" --min-api 30 --output build/dex build/classes.jar
(cd build/dex && zip -q -u ../app-unsigned.apk classes.dex)
"$BT/zipalign" -f 4 build/app-unsigned.apk build/app-aligned.apk

# 本地没有签名密钥就生成一把（口令仅用于个人侧载调试，公开仓库不提交密钥）
if [ ! -f keystore.jks ]; then
  keytool -genkeypair -keystore keystore.jks -alias abroller -keyalg RSA -keysize 2048 \
    -validity 10000 -storepass android -keypass android -dname "CN=AbRollerCounter, O=personal, C=CN" >/dev/null 2>&1
fi

echo "[5/5] sign"
"$BT/apksigner" sign --ks keystore.jks --ks-pass pass:android --key-pass pass:android \
  --out dist/AbRollerCounter.apk build/app-aligned.apk
"$BT/apksigner" verify --print-certs dist/AbRollerCounter.apk | head -3
ls -lh dist/AbRollerCounter.apk
