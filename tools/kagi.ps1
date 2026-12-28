# アップロード用の署名の鍵を作り、GitHub の秘密に入れる（オーナーが1回だけ動かす）
# 鍵の中身とパスワードは画面にも記録にも出さない。
param(
  [string]$Folder = (Join-Path $env:USERPROFILE 'irotoha-android-kagi'),
  [switch]$Tameshi   # 自動の試験用：パスワードは環境変数 KEY_PASS から取り、GitHub には何も入れない
)
$ErrorActionPreference = 'Stop'
$repo = 'sumcreateinfo-gif/irotoha-android'
$place = 'google-play'
$file = Join-Path $Folder 'irotoha-upload.p12'

function ConvertTo-Plain([Security.SecureString]$s) {
  $p = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($s)
  try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($p) }
  finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($p) }
}
function Set-GitHubSecret([string]$name, [string]$value) {
  $value | gh secret set $name --env $place --repo $repo
  if ($LASTEXITCODE -ne 0) { throw "GitHub に $name を入れられませんでした。鍵のファイルは残っています：$file" }
}

if (Test-Path $file) { throw "鍵はもうあります：$file （上書きしません）" }

if ($Tameshi) {
  $plain = $env:KEY_PASS
} else {
  gh auth status | Out-Null
  if ($LASTEXITCODE -ne 0) { throw 'GitHub に入っていません。' }
  Write-Host ''
  Write-Host '鍵のパスワードを決めてください（半角の英数字と記号）。画面には * だけが出ます。'
  while ($true) {
    $plain = ConvertTo-Plain (Read-Host 'パスワード' -AsSecureString)
    if ($plain -cnotmatch '^[\x21-\x7e]+$') { Write-Host '→ 半角の英数字と記号だけにしてください（空白・全角は使えません）。もう一度どうぞ。'; continue }
    if ($plain.Length -lt 6) { Write-Host '→ 署名の道具が6文字以上を求めます。もう一度どうぞ。'; continue }
    $again = ConvertTo-Plain (Read-Host 'もう一度' -AsSecureString)
    if ($plain -ceq $again) { break }
    Write-Host '→ 2つがちがいます。はじめから入れ直してください。'
  }
}

# 鍵を作る（RSA 4096・30年）
$rsa = New-Object Security.Cryptography.RSACng 4096
$req = New-Object Security.Cryptography.X509Certificates.CertificateRequest(
  'CN=iro to ha upload', $rsa,
  [Security.Cryptography.HashAlgorithmName]::SHA256,
  [Security.Cryptography.RSASignaturePadding]::Pkcs1)
$now = [DateTimeOffset]::UtcNow
$cert = $req.CreateSelfSigned($now.AddDays(-1), $now.AddYears(30))
$bytes = $cert.Export([Security.Cryptography.X509Certificates.X509ContentType]::Pfx, $plain)
New-Item -ItemType Directory -Force $Folder | Out-Null
[IO.File]::WriteAllBytes($file, $bytes)

if ($Tameshi) { Write-Host "試しの鍵を作りました：$file"; exit 0 }

$OutputEncoding = [Text.Encoding]::ASCII
Set-GitHubSecret 'UPLOAD_KEY_B64' ([Convert]::ToBase64String($bytes))
Set-GitHubSecret 'UPLOAD_KEY_PASS' $plain

Write-Host ''
Write-Host 'できました。GitHub の秘密に入りました。'
Write-Host "控え：$file"
Write-Host 'このファイルとパスワードを、パスワード管理に保存してください。保存できたら、このフォルダは消してかまいません。'
Invoke-Item $Folder
