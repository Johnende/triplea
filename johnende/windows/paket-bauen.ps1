# Baut das portable Windows-Paket (TripleA.exe + bin\triplea.jar + assets + runtime) als Ordner
# und ZIP unter build\windows\. Mit -Installieren wird der Ordner zusätzlich nach C:\TripleA kopiert
# (Spielstände und Karten liegen in %USERPROFILE%\triplea und bleiben unberührt).
#
# Ohne Angaben sucht das Skript selbst:
#   JDK 25:   JAVA_HOME, JBR einer JetBrains-IDE, C:\Tools\jdk25, Eclipse Adoptium
#   Laufzeit: C:\TripleA\runtime, sonst wird sie mit jlink aus dem JDK gebaut (build\windows\runtime)
#   MinGW:    gcc im PATH, Strawberry Perl, WinLibs aus winget
param(
    # JDK 25 zum Bauen (Gradle)
    [string]$JavaHome,
    # Java-Laufzeit, die ins Paket kommt (muss javaw.exe unter bin\ haben)
    [string]$Runtime,
    # MinGW-w64 für den Starter TripleA.exe (Ordner mit gcc.exe und windres.exe)
    [string]$MingwBin,
    [switch]$Installieren,
    [string]$Ziel = 'C:\TripleA'
)
$ErrorActionPreference = 'Stop'
$repo = (Resolve-Path "$PSScriptRoot\..\..").Path
$here = $PSScriptRoot
$out = Join-Path $repo 'build\windows'
$pkg = Join-Path $out 'TripleA'

function Test-Jdk25([string]$ordner) {
    $release = Join-Path $ordner 'release'
    (Test-Path "$ordner\bin\javac.exe") -and (Test-Path $release) -and
        (Select-String -Path $release -Pattern '^JAVA_VERSION="25[."]' -Quiet)
}

if (-not $JavaHome) {
    $kandidaten = @($env:JAVA_HOME) +
        @(Get-ChildItem 'C:\Program Files\JetBrains\*\jbr' -Directory -ErrorAction SilentlyContinue |
            Sort-Object FullName -Descending | ForEach-Object FullName) +
        @('C:\Tools\jdk25') +
        @(Get-ChildItem 'C:\Program Files\Eclipse Adoptium\jdk-25*' -Directory -ErrorAction SilentlyContinue |
            Sort-Object FullName -Descending | ForEach-Object FullName)
    $JavaHome = $kandidaten | Where-Object { $_ -and (Test-Jdk25 $_) } | Select-Object -First 1
    if (-not $JavaHome) { throw 'Kein JDK 25 gefunden. Bitte mit -JavaHome angeben.' }
}
Write-Host "JDK:      $JavaHome"

if (-not $MingwBin) {
    $gcc = Get-Command gcc.exe -ErrorAction SilentlyContinue | Select-Object -First 1
    $kandidaten = @($(if ($gcc) { Split-Path $gcc.Source })) +
        @('C:\Strawberry\c\bin') +
        @(Get-ChildItem "$env:LOCALAPPDATA\Microsoft\WinGet\Packages\BrechtSanders.WinLibs*\mingw64\bin" -Directory -ErrorAction SilentlyContinue |
            ForEach-Object FullName)
    $MingwBin = $kandidaten | Where-Object { $_ -and (Test-Path "$_\gcc.exe") -and (Test-Path "$_\windres.exe") } |
        Select-Object -First 1
    if (-not $MingwBin) {
        throw 'Kein MinGW-w64 gefunden (z. B. winget install BrechtSanders.WinLibs.POSIX.UCRT). Bitte mit -MingwBin angeben.'
    }
}
Write-Host "MinGW:    $MingwBin"

if (-not $Runtime) {
    $Runtime = 'C:\TripleA\runtime'
    if (-not (Test-Path "$Runtime\bin\javaw.exe")) {
        # Laufzeit ohne Entwicklerwerkzeuge aus dem JDK schneiden (einmal, danach wiederverwendet)
        $Runtime = Join-Path $out 'runtime'
        if (-not (Test-Path "$Runtime\bin\javaw.exe")) {
            if (Test-Path $Runtime) { Remove-Item $Runtime -Recurse -Force }
            $module = (& "$JavaHome\bin\java.exe" --list-modules) | ForEach-Object { ($_ -split '@')[0] } |
                Where-Object { $_ -notmatch '^jdk\.(jcmd|jconsole|jdeps|jlink|jpackage|jshell|javadoc|jdi|jdwp|hotspot\.agent|compiler|editpad|internal\.(ed|jshell|opt|le))' }
            # jlink warnt auf stderr (Inkubator-Module): nur der Exit-Code zählt
            $ErrorActionPreference = 'Continue'
            & "$JavaHome\bin\jlink.exe" --add-modules ($module -join ',') --strip-debug --no-man-pages `
                --no-header-files --output $Runtime 2>&1 | ForEach-Object { "$_" }
            $ErrorActionPreference = 'Stop'
            if ($LASTEXITCODE -ne 0) { throw 'jlink fehlgeschlagen' }
        }
    }
}
if (-not (Test-Path "$Runtime\bin\javaw.exe")) { throw "Keine Java-Laufzeit unter $Runtime" }
Write-Host "Laufzeit: $Runtime"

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
