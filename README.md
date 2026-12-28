# 色と葉占い（iro to ha）Android アプリの外枠

Capacitor 9。中身は https://irotoha.com を読みます。

- 組み立ての確かめ：Actions の「Android の build を確かめる」
- ストアに出す形：Actions の「署名した AAB を作る」（署名の鍵は `tools/kagi.ps1` で1回だけ作り、GitHub の環境 google-play の秘密に入れる）
- アイコンの作り直し：`python assets/make_icons.py`
- 署名の鍵・秘密の値は、このリポジトリに入れません
