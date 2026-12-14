# 一次性构建全部 6 个版本的 jar（26.1/26.2/26.3/26.4 在 main，1.21.11/1.21.1 在各自分支）。
# 用法：
#   .\scripts\build-all-versions.ps1 -Version 0.2.0 -JavaHome "C:\...\jdk-25"
# 输出目录：dist/v<Version>/（或 -OutDir 指定）
param(
    [string]$Version = "0.1.0",
    [string]$JavaHome = "",
    [string]$OutDir = "",
    [switch]$KeepWorktrees
)

$ErrorActionPreference = "Continue"
$PSNativeCommandUseErrorActionPreference = $false
$root = Split-Path -Parent $PSScriptRoot
Set-Location $root

if (-not $JavaHome) { $JavaHome = $env:JAVA_HOME }
if (-not $JavaHome -or -not (Test-Path $JavaHome)) {
    throw "需要 JDK：请设置 JAVA_HOME 或用 -JavaHome 指定。"
}
$env:JAVA_HOME = $JavaHome
$gradle = Join-Path $root "gradlew.bat"

# 清理上次构建残留，避免旧版本 jar 被误选（尤其是 0.1.0 -> 0.2.0 升级时）
$libsDir = Join-Path $root "build/libs"
if (Test-Path $libsDir) {
    Get-ChildItem $libsDir -Filter "*.jar" | Remove-Item -Force
}

function Invoke-Build([string]$label, [string]$workdir, [string[]]$targetArgs) {
    Write-Host "===== 构建 $label ====="
    $log = Join-Path $root ".research/build-all-$label.log"
    Push-Location $workdir
    try {
        & (Join-Path $workdir "gradlew.bat") --no-daemon build @targetArgs 2>&1 |
            Tee-Object -FilePath $log | Out-Host
        $code = $LASTEXITCODE
        if ($code -ne 0) {
            Get-Content $log -Tail 40 | Out-Host
            throw "$label 构建失败（exit=$code）"
        }
    } finally {
        Pop-Location
    }
}

# 26.x 主线（当前检出 main）
Invoke-Build "26.4" $root @(
    "-PtargetMc=26.4",
    "-PtargetFabric=0.169.4+26.4",
    "-PtargetLitematica=0.30.0",
    "-PtargetMalilib=0.31.0"
)
Invoke-Build "26.3" $root @()
Invoke-Build "26.2" $root @(
    "-PtargetMc=26.2",
    "-PtargetFabric=0.161.2+26.2",
    "-PtargetLitematica=0.28.9",
    "-PtargetMalilib=0.29.7"
)
Invoke-Build "26.1" $root @(
    "-PtargetMc=26.1",
    "-PtargetFabric=0.155.3+26.1.2",
    "-PtargetLitematica=0.27.15",
    "-PtargetLitematicaMc=26.1.2",
    "-PtargetMalilib=0.28.13",
    "-PtargetMalilibMc=26.1.2"
)

# 构建产物 -> 发布名
$artifacts = @()
function Add-Artifact([string]$srcPattern, [string]$outName) {
    $src = Get-ChildItem (Join-Path $root "build/libs") -Filter $srcPattern |
        Where-Object { $_.Name -notmatch "sources" } | Select-Object -First 1
    if (-not $src) { throw "找不到构建产物: $srcPattern" }
    $script:artifacts += [pscustomobject]@{ Src = $src.FullName; Out = $outName }
}
Add-Artifact "litematica-bannercraft-$Version.jar" "litematica-bannercraft-$Version+26.3.jar"
Add-Artifact "litematica-bannercraft-26.4-*.jar" "litematica-bannercraft-$Version+26.4.jar"
Add-Artifact "litematica-bannercraft-26.2-*.jar" "litematica-bannercraft-$Version+26.2.jar"
Add-Artifact "litematica-bannercraft-26.1-*.jar" "litematica-bannercraft-$Version+26.1.jar"

# 1.21.x 分支：临时 worktree 构建
$wtRoot = Join-Path $root "build/release-worktrees"
$branches = @(
    @{ Branch = "mc-1.21.11"; Mc = "1.21.11"; Pattern = "litematica-bannercraft-*+1.21.11.jar" },
    @{ Branch = "mc-1.21.1"; Mc = "1.21.1"; Pattern = "litematica-bannercraft-*+1.21.1.jar" }
)
foreach ($spec in $branches) {
    $wt = Join-Path $wtRoot $spec.Mc
    if (Test-Path $wt) {
        cmd /c "git worktree remove --force `"$wt`" 2>&1" | Out-Null
        if (Test-Path $wt) { Remove-Item -Recurse -Force $wt }
    }
    New-Item -ItemType Directory -Force -Path $wtRoot | Out-Null
    cmd /c "git worktree add --force --detach `"$wt`" $($spec.Branch) 2>&1" | Out-Null
    if ($LASTEXITCODE -ne 0) { throw "无法创建 worktree: $($spec.Branch)" }
    Invoke-Build $spec.Mc $wt @()
    $src = Get-ChildItem (Join-Path $wt "build/libs") -Filter $spec.Pattern |
        Where-Object { $_.Name -notmatch "sources" } | Select-Object -First 1
    if (-not $src) { throw "找不到 $($spec.Mc) 构建产物" }
    $script:artifacts += [pscustomobject]@{
        Src = $src.FullName
        Out = "litematica-bannercraft-$Version+$($spec.Mc).jar"
    }
    if (-not $KeepWorktrees) {
        cmd /c "git worktree remove --force `"$wt`" 2>&1" | Out-Null
    }
}

# 输出目录
if (-not $OutDir) { $OutDir = Join-Path $root "dist/v$Version" }
if (Test-Path $OutDir) { Remove-Item -Recurse -Force $OutDir }
New-Item -ItemType Directory -Force -Path $OutDir | Out-Null

foreach ($artifact in $artifacts) {
    Copy-Item -LiteralPath $artifact.Src -Destination (Join-Path $OutDir $artifact.Out) -Force
}
Copy-Item (Join-Path $root "LICENSE") $OutDir -Force
Copy-Item (Join-Path $root "THIRD-PARTY-NOTICES.md") $OutDir -Force
$notes = Join-Path $root "docs/RELEASE_NOTES-v$Version.md"
if (Test-Path $notes) { Copy-Item $notes (Join-Path $OutDir "RELEASE_NOTES.md") -Force }

# SHA256SUMS（UTF-8 文件名）
$sums = Get-ChildItem $OutDir -File | Where-Object { $_.Name -ne "SHA256SUMS.txt" } | Sort-Object Name |
    ForEach-Object { "$((Get-FileHash -Algorithm SHA256 $_.FullName).Hash.ToLower())  $($_.Name)" }
[System.IO.File]::WriteAllText((Join-Path $OutDir "SHA256SUMS.txt"),
    (($sums -join "`r`n") + "`r`n"), (New-Object System.Text.UTF8Encoding($false)))

# 附带 zip
$zipPath = Join-Path $OutDir "litematica-bannercraft-$Version.zip"
$toZip = Get-ChildItem $OutDir -File | Where-Object { $_.Name -ne "SHA256SUMS.txt" } | ForEach-Object { $_.FullName }
Compress-Archive -Path $toZip -DestinationPath $zipPath -Force

Write-Host ""
Write-Host "输出目录: $OutDir"
Get-ChildItem $OutDir -File | Select-Object Name, @{ Name = "大小"; Expression = { "{0:N0}" -f $_.Length } } |
    Format-Table -AutoSize | Out-String
