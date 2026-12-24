# Creates the permanent signing key of Genzura. Run it once. You choose the password; it is never saved by this script.
param([string]$Folder = "$HOME\Genzura-signing")
$ErrorActionPreference = 'Stop'
$key = Join-Path $Folder 'genzura.jks'
if (Test-Path $key) { Write-Host "A key already exists: $key"; Write-Host "Nothing was changed. Replacing it would stop updates for everyone."; exit 1 }

$keytool = @("$env:JAVA_HOME\bin\keytool.exe", "$env:ProgramFiles\Android\Android Studio\jbr\bin\keytool.exe") | Where-Object { Test-Path $_ } | Select-Object -First 1
if (-not $keytool) { Write-Host 'Android Studio (keytool) was not found.'; exit 1 }

New-Item -ItemType Directory -Force $Folder | Out-Null
Write-Host 'Choose a strong password (at least 12 characters). Nothing is shown while you type.'
& $keytool -genkeypair -keystore $key -storetype PKCS12 -alias genzura -keyalg RSA -keysize 4096 -validity 10950 -dname 'CN=Genzura, C=RW'
if ($LASTEXITCODE -ne 0 -or -not (Test-Path $key)) { Write-Host 'The key was not created. Run the command again.'; exit 1 }

[Convert]::ToBase64String([IO.File]::ReadAllBytes($key)) | Set-Clipboard
Write-Host ''
Write-Host "Done. Your key: $key"
Write-Host 'Its text form is copied, ready to paste into the GitHub secret GENZURA_KEYSTORE_BASE64.'
Write-Host 'Back up the key file AND the password in two safe places. If you lose either, you cannot update the app.'
