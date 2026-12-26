param([string] $Destination = 'build\windows')
$ErrorActionPreference = 'Stop'
Set-Location -LiteralPath $PSScriptRoot
if (Test-Path -LiteralPath (Join-Path $Destination 'YuggLord')) {
    throw 'Choose a new -Destination to preserve the existing game and saves.'
}
if (-not (Test-Path 'build\lib\ready-1.13.1')) {
    mvn -B -ntp org.apache.maven.plugins:maven-dependency-plugin:3.8.1:copy-dependencies "-DoutputDirectory=build/lib"
    if ($LASTEXITCODE) { throw 'Maven failed' }
    Set-Content -Path 'build\lib\ready-1.13.1' -Value 'ok'
}
$stage = Join-Path 'build' ('package-' + [System.Guid]::NewGuid().ToString('N'))
$inputDir = Join-Path $stage 'app'
$classes = Join-Path $stage 'classes'
New-Item -ItemType Directory -Path $inputDir,$classes | Out-Null
$sources = (Get-ChildItem src\main -Recurse -Filter '*.java').FullName
javac -encoding UTF-8 -cp 'build\lib\*' -d $classes $sources
if ($LASTEXITCODE) { throw 'javac failed' }
Get-ChildItem build\lib -Filter '*.jar' | Where-Object {
    $_.Name -notmatch 'natives-(linux|macos|windows-x86)'
} | Copy-Item -Destination $inputDir
$assets = (Get-ChildItem assets\textures -Filter '*.png' | Where-Object {
    $_.Name -notmatch 'raw|screenshot'
} | ForEach-Object { 'assets/textures/' + $_.Name })
jar --create --file "$inputDir\game.jar" -C $classes . $assets assets/sound assets/lang assets/fonts
if ($LASTEXITCODE) { throw 'jar failed' }
# Embed the original PNG in an ICO container for the launcher.
$png = [IO.File]::ReadAllBytes((Resolve-Path 'assets\textures\altar_golden_128.png'))
$header = [byte[]](0,0,1,0,1,0,128,128,0,0,1,0,32,0) + [BitConverter]::GetBytes($png.Length) + [BitConverter]::GetBytes(22)
$icon = Join-Path (Resolve-Path $stage) 'altar.ico'
[IO.File]::WriteAllBytes($icon, ($header + $png))
jpackage --type app-image --name YuggLord --input $inputDir --main-jar game.jar --main-class com.yugglord.preview.MapPreviewApp --dest $Destination --icon $icon --add-modules java.desktop,java.logging,java.management,jdk.unsupported,jdk.charsets,jdk.crypto.ec
if ($LASTEXITCODE) { throw 'jpackage failed' }
Write-Output (Resolve-Path "$Destination\YuggLord\YuggLord.exe")
