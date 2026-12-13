# 下载 Litematica / MaLiLib 的构建期依赖到 libs/（可选，供离线/本地开发用）。
# 正常 `gradlew build` 会直接按 build.gradle 里的坐标从 masa maven 解析，不依赖本脚本。
param(
    [string]$TargetMc = "26.3",
    [string]$LitematicaVersion = "",
    [string]$MaLiLibVersion = ""
)

$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot
$libs = Join-Path $root "libs"
New-Item -ItemType Directory -Force -Path $libs | Out-Null

# 目标版本 -> (依赖产物路径里的 MC 后缀, Litematica 版本, MaLiLib 版本)
switch -Wildcard ($TargetMc) {
    "26.1*" {
        $artifactMc = "26.1.2"
        if (-not $LitematicaVersion) { $LitematicaVersion = "0.27.15" }
        if (-not $MaLiLibVersion) { $MaLiLibVersion = "0.28.13" }
    }
    "26.2*" {
        $artifactMc = "26.2"
        if (-not $LitematicaVersion) { $LitematicaVersion = "0.28.9" }
        if (-not $MaLiLibVersion) { $MaLiLibVersion = "0.29.7" }
    }
    default {
        $artifactMc = "26.3"
        if (-not $LitematicaVersion) { $LitematicaVersion = "0.29.2" }
        if (-not $MaLiLibVersion) { $MaLiLibVersion = "0.30.3" }
    }
}

$baseUrl = "https://masa.dy.fi/maven/sakura-ryoko/fi/dy/masa"
$files = @(
    @{ Group = "litematica"; Name = "litematica-fabric-$artifactMc-$LitematicaVersion.jar" },
    @{ Group = "malilib";    Name = "malilib-fabric-$artifactMc-$MaLiLibVersion.jar" }
)

foreach ($file in $files) {
    $url = "$baseUrl/$($file.Group)/$($file.Group)-fabric-$artifactMc/$($file.Name -replace '-fabric-.*$', '')/$($file.Name)"
    # 上面的路径拼接不可靠，直接构造标准 maven 路径：
    $mod = if ($file.Group -eq "litematica") { "litematica" } else { "malilib" }
    $ver = if ($mod -eq "litematica") { $LitematicaVersion } else { $MaLiLibVersion }
    $url = "$baseUrl/$mod/$mod-fabric-$artifactMc/$ver/$($file.Name)"
    $dest = Join-Path $libs $file.Name
    if (Test-Path $dest) {
        Write-Host "已存在: $($file.Name)"
        continue
    }
    Write-Host "下载: $url"
    Invoke-WebRequest -Uri $url -OutFile $dest -Headers @{ "User-Agent" = "litematica-bannercraft-fetch-deps" }
    Write-Host "完成: $dest"
}

Write-Host "依赖已放入 libs/（这些 jar 已被 .gitignore 忽略，不会提交）。"
