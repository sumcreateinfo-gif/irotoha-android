#!/usr/bin/env bash
# AAB にアップロード用の鍵で署名する。使い方：sign.sh <署名なし.aab> <できあがり.aab> <鍵.p12>
# パスワードは環境変数 KEY_PASS から取る。鍵の中身とパスワードは出さない。
set -euo pipefail
in=$1 out=$2 key=$3
opt=(-keystore "$key" -storetype PKCS12 -storepass:env KEY_PASS)
alias=$(keytool -J-Duser.language=en -list -v "${opt[@]}" | tr -d '\r' | sed -n 's/^Alias name: //p')
[ "$(printf '%s\n' "$alias" | grep -c .)" = 1 ] || { echo "鍵が1つではありません"; exit 1; }
jarsigner "${opt[@]}" -sigalg SHA256withRSA -digestalg SHA-256 -signedjar "$out" "$in" "$alias" >/dev/null
kekka=$(jarsigner -J-Duser.language=en -verify "$out")
grep -q '^jar verified' <<<"$kekka" || { echo "署名を確かめられません"; echo "$kekka"; exit 1; }
echo "アップロード鍵の指紋（公開してよい値）"
keytool -J-Duser.language=en -printcert -jarfile "$out" | grep -E 'SHA1:|SHA256:|Valid from'
