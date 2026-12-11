#!/usr/bin/env bash
# The release signing key (make keystore), in one of two ways:
#
#  - No key yet: creates keystore/release.jks, keystore/release.jks.base64 for the
#    RELEASE_KEYSTORE_BASE64 secret, and the git-ignored keystore.properties that signs
#    local `make release` builds.
#  - A key already in keystore/ (the one GitHub releases are signed with): asks its
#    password, checks that it opens the key, and writes keystore.properties for it.
#
# Never replaces a key: installed copies only accept updates signed with the same one.
set -euo pipefail
cd /src/slopstream

ks=keystore/release.jks
alias=slopstream

# apksigner's format (lowercase, no colons), as the release log prints it.
fingerprint() {
    keytool -list -v -keystore "$ks" -alias "$alias" -storepass:env KS_PASS \
        | sed -n 's/^\s*SHA256: //p' | head -1 | tr -d ':' | tr 'A-F' 'a-f'
}

# keystore.properties is a Java properties file: a backslash must be written \\.
write_properties() {
    local escaped="${KS_PASS//\\/\\\\}"
    ( umask 077
      printf 'storeFile=%s\nstorePassword=%s\nkeyAlias=%s\nkeyPassword=%s\n' "$ks" "$escaped" "$alias" "$escaped" > keystore.properties )
}

give_back() {
    local owner
    owner="$(stat -c '%u:%g' . 2>/dev/null || echo '')"
    [ -n "$owner" ] && chown -R "$owner" keystore keystore.properties 2>/dev/null || true
}

if [ -e "$ks" ]; then
    if [ -e keystore.properties ]; then
        echo "$ks and keystore.properties are both here: make release already signs with your key."
        exit 0
    fi
    echo "$ks exists (the key your releases are signed with); connecting it for local builds."
    read -rsp "Its password: " pass; echo
    export KS_PASS="$pass"
    if ! keytool -list -keystore "$ks" -alias "$alias" -storepass:env KS_PASS > /dev/null 2>&1; then
        echo "That password does not open $ks (alias $alias). Nothing written." >&2
        exit 1
    fi
    write_properties
    sha=$(fingerprint)
    give_back
    cat <<MSG

Wrote keystore.properties (git-ignored): make release now signs with $ks.

Certificate SHA-256 (must match the one the GitHub release log prints, and the one
Obtainium pinned; a different value means this is not the key your installs trust):
  $sha
MSG
    exit 0
fi

read -rsp "New keystore password (12+ characters): " pass; echo
read -rsp "Repeat it: " again; echo
[ "$pass" = "$again" ] || { echo "Passwords differ." >&2; exit 1; }
[ "${#pass}" -ge 12 ] || { echo "Use at least 12 characters." >&2; exit 1; }
export KS_PASS="$pass"

mkdir -p keystore
keytool -genkeypair -keystore "$ks" -storetype PKCS12 -alias "$alias" \
    -keyalg RSA -keysize 4096 -validity 10000 -dname "CN=Slopstream Release" \
    -storepass:env KS_PASS -keypass:env KS_PASS 2>/dev/null
base64 -w0 "$ks" > "$ks.base64"
chmod 600 "$ks" "$ks.base64"
[ -e keystore.properties ] || write_properties
sha=$(fingerprint)
give_back

cat <<MSG

Created $ks (alias $alias) and keystore.properties (local signing; both
git-ignored). Back the keystore and its password up somewhere safe now:
losing them means everyone must uninstall to get updates.

GitHub > this repo > Settings > Secrets and variables > Actions:
  RELEASE_KEYSTORE_BASE64    contents of $ks.base64 (delete that file afterwards)
  RELEASE_KEYSTORE_PASSWORD  the password you just chose
  RELEASE_KEY_ALIAS          $alias
  RELEASE_KEY_PASSWORD       the same password

Certificate SHA-256 (release logs print the same; Obtainium pins it):
  $sha
MSG
