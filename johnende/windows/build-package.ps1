# Builds the portable Windows package (TripleA.exe + bin\triplea.jar + assets + runtime) as a folder
# and a ZIP in build\windows\. With -Install the folder is also copied to C:\TripleA (saved games and
# maps live in %USERPROFILE%\triplea and are not touched).
#
# Without arguments the script finds what it needs:
#   JDK 25:  JAVA_HOME, the JBR of a JetBrains IDE, C:\Tools\jdk25, Eclipse Adoptium
#   Runtime: C:\TripleA\runtime, otherwise one is cut from the JDK with jlink (build\windows\runtime)
#   MinGW:   gcc on the PATH, Strawberry Perl, WinLibs from winget
param(
    # JDK 25 for the build (Gradle)
    [string]$JavaHome,
    # Java runtime that goes into the package (must contain bin\javaw.exe)
    [string]$Runtime,
    # MinGW-w64 for the launcher TripleA.exe (folder with gcc.exe and windres.exe)
    [string]$MingwBin,
    [switch]$Install,
    [string]$Target = 'C:\TripleA'
)
$ErrorActionPreference = 'Stop'
$repo = (Resolve-Path "$PSScriptRoot\..\..").Path
$here = $PSScriptRoot
$out = Join-Path $repo 'build\windows'
$pkg = Join-Path $out 'TripleA'

function Test-Jdk25([string]$folder) {
    $release = Join-Path $folder 'release'
    (Test-Path "$folder\bin\javac.exe") -and (Test-Path $release) -and
        (Select-String -Path $release -Pattern '^JAVA_VERSION="25[."]' -Quiet)
}

if (-not $JavaHome) {
    $candidates = @($env:JAVA_HOME) +
        @(Get-ChildItem 'C:\Program Files\JetBrains\*\jbr' -Directory -ErrorAction SilentlyContinue |
            Sort-Object FullName -Descending | ForEach-Object FullName) +
        @('C:\Tools\jdk25') +
        @(Get-ChildItem 'C:\Program Files\Eclipse Adoptium\jdk-25*' -Directory -ErrorAction SilentlyContinue |
            Sort-Object FullName -Descending | ForEach-Object FullName)
    $JavaHome = $candidates | Where-Object { $_ -and (Test-Jdk25 $_) } | Select-Object -First 1
    if (-not $JavaHome) { throw 'No JDK 25 found. Pass it with -JavaHome.' }
}
Write-Host "JDK:     $JavaHome"

if (-not $MingwBin) {
    $gcc = Get-Command gcc.exe -ErrorAction SilentlyContinue | Select-Object -First 1
    $candidates = @($(if ($gcc) { Split-Path $gcc.Source })) +
        @('C:\Strawberry\c\bin') +
        @(Get-ChildItem "$env:LOCALAPPDATA\Microsoft\WinGet\Packages\BrechtSanders.WinLibs*\mingw64\bin" -Directory -ErrorAction SilentlyContinue |
            ForEach-Object FullName)
    $MingwBin = $candidates | Where-Object { $_ -and (Test-Path "$_\gcc.exe") -and (Test-Path "$_\windres.exe") } |
        Select-Object -First 1
    if (-not $MingwBin) {
        throw 'No MinGW-w64 found (e.g. winget install BrechtSanders.WinLibs.POSIX.UCRT). Pass it with -MingwBin.'
    }
}
Write-Host "MinGW:   $MingwBin"

if (-not $Runtime) {
    $Runtime = 'C:\TripleA\runtime'
    if (-not (Test-Path "$Runtime\bin\javaw.exe")) {
        # cut a runtime without developer tools from the JDK (once, reused afterwards)
        $Runtime = Join-Path $out 'runtime'
        if (-not (Test-Path "$Runtime\bin\javaw.exe")) {
            if (Test-Path $Runtime) { Remove-Item $Runtime -Recurse -Force }
            $modules = (& "$JavaHome\bin\java.exe" --list-modules) | ForEach-Object { ($_ -split '@')[0] } |
                Where-Object { $_ -notmatch '^jdk\.(jcmd|jconsole|jdeps|jlink|jpackage|jshell|javadoc|jdi|jdwp|hotspot\.agent|compiler|editpad|internal\.(ed|jshell|opt|le))' }
            # jlink warns on stderr (incubator modules): only the exit code counts
            $ErrorActionPreference = 'Continue'
            & "$JavaHome\bin\jlink.exe" --add-modules ($modules -join ',') --strip-debug --no-man-pages `
                --no-header-files --output $Runtime 2>&1 | ForEach-Object { "$_" }
            $ErrorActionPreference = 'Stop'
            if ($LASTEXITCODE -ne 0) { throw 'jlink failed' }
        }
    }
}
if (-not (Test-Path "$Runtime\bin\javaw.exe")) { throw "No Java runtime in $Runtime" }
Write-Host "Runtime: $Runtime"

# 1. Build the game
$env:JAVA_HOME = $JavaHome
Push-Location $repo
try {
    # compiler notes on stderr are no errors: only the exit code counts
    $ErrorActionPreference = 'Continue'
    & .\gradlew.bat :game-headed:shadowJar --console=plain 2>&1 | ForEach-Object { "$_" }
    $ErrorActionPreference = 'Stop'
    if ($LASTEXITCODE -ne 0) { throw 'Gradle build failed' }
} finally { Pop-Location }
$headed = Join-Path $repo 'game-app\game-headed'
$jar = Get-ChildItem "$headed\build\libs" -Filter 'game-headed-*.jar' |
    Sort-Object LastWriteTime -Descending | Select-Object -First 1
if (-not $jar) { throw 'shadowJar not found' }

# 2. Build the launcher TripleA.exe (with the icon from the game assets)
$tmp = Join-Path $out 'launcher'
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
    if ($LASTEXITCODE -ne 0) { throw 'windres failed' }
    & "$MingwBin\gcc.exe" -O2 -municode -mwindows launcher.c launcher.res -o TripleA.exe
    if ($LASTEXITCODE -ne 0) { throw 'gcc failed' }
} finally { Pop-Location }

# 3. Assemble the package folder
if (Test-Path $pkg) { Remove-Item $pkg -Recurse -Force }
New-Item -ItemType Directory "$pkg\bin" | Out-Null
Copy-Item "$tmp\TripleA.exe" $pkg
Copy-Item "$headed\.triplea-root" $pkg
# the players' readme stays German, like the rest of what players read
Copy-Item "$here\LIESMICH.txt" $pkg
Copy-Item $jar.FullName "$pkg\bin\triplea.jar"
# OpenCV brings native libraries for all systems (~260 MB); the Windows package needs Windows x64 only
Add-Type -AssemblyName System.IO.Compression, System.IO.Compression.FileSystem
$zipJar = [IO.Compression.ZipFile]::Open("$pkg\bin\triplea.jar", 'Update')
try {
    $otherSystems = @($zipJar.Entries |
        Where-Object { $_.FullName -match '^nu/pattern/opencv/(linux|osx|windows/x86_32)/' })
    foreach ($entry in $otherSystems) { $entry.Delete() }
} finally { $zipJar.Dispose() }
Copy-Item "$headed\build\assets" "$pkg\assets" -Recurse
Copy-Item $Runtime "$pkg\runtime" -Recurse

$zip = Join-Path $out 'TripleA-Windows.zip'
if (Test-Path $zip) { Remove-Item $zip -Force }
Compress-Archive -Path $pkg -DestinationPath $zip
Write-Host "Package: $pkg"
Write-Host "ZIP:     $zip"

if ($Install) {
    if (Get-Process javaw, java -ErrorAction SilentlyContinue | Where-Object { $_.Path -like "$Target\*" }) {
        throw "TripleA is still running from $Target - close it first."
    }
    foreach ($part in 'TripleA.exe', '.triplea-root', 'LIESMICH.txt', 'bin', 'assets') {
        if (Test-Path "$Target\$part") { Remove-Item "$Target\$part" -Recurse -Force }
        Copy-Item "$pkg\$part" $Target -Recurse
    }
    if (-not (Test-Path "$Target\runtime")) { Copy-Item "$pkg\runtime" $Target -Recurse }
    Write-Host "Installed to $Target"
}
