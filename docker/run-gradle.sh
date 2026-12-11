#!/usr/bin/env bash
# Runs Gradle in the container (as root) for the given task(s), copies APKs to
# build-output/, then restores host ownership of everything it created.
set -uo pipefail
cd /src/slopstream

if [ ! -f keystore/debug.keystore ]; then
    echo ">> generating stable debug keystore (keystore/debug.keystore)"
    mkdir -p keystore
    keytool -genkeypair -keystore keystore/debug.keystore -storepass android -keypass android \
        -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 \
        -dname "CN=Android Debug,O=Android,C=US"
fi

echo ">> gradle $*"
gradle --no-daemon "$@"
status=$?

if [[ "$*" == *assembleDebug* && -f app/build/outputs/apk/debug/app-debug.apk ]]; then
    mkdir -p build-output
    cp -fv app/build/outputs/apk/debug/app-debug.apk build-output/slopstream-debug.apk
fi
if [[ "$*" == *assembleRelease* ]]; then
    mkdir -p build-output
    # Only this build's APK: an old signed one next to a new unsigned one misleads.
    rm -f build-output/slopstream-release.apk build-output/slopstream-release-unsigned.apk build-output/slopstream-release-mapping.txt
    if [ -f app/build/outputs/apk/release/app-release.apk ]; then
        cp -fv app/build/outputs/apk/release/app-release.apk build-output/slopstream-release.apk
        cp -fv app/build/outputs/mapping/release/mapping.txt build-output/slopstream-release-mapping.txt 2>/dev/null || true
    elif [ -f app/build/outputs/apk/release/app-release-unsigned.apk ]; then
        cp -fv app/build/outputs/apk/release/app-release-unsigned.apk build-output/slopstream-release-unsigned.apk
        echo ">> unsigned: Android will not install it. Run 'make keystore' once (it also connects an existing key), then 'make release' again." >&2
    fi
fi

owner="$(stat -c '%u:%g' . 2>/dev/null || echo '')"
if [[ -n "$owner" ]]; then
    for d in .gradle .kotlin build build-output keystore */build */.gradle; do
        [ -e "$d" ] && chown -R "$owner" "$d" 2>/dev/null || true
    done
fi
exit $status
