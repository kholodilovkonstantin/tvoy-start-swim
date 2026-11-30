# Создаёт ключ подписи приложения для магазинов (RuStore, Google Play и др.). Запускается ОДИН раз.
# Результат — папка «ключ подписи» рядом с папкой проекта (в репозиторий не попадает):
#   tvoy-start-swim-release.p12     — сам ключ. Храните копию в надёжном месте: без него нельзя выпускать обновления;
#   SIGNING_KEYSTORE_BASE64.txt     — ключ в текстовом виде для секрета GitHub;
#   SIGNING_STORE_PASSWORD.txt      — пароль для секрета GitHub.
param([string]$OutDir = (Join-Path $PSScriptRoot '..\..\ключ подписи'))
$ErrorActionPreference = 'Stop'

New-Item -ItemType Directory -Force $OutDir | Out-Null
$OutDir = (Resolve-Path $OutDir).Path
$pfx = Join-Path $OutDir 'tvoy-start-swim-release.p12'
if (Test-Path $pfx) {
    throw "Ключ уже создан: $pfx. Новый не нужен — магазин не примет обновления, подписанные другим ключом."
}

# Случайный пароль из 24 символов (без похожих букв и цифр)
$alphabet = [char[]]'ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789'
$bytes = New-Object byte[] 24
[Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
$pw = -join ($bytes | ForEach-Object { $alphabet[$_ % $alphabet.Length] })

# Сертификат на 30 лет (магазины требуют срок действия дольше 2033 года)
$cert = New-SelfSignedCertificate -Subject 'CN=Tvoy Start Swim, O=Tvoy Start, C=RU' -FriendlyName 'tvoystartswim' `
    -KeyAlgorithm RSA -KeyLength 2048 -HashAlgorithm SHA256 -KeyExportPolicy Exportable `
    -NotAfter (Get-Date).AddYears(30) -CertStoreLocation 'Cert:\CurrentUser\My'
try {
    $secure = ConvertTo-SecureString $pw -AsPlainText -Force
    Export-PfxCertificate -Cert $cert -FilePath $pfx -Password $secure -CryptoAlgorithmOption AES256_SHA256 | Out-Null
} finally {
    Remove-Item "Cert:\CurrentUser\My\$($cert.Thumbprint)" -DeleteKey
}

[IO.File]::WriteAllText((Join-Path $OutDir 'SIGNING_KEYSTORE_BASE64.txt'), [Convert]::ToBase64String([IO.File]::ReadAllBytes($pfx)))
[IO.File]::WriteAllText((Join-Path $OutDir 'SIGNING_STORE_PASSWORD.txt'), $pw)

Write-Host ''
Write-Host "Готово. Ключ и файлы для секретов GitHub — в папке:" -ForegroundColor Green
Write-Host "  $OutDir"
Write-Host 'Сохраните копию папки на флешку или в облако. Никому не пересылайте пароль и ключ.'
Invoke-Item $OutDir
