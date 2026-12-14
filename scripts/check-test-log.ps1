# 收集/分析测试实例的 latest.log：提取启动信息、织补日志和异常。
# 用法：
#   .\scripts\check-test-log.ps1
#   .\scripts\check-test-log.ps1 -Versions 1.21.11-Fabric,26.4-Fabric
param(
    [string[]]$Versions = @(
        "26.1-Fabric", "26.2-Fabric", "26.3-Fabric", "26.4-Fabric",
        "1.21.11-Fabric", "1.21.1-Fabric"
    ),
    [string]$OutDir = ""
)

$ErrorActionPreference = "Continue"
$root = Split-Path -Parent $PSScriptRoot
Set-Location $root
if (-not $OutDir) { $OutDir = Join-Path $root "dist/test-2026-12-14" }
New-Item -ItemType Directory -Force -Path $OutDir | Out-Null
$reportPath = Join-Path $OutDir "log-report.txt"
$linesOut = New-Object System.Collections.Generic.List[string]

function Add([string]$text) { $linesOut.Add($text) }

Add "# Litematica BannerCraft 测试日志报告"
Add "生成时间: $(Get-Date -Format 'yyyy-MM-dd HH:mm:ss')"
Add ""

foreach ($version in $Versions) {
    Add "============================================================"
    Add "实例: $version"
    $log = Join-Path $root "Minecraft/.minecraft/versions/$version/logs/latest.log"
    if (-not (Test-Path $log)) {
        Add "  (没有 latest.log，可能还没启动过)"
        Add ""
        continue
    }
    $info = Get-Item $log
    Add ("  日志: {0}  {1:N0} B  最后修改: {2}" -f $log, $info.Length, $info.LastWriteTime)
    # 游戏日志通常是 GBK；先按 GB18030 解码（兼容 GBK）
    try {
        $bytes = [System.IO.File]::ReadAllBytes($log)
        $text = [System.Text.Encoding]::GetEncoding(936).GetString($bytes)
    } catch {
        $text = Get-Content $log -Raw -ErrorAction SilentlyContinue
    }
    $all = $text -split "`r?`n"

    Add "  --- 启动/环境 ---"
    $all | Where-Object {
        $_ -match 'Loading Minecraft|Fabric Loader|\[织补\] 环境:|\[织补\] 检测到打印机|\[织补\] Litematica BannerCraft 已加载|Java version|OpenJDK|java 2[0-9]'
    } | Select-Object -First 8 | ForEach-Object { Add ("    " + $_.Trim()) }

    Add "  --- 织补日志（过滤 debug，最多 40 条） ---"
    $modLines = $all | Where-Object { $_ -match '\[织补\]' -and $_ -notmatch '\[织补\]\[debug\]' }
    if ($modLines.Count -eq 0) {
        Add "    (没有织补日志；检查模组是否加载)"
    } else {
        $modLines | Select-Object -First 40 | ForEach-Object { Add ("    " + $_.Trim()) }
        if ($modLines.Count -gt 40) { Add ("    ...（共 {0} 条）" -f $modLines.Count) }
    }
    $debugLines = $all | Where-Object { $_ -match '\[织补\]\[debug\]' }
    if ($debugLines.Count -gt 0) {
        Add ("  --- debug 摘要（共 {0} 条，只列最后 5 条） ---" -f $debugLines.Count)
        $debugLines | Select-Object -Last 5 | ForEach-Object { Add ("    " + $_.Trim()) }
        $nullNeeds = ($debugLines | Where-Object { $_ -match '需要=null|目标=null' }).Count
        if ($nullNeeds -gt 0) {
            Add ("    [警告] 需要=null/目标=null 共 {0} 条，投影图案解析可能失败" -f $nullNeeds)
        }
    }
    Add "  --- 行为计数 ---"
    $swapInv = ($all | Where-Object { $_ -match '自动换手\(inventory\)' }).Count
    $swapHotbar = ($all | Where-Object { $_ -match '自动换手\(hotbar' }).Count
    $blocked = ($all | Where-Object { $_ -match '拦下错旗' }).Count
    $scan = $all | Where-Object { $_ -match '扫描完成:' } | Select-Object -Last 1
    Add ("    inventory 换手={0}  hotbar 换手={1}  拦截提示={2}" -f $swapInv, $swapHotbar, $blocked)
    if ($scan) { Add ("    最近扫描: " + $scan.Trim()) }

    Add "  --- 异常/错误 ---"
    $errors = $all | Where-Object {
        $_ -match 'Mixin apply failed|InvalidInjectionException|MixinTransformerError|NoSuchMethodError|NoClassDefFoundError|ClassNotFoundException|Exception in thread|Caused by:|FATAL|\bERROR\b' -and
        $_ -notmatch '\[织补\]\[debug\]'
    }
    if ($errors.Count -eq 0) {
        Add "    (无异常/错误关键字)"
    } else {
        $errors | Select-Object -First 50 | ForEach-Object { Add ("    " + $_.Trim()) }
        if ($errors.Count -gt 50) { Add ("    ...（共 {0} 条）" -f $errors.Count) }
    }
    Add ""
}

[System.IO.File]::WriteAllText($reportPath, (($linesOut -join "`r`n") + "`r`n"),
    (New-Object System.Text.UTF8Encoding($false)))
$linesOut | ForEach-Object { Write-Host $_ }
Write-Host ""
Write-Host "报告已写入: $reportPath"
