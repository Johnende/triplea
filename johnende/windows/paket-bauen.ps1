# Baut das portable Windows-Paket (TripleA.exe + bin\triplea.jar + assets + runtime) als Ordner
# und ZIP unter build\windows\. Mit -Installieren wird der Ordner zusätzlich nach C:\TripleA kopiert
# (Spielstände und Karten liegen in %USERPROFILE%\triplea und bleiben unberührt).
param(
    # JDK 25 zum Bauen (Gradle)
    [string]$JavaHome = $(if ($env:JAVA_HOME) { $env:JAVA_HOME } else { 'C:\Program Files\JetBrains\PhpStorm 2026.1.4\jbr' }),
    # Java-Laufzeit, die ins Paket kommt (muss javaw.exe unter bin\ haben)
    [string]$Runtime = 'C:\TripleA\runtime',
    # MinGW-w64 für den Starter TripleA.exe (z. B. aus Strawberry Perl)
    [string]$MingwBin = 'C:\Strawberry\c\bin',
    [switch]$Installieren,
    [string]$Ziel = 'C:\TripleA'
)
$ErrorActionPreference = 'Stop'
$repo = (Resolve-Path "$PSScriptRoot\..\..").Path
$here = $PSScriptRoot
$out = Join-Path $repo 'build\windows'
$pkg = Join-Path $out 'TripleA'

if (-not (Test-Path "$Runtime\bin\javaw.exe")) { throw "Keine Java-Laufzeit unter $Runtime" }

# 1. Spiel bauen
$env:JAVA_HOME = $JavaHome
Push-Location $repo
try {
    # Hinweise des Compilers auf stderr sind keine Fehler: nur der Exit-Code zählt
    $ErrorActionPreference = 'Continue'
    & .\gradlew.bat :game-headed:shadowJar --console=plain 2>&1 | ForEach-Object { "$_" }
    $ErrorActionPreference = 'Stop'
    if ($LASTEXITCODE -ne 0) { throw 'Gradle-Build fehlgeschlagen' }
} finally { Pop-Location }
$headed = Join-Path $repo 'game-app\game-headed'
$jar = Get-ChildItem "$headed\build\libs" -Filter 'game-headed-*.jar' |
    Sort-Object LastWriteTime -Descending | Select-Object -First 1
if (-not $jar) { throw 'shadowJar nicht gefunden' }

# 2. Starter TripleA.exe bauen (mit Icon aus den Spiel-Assets)
$tmp = Join-Path $out 'starter'
if (Test-Path $tmp) { Remove-Item $tmp -Recurse -Force }
New-Item -ItemType Directory $tmp | Out-Null
$icons = "$headed\build\assets\icons"
$sizes = 16, 32, 48, 256
$pngs = $sizes | ForEach-Object { [IO.File]::ReadAllBytes("$icons\triplea_icon_$($_)_$($_).png") }
$ico = New-Object IO.MemoryStream
$w = New-Object IO.BinaryWriter $ico
$w.Write([uint16]0); $w.Write([uint16]1); $w.Write([uint16]$sizes.Count)
$offset = 6 + 16 * $sizes.Count
for ($i = 0; $i -lt $sizes.Count; $i++) {
    $s = if ($sizes[$i] -ge 256) { 0 } else { $sizes[$i] }
    $w.Write([byte]$s); $w.Write([byte]$s); $w.Write([byte]0); $w.Write([byte]0)
    $w.Write([uint16]1); $w.Write([uint16]32); $w.Write([uint32]$pngs[$i].Length); $w.Write([uint32]$offset)
    $offset += $pngs[$i].Length
}
$pngs | ForEach-Object { $w.Write($_) }
[IO.File]::WriteAllBytes("$tmp\triplea.ico", $ico.ToArray())
'1 ICON "triplea.ico"' | Set-Content "$tmp\launcher.rc" -Encoding ascii
Copy-Item "$here\launcher.c" $tmp
$env:PATH = "$MingwBin;$env:PATH"
Push-Location $tmp
try {
    & "$MingwBin\windres.exe" launcher.rc -O coff -o launcher.res
    if ($LASTEXITCODE -ne 0) { throw 'windres fehlgeschlagen' }
    & "$MingwBin\gcc.exe" -O2 -municode -mwindows launcher.c launcher.res -o TripleA.exe
    if ($LASTEXITCODE -ne 0) { throw 'gcc fehlgeschlagen' }
} finally { Pop-Location }

# 3. Paketordner zusammenstellen
if (Test-Path $pkg) { Remove-Item $pkg -Recurse -Force }
New-Item -ItemType Directory "$pkg\bin" | Out-Null
Copy-Item "$tmp\TripleA.exe" $pkg
Copy-Item "$headed\.triplea-root" $pkg
Copy-Item "$here\LIESMICH.txt" $pkg
Copy-Item $jar.FullName "$pkg\bin\triplea.jar"
# OpenCV bringt Bibliotheken für alle Systeme mit (~260 MB); im Windows-Paket reicht Windows x64
Add-Type -AssemblyName System.IO.Compression, System.IO.Compression.FileSystem
$zipJar = [IO.Compression.ZipFile]::Open("$pkg\bin\triplea.jar", 'Update')
try {
    $fremd = @($zipJar.Entries |
        Where-Object { $_.FullName -match '^nu/pattern/opencv/(linux|osx|windows/x86_32)/' })
    foreach ($eintrag in $fremd) { $eintrag.Delete() }
} finally { $zipJar.Dispose() }
Copy-Item "$headed\build\assets" "$pkg\assets" -Recurse
Copy-Item $Runtime "$pkg\runtime" -Recurse

$zip = Join-Path $out 'TripleA-Windows.zip'
if (Test-Path $zip) { Remove-Item $zip -Force }
Compress-Archive -Path $pkg -DestinationPath $zip
Write-Host "Paket: $pkg"
Write-Host "ZIP:   $zip"

if ($Installieren) {
    if (Get-Process javaw, java -ErrorAction SilentlyContinue | Where-Object { $_.Path -like "$Ziel\*" }) {
        throw "TripleA läuft noch aus $Ziel - bitte erst beenden."
    }
    foreach ($teil in 'TripleA.exe', '.triplea-root', 'LIESMICH.txt', 'bin', 'assets') {
        if (Test-Path "$Ziel\$teil") { Remove-Item "$Ziel\$teil" -Recurse -Force }
        Copy-Item "$pkg\$teil" $Ziel -Recurse
    }
    if (-not (Test-Path "$Ziel\runtime")) { Copy-Item "$pkg\runtime" $Ziel -Recurse }
    Write-Host "Installiert nach $Ziel"
}
