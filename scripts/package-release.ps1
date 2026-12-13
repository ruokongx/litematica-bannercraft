# 打包发布产物（主分支）：构建 26.1 / 26.2 / 26.3 / 26.4 四个 jar，复制到 dist/v<版本>/ 并生成 SHA256SUMS。
# 用法：
#   .\scripts\package-release.ps1 -Version 0.1.0 -JavaHome "C:\Program Files\Eclipse Adoptium\jdk-25.0.5.10002-hotspot"
param(
    [string]$Version = "0.1.0",
    [string]$JavaHome = ""
)

$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot
Set-Location $root

if (-not $JavaHome) { $JavaHome = $env:JAVA_HOME }
if (-not $JavaHome -or -not (Test-Path $JavaHome)) {
    throw "需要 JDK 25：请设置 JAVA_HOME 或用 -JavaHome 指定。"
}
$env:JAVA_HOME = $JavaHome
$gradle = Join-Path $root "gradlew.bat"

function Invoke-TargetBuild([string]$label, [string[]]$targetArgs) {
    Write-Host "===== 构建 $label ====="
    & $gradle --no-daemon build @targetArgs
    if ($LASTEXITCODE -ne 0) { throw "$label 构建失败" }
}

Invoke-TargetBuild "26.4" @(
    "-PtargetMc=26.4",
    "-PtargetFabric=0.169.4+26.4",
    "-PtargetLitematica=0.30.0",
    "-PtargetMalilib=0.31.0"
)
Invoke-TargetBuild "26.3" @("-PtargetMc=26.3")
Invoke-TargetBuild "26.2" @(
    "-PtargetMc=26.2",
    "-PtargetFabric=0.161.2+26.2",
    "-PtargetLitematica=0.28.9",
    "-PtargetMalilib=0.29.7"
)
Invoke-TargetBuild "26.1" @(
    "-PtargetMc=26.1",
    "-PtargetFabric=0.155.3+26.1.2",
    "-PtargetLitematica=0.27.15",
    "-PtargetLitematicaMc=26.1.2",
    "-PtargetMalilib=0.28.13",
    "-PtargetMalilibMc=26.1.2"
)

$libs = Join-Path $root "build/libs"
if (-not (Test-Path $libs)) { throw "找不到 build/libs" }

function Resolve-Jar([string]$pattern) {
    $jar = Get-ChildItem $libs -Filter $pattern | Where-Object { $_.Name -notmatch "sources" } | Select-Object -First 1
    if (-not $jar) { throw "找不到构建产物: $pattern" }
    return $jar.FullName
}

$outDir = Join-Path $root "dist/v$Version"
if (Test-Path $outDir) { Remove-Item $outDir -Recurse -Force }
New-Item -ItemType Directory -Force -Path $outDir | Out-Null

$artifacts = @(
    @{ Src = (Resolve-Jar "litematica-bannercraft-$Version.jar"); Out = "litematica-bannercraft-$Version+26.3.jar" },
    @{ Src = (Resolve-Jar "litematica-bannercraft-26.4-*.jar"); Out = "litematica-bannercraft-$Version+26.4.jar" },
    @{ Src = (Resolve-Jar "litematica-bannercraft-26.2-*.jar"); Out = "litematica-bannercraft-$Version+26.2.jar" },
    @{ Src = (Resolve-Jar "litematica-bannercraft-26.1-*.jar"); Out = "litematica-bannercraft-$Version+26.1.jar" }
)

foreach ($artifact in $artifacts) {
    Copy-Item -LiteralPath $artifact.Src -Destination (Join-Path $outDir $artifact.Out) -Force
}

Copy-Item "LICENSE" (Join-Path $outDir "LICENSE") -Force
Copy-Item "THIRD-PARTY-NOTICES.md" (Join-Path $outDir "THIRD-PARTY-NOTICES.md") -Force

$notesSrc = Join-Path $root "docs/RELEASE_NOTES-v$Version.md"
if (Test-Path $notesSrc) {
    Copy-Item $notesSrc (Join-Path $outDir "RELEASE_NOTES.md") -Force
}

# SHA256SUMS.txt（sha256sum -c 兼容格式：小写哈希 + 两个空格 + 文件名）
$sumLines = foreach ($artifact in $artifacts) {
    $path = Join-Path $outDir $artifact.Out
    $hash = (Get-FileHash -Algorithm SHA256 $path).Hash.ToLower()
    "$hash  $($artifact.Out)"
}
$sumLines | Set-Content (Join-Path $outDir "SHA256SUMS.txt") -Encoding ASCII

# 附带的 zip（方便一次性下载）
$zipPath = Join-Path $outDir "litematica-bannercraft-$Version.zip"
$toZip = @($artifacts | ForEach-Object { Join-Path $outDir $_.Out })
$toZip += (Join-Path $outDir "LICENSE")
$toZip += (Join-Path $outDir "THIRD-PARTY-NOTICES.md")
if (Test-Path $notesSrc) { $toZip += (Join-Path $outDir "RELEASE_NOTES.md") }
Compress-Archive -Path $toZip -DestinationPath $zipPath -Force

# zip 也加入校验清单
$zipHash = (Get-FileHash -Algorithm SHA256 $zipPath).Hash.ToLower()
Add-Content -Path (Join-Path $outDir "SHA256SUMS.txt") -Value "$zipHash  $(Split-Path $zipPath -Leaf)" -Encoding ASCII

Write-Host ""
Write-Host "发布产物目录: $outDir"
Get-ChildItem $outDir | Select-Object Name, @{ Name = "大小"; Expression = { "{0:N0}" -f $_.Length } } | Format-Table -AutoSize | Out-String
