# Brings new versions of the original TripleA (github.com/triplea-game/triplea) into the fork.
# Workflow and rules: johnende/UPSTREAM.md
#
#   .\johnende\tools\update-from-upstream.ps1 -Preview
#       Shows what is new upstream, which files would conflict and which new English texts arrive.
#       Changes nothing.
#   .\johnende\tools\update-from-upstream.ps1
#       Creates the branch upstream-YYYY-MM-DD, merges upstream into it, then checks translations,
#       formatting, PMD and tests. Stops at conflicts and says what to do.
#   .\johnende\tools\update-from-upstream.ps1 -ChecksOnly
#       Only the checks, e.g. after conflicts were resolved and committed by hand.
#
# Never pushes and never changes main.
param(
    [switch]$Preview,
    [switch]$ChecksOnly,
    # check translations, but skip Gradle (formatting, PMD, tests)
    [switch]$SkipGradle
)
$ErrorActionPreference = 'Stop'
$repo = (Resolve-Path "$PSScriptRoot\..\..").Path
Set-Location $repo
$upstreamUrl = 'https://github.com/triplea-game/triplea.git'
# modules the fork changes, plus the AI (built on game-core)
$modules = 'java-extras', 'swing-lib', 'game-core', 'game-headed', 'ai'

# Runs a program and returns its exit code. Its messages on stderr (git, Gradle) are not treated as
# PowerShell errors; Windows PowerShell 5.1 would otherwise stop when the output is redirected.
function Invoke-Program([string]$program, [string[]]$arguments) {
    $ErrorActionPreference = 'Continue'
    & $program @arguments 2>&1 | ForEach-Object { "$_" } | Out-Host
    return $LASTEXITCODE
}

function Invoke-Git {
    if ((Invoke-Program git $args) -ne 0) { throw "git $($args -join ' ') failed" }
}

function Initialize-Upstream {
    if (-not ((git remote) -contains 'upstream')) {
        Invoke-Git remote add upstream $upstreamUrl
    }
    # fetch main only, never push there
    Invoke-Git config remote.upstream.fetch '+refs/heads/main:refs/remotes/upstream/main'
    Invoke-Git remote set-url --push upstream 'DISABLED--read-only'
    # remember resolved conflicts and apply them again by itself next time
    Invoke-Git config rerere.enabled true
    Invoke-Git config rerere.autoupdate true
}

# Lines upstream added between $from and $to that look like an English UI text without
# Texts.t(...) (a hint, not a complete list).
function Get-NewTexts([string]$from, [string]$to) {
    $file = ''
    $found = @()
    foreach ($line in (git diff --unified=0 $from $to -- 'game-app/*/src/main/java/*.java' 'lib/swing-lib/src/main/java/*.java')) {
        if ($line -like '+++ b/*') { $file = $line.Substring(6); continue }
        if (-not $line.StartsWith('+') -or $line.StartsWith('+++')) { continue }
        $code = $line.Substring(1).Trim()
        if ($code -match '^(//|\*|/\*|@)' -or $code -match 'Texts\.t\(|SwingTexts\.t\(|log\.|Exception\(|assert|Preconditions') { continue }
        if ($code -match '"[A-Z][^"]*\s[^"]*"') {
            $found += '  ' + ($file -replace '^.*/src/main/java/', '') + ': ' + $code
        }
    }
    $found
}

function Invoke-Checks {
    Write-Host ''
    Write-Host '== Translations (johnende/tools/check_translations.py) =='
    $translationsOk = (Invoke-Program python '-X', 'utf8', 'johnende/tools/check_translations.py') -eq 0
    if ($SkipGradle) {
        return $translationsOk
    }
    Write-Host ''
    Write-Host '== Formatting, PMD and tests (Gradle) =='
    $jdk = @($env:JAVA_HOME, 'C:\Tools\jdk25') +
        @(Get-ChildItem 'C:\Program Files\JetBrains\*\jbr', 'C:\Program Files\Eclipse Adoptium\jdk-25*' -Directory -ErrorAction SilentlyContinue |
            ForEach-Object FullName) |
        Where-Object { $_ -and (Test-Path "$_\release") -and (Select-String -Path "$_\release" -Pattern '^JAVA_VERSION="25[."]' -Quiet) } |
        Select-Object -First 1
    if (-not $jdk) { throw 'No JDK 25 found (set JAVA_HOME).' }
    $env:JAVA_HOME = $jdk
    $tasks = foreach ($m in $modules) { ":${m}:spotlessCheck"; ":${m}:pmdMain"; ":${m}:test" }
    $gradleOk = (Invoke-Program "$repo\gradlew.bat" (@('--console=plain', '--continue') + $tasks)) -eq 0
    return $translationsOk -and $gradleOk
}

Initialize-Upstream

if ($ChecksOnly) {
    if (Invoke-Checks) { Write-Host "`nAll checks passed." } else { Write-Host "`nThere are errors, see above."; exit 1 }
    exit 0
}

Write-Host 'Fetching upstream ...'
Invoke-Git fetch upstream --no-tags --quiet
$base = (git merge-base HEAD upstream/main).Trim()
$newCount = [int](git rev-list --count HEAD..upstream/main)
if ($newCount -eq 0) {
    Write-Host 'The fork is up to date with upstream, nothing to merge.'
    exit 0
}

Write-Host "`n$newCount new upstream commits (newest first, at most 30):"
git log --no-decorate --format='  %h %cs %s' -30 HEAD..upstream/main

# preview of the conflicts without touching the working tree or branches
$preview = @(git merge-tree --write-tree --name-only --no-messages HEAD upstream/main)
$conflicts = if ($LASTEXITCODE -eq 1) { @($preview | Select-Object -Skip 1 | Where-Object { $_ }) } else { @() }
$changedByFork = @(git diff --name-only $base HEAD)
$changedByBoth = @(git diff --name-only $base upstream/main) | Where-Object { $changedByFork -contains $_ }
Write-Host "`nFiles changed by both upstream and the fork: $(@($changedByBoth).Count)"
if ($conflicts.Count -gt 0) {
    Write-Host "Of these conflicting on merge ($($conflicts.Count)):"
    $conflicts | ForEach-Object { Write-Host "  $_" }
    Write-Host '(Conflicts resolved before are applied again by git via rerere.)'
} else {
    Write-Host 'No conflicts expected.'
}
$texts = @(Get-NewTexts $base 'upstream/main')
if ($texts.Count -gt 0) {
    Write-Host "`nNew English texts upstream that probably need Texts.t(...) and a CSV row ($($texts.Count)):"
    $texts | Select-Object -First 40 | ForEach-Object { Write-Host $_ }
}

if ($Preview) { exit 0 }

if (git status --porcelain) { throw 'There are uncommitted changes. Commit or stash them first.' }
$branch = 'upstream-' + (Get-Date -Format 'yyyy-MM-dd')
$suffix = 2
while (git branch --list $branch) { $branch = 'upstream-' + (Get-Date -Format 'yyyy-MM-dd') + "-$suffix"; $suffix++ }
Invoke-Git switch --quiet -c $branch
Write-Host "`nCreated branch $branch, merging upstream ..."
$merge = Invoke-Program git 'merge', '--no-ff', '--no-edit', '-m', "Merge upstream TripleA ($newCount commits)", 'upstream/main'
if ($merge -ne 0) {
    $unresolved = @(git diff --name-only --diff-filter=U)
    if ($unresolved.Count -eq 0) {
        # rerere resolved all conflicts with earlier resolutions
        Invoke-Git commit --no-edit
    } else {
        Write-Host "`nConflicts in $($unresolved.Count) files:"
        $unresolved | ForEach-Object { Write-Host "  $_" }
        Write-Host @"

Next steps (rules in johnende/UPSTREAM.md):
  1. In every file resolve the parts between <<<<<<< and >>>>>>>:
     take upstream's code, then put the fork's addition (Texts.t(...), own call) back in.
  2. git add <file>   for every resolved file, then   git commit --no-edit
  3. .\johnende\tools\update-from-upstream.ps1 -ChecksOnly
To abort and undo everything:   git merge --abort; git switch main; git branch -D $branch
"@
        exit 1
    }
}

if (Invoke-Checks) {
    Write-Host @"

All checks passed. To take it into main (then build the package, try it and push):
  git switch main
  git merge --ff-only $branch
"@
} else {
    Write-Host "`nThere are errors, see above. The result is on branch $branch; main is unchanged."
    exit 1
}
