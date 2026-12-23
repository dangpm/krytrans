#!/bin/bash
# Chạy MỘT lần: tạo chứng chỉ tự ký trong keychain riêng để quyền Trợ năng không mất sau mỗi lần build.
set -euo pipefail
KC="$HOME/Library/Keychains/quicktranslate-signing.keychain-db"
[ -e "$KC" ] && { echo "Đã có $KC, không tạo lại."; exit 0; }
T=$(mktemp -d); trap 'rm -rf "$T"' EXIT; umask 077
PW=$(/usr/bin/openssl rand -hex 24)
cat > "$T/c.cnf" <<'C'
[req]
distinguished_name=dn
x509_extensions=v3
prompt=no
[dn]
CN=Quick Translate Local Signing
[v3]
basicConstraints=critical,CA:false
keyUsage=critical,digitalSignature
extendedKeyUsage=critical,codeSigning
C
/usr/bin/openssl req -x509 -newkey rsa:2048 -nodes -days 3650 -config "$T/c.cnf" -keyout "$T/k.pem" -out "$T/c.pem" 2>/dev/null
P12=$(/usr/bin/openssl rand -hex 12)
/usr/bin/openssl pkcs12 -export -inkey "$T/k.pem" -in "$T/c.pem" -out "$T/i.p12" -passout "pass:$P12"
security create-keychain -p "$PW" "$KC"
security set-keychain-settings "$KC"
security unlock-keychain -p "$PW" "$KC"
security import "$T/i.p12" -k "$KC" -P "$P12" -T /usr/bin/codesign >/dev/null
security set-key-partition-list -S apple-tool:,apple: -s -k "$PW" "$KC" >/dev/null
security add-generic-password -U -a quicktranslate -s quicktranslate-signing -w "$PW"
echo "Đã tạo chứng chỉ ký."
