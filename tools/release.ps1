<#
.SYNOPSIS
  Builds, signs and (optionally) publishes a Handoff release to GitHub Releases.

.DESCRIPTION
  1. Runs the tests and builds the GitHub edition APK (signed with the Android release key),
     the Windows installers (MSI and setup EXE) and a portable Windows zip.
  2. Writes update.json, update.json.sig (signed with the update key) and SHA256SUMS.txt.
  3. With -Publish: tags v<version>, pushes the tag and creates the GitHub release.
  4. With -PlayBundle: also builds the Google Play edition's signed app bundle (.aab) into
     build\release\play-v<version>. It is never uploaded to GitHub; upload it in Play Console.

  Keys stay on this machine, in %USERPROFILE%\.handoff-release (see docs/RELEASE_PROCESS.md).
  Release notes are read from docs/releases/v<version>.md.

.EXAMPLE
  powershell -ExecutionPolicy Bypass -File tools\release.ps1            # build and sign only
  powershell -ExecutionPolicy Bypass -File tools\release.ps1 -Publish   # also publish on GitHub
  powershell -ExecutionPolicy Bypass -File tools\release.ps1 -PlayBundle   # also build the Play bundle
#>
param([switch]$Publish, [switch]$PlayBundle)

$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
$keys = Join-Path $env:USERPROFILE '.handoff-release'

$version = (Select-String -Path "$root\desktop\build.gradle.kts" -Pattern 'val appVersion = "(.+)"').Matches[0].Groups[1].Value
$androidVersion = (Select-String -Path "$root\app\build.gradle.kts" -Pattern 'versionName = "(.+)"').Matches[0].Groups[1].Value
if ($version -ne $androidVersion) { throw "Version mismatch: desktop $version, Android $androidVersion" }
$notes = "$root\docs\releases\v$version.md"
if (-not (Test-Path $notes)) { throw "Missing release notes: $notes" }
foreach ($f in 'signing.properties', 'update-signing.pk8') {
    if (-not (Test-Path "$keys\$f")) { throw "Missing $keys\$f (see docs/RELEASE_PROCESS.md)" }
}

Write-Host "Building Handoff $version..."
$tasks = @('test', ':bluetooth:lintDebug', ':app:lintGithubRelease', ':app:verifyEditions', ':app:assembleGithubRelease',
    ':desktop:packageMsi', ':desktop:packageExe', ':desktop:createDistributable', ':app:cyclonedxDirectBom', ':desktop:cyclonedxDirectBom')
if ($PlayBundle) { $tasks += @(':app:lintPlayRelease', ':app:bundlePlayRelease') }
& "$root\gradlew.bat" -p $root --console=plain -q @tasks
if ($LASTEXITCODE -ne 0) { throw 'Build failed' }

$out = "$root\build\release\v$version"
if (Test-Path $out) { Remove-Item -Recurse -Force $out }
New-Item -ItemType Directory -Force $out | Out-Null

# Exact names: the output folders keep every earlier version, so a wildcard picked an old build.
Copy-Item "$root\app\build\outputs\apk\github\release\Handoff-$version-github-release.apk" "$out\Handoff-$version.apk" -ErrorAction Stop
Copy-Item "$root\desktop\build\compose\binaries\main\msi\Handoff-$version.msi" "$out\Handoff-$version.msi"
Copy-Item "$root\desktop\build\compose\binaries\main\exe\Handoff-$version.exe" "$out\Handoff-$version-setup.exe"
Compress-Archive -Path "$root\desktop\build\compose\binaries\main\app\Handoff" -DestinationPath "$out\Handoff-$version-windows-portable.zip"
# Software bills of materials (CycloneDX JSON): every component each app ships.
Copy-Item "$root\app\build\reports\cyclonedx-direct\bom.json" "$out\Handoff-$version-android-sbom.cdx.json"
Copy-Item "$root\desktop\build\reports\cyclonedx-direct\bom.json" "$out\Handoff-$version-windows-sbom.cdx.json"

& "$root\gradlew.bat" -p $root --console=plain -q ':core:releaseTool' "-PtoolArgs=sign,$out,$version,$notes,$keys\update-signing.pk8"
if ($LASTEXITCODE -ne 0) { throw 'Signing failed' }
Get-ChildItem $out | Format-Table Name, Length

if ($PlayBundle) {
    $play = "$root\build\release\play-v$version"
    if (Test-Path $play) { Remove-Item -Recurse -Force $play }
    New-Item -ItemType Directory -Force $play | Out-Null
    Copy-Item "$root\app\build\outputs\bundle\playRelease\Handoff-$version-play-release.aab" "$play\Handoff-$version-play.aab" -ErrorAction Stop
    Write-Host "Google Play bundle: $play\Handoff-$version-play.aab (upload it in Play Console; it is not published on GitHub)"
}

if (-not $Publish) {
    Write-Host "Built and signed in $out. Run again with -Publish to create the GitHub release."
    return
}

$gh = if ($env:HANDOFF_GH) { $env:HANDOFF_GH } else { 'gh' }
git -C $root tag -a "v$version" -m "Handoff $version"
# git reports progress ("To https://...") on stderr, which 'Stop' would treat as a failure: check the exit code instead.
$ErrorActionPreference = 'Continue'
git -C $root push origin "v$version" 2>&1 | Out-Host
$pushed = $LASTEXITCODE
$ErrorActionPreference = 'Stop'
if ($pushed -ne 0) { throw "Pushing tag v$version failed" }
& $gh release create "v$version" (Get-ChildItem $out).FullName --repo FancyCorey/handoff --title "Handoff $version" --notes-file $notes
if ($LASTEXITCODE -ne 0) { throw 'Publishing failed' }
Write-Host "Published https://github.com/FancyCorey/handoff/releases/tag/v$version"
