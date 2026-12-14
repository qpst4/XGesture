#Requires -Version 7.0
<#
.SYNOPSIS
    真机验证辅助：抓取 A3/A4/A5 三条修复的 logcat 证据，并按特征给出判定。

.DESCRIPTION
    这三条修复都只能真机触发，单测只能覆盖判定函数：
      A3  系统把取词挡层摘掉后能否补挂回来   —— 只有会摘窗的 ROM 才触发
      A4  快速工具面板在收起动画期内重开     —— 要人手在半秒内连划两次
      A5  贴边卡按住时被移除后的定时器泄漏   —— 要"按住 + 卡片被淘汰/熄屏"同时发生

    用法（两段式，动作发生在开始与结束之间）：
        pwsh scripts/verify-device-fixes.ps1 -Action start
        ... 按 docs/device-verification-2026-12-14.md 做那三组动作 ...
        pwsh scripts/verify-device-fixes.ps1 -Action stop

    实现刻意不用后台进程：Windows 上 `adb logcat` 的后台重定向会让脚本挂住
    （`-RedirectStandardOutput` 等子进程退出）、而 `adb logcat -f` 的路径是**设备端**的。
    所以 start 只清缓冲并记时间戳，stop 用 `logcat -d` 一次性 dump —— 都是短命令，不会挂。

.PARAMETER Action
    start 清空 logcat 并记下开始时间；stop dump 并判定；status 看设备与抓取状态。

.PARAMETER AdbPath
    adb 可执行文件路径。默认从 PATH 找，找不到就按 local.properties 的 sdk.dir/platform-tools 拼。

.PARAMETER OutFile
    日志落盘路径，默认 .tmp/device-fixes-logcat.txt（.tmp 不进版本库）。
#>
param(
    [ValidateSet("start", "stop", "status")]
    [string]$Action = "status",
    [string]$AdbPath = "",
    [string]$OutFile = ".tmp/device-fixes-logcat.txt",
    # 离线复算：给一份已有日志（例如别人贴回来的），跳过 adb 直接判定。
    [string]$LogFile = ""
)

$ErrorActionPreference = "Stop"
$ProjectRoot = Split-Path -Parent $PSScriptRoot
$MarkerFile = Join-Path $ProjectRoot ".tmp/device-fixes-started.txt"
$Tags = "OhoQuickToolsOverlay", "PickTouchGuard", "EdgeCardOverlay", "AndroidRuntime", "NotificationHistoryStore", "EdgeDiag"

# EdgeDiag 每条 MOVE 都会打一行，落盘前先按关键词过滤，避免日志文件几百 MB。
$RelevantLinePattern = 'REASON_MULTI_TOUCH|REASON_STALE_STREAM|REASON_BRIDGE_LOST|多指取消判定|模块会话结束|PickTouchGuard|guard DOWN|FATAL EXCEPTION'

function Resolve-Adb {
    if ($AdbPath) { return $AdbPath }
    $onPath = Get-Command adb -ErrorAction SilentlyContinue
    if ($onPath) { return $onPath.Source }
    $localProperties = Join-Path $ProjectRoot "local.properties"
    if (Test-Path $localProperties) {
        $line = Get-Content $localProperties | Where-Object { $_ -match '^sdk\.dir=' } | Select-Object -First 1
        if ($line) {
            $sdk = ($line -replace '^sdk\.dir=', '') -replace '\\\\', '\' -replace '\\:', ':'
            $candidate = Join-Path $sdk "platform-tools/adb.exe"
            if (Test-Path $candidate) { return $candidate }
        }
    }
    throw "找不到 adb：把它加进 PATH，或用 -AdbPath 指定。"
}

function Get-DeviceStatus([string]$adb) {
    $lines = & $adb devices | Select-Object -Skip 1 | Where-Object { $_.Trim() }
    if (-not $lines) { throw "没有已连接设备（adb devices 为空）。先插 USB 或重开无线调试。" }
    return ($lines -join "; ")
}

$adb = Resolve-Adb
$outPath = if ([System.IO.Path]::IsPathRooted($OutFile)) { $OutFile } else { Join-Path $ProjectRoot $OutFile }

switch ($Action) {
    "status" {
        Write-Host ("设备：" + (Get-DeviceStatus $adb))
        if (Test-Path $MarkerFile) {
            $started = Get-Content $MarkerFile -Raw
            Write-Host ("抓取：进行中（自 " + $started.Trim() + " 起记录；跑 -Action stop 出判定）")
        } else {
            Write-Host "抓取：未开始"
        }
    }
    "start" {
        Get-DeviceStatus $adb | Out-Null
        New-Item -ItemType Directory -Force -Path (Split-Path -Parent $outPath) | Out-Null
        Remove-Item $outPath -Force -ErrorAction SilentlyContinue
        & $adb logcat -c | Out-Null
        (Get-Date).ToString("yyyy-MM-dd HH:mm:ss") | Set-Content -Path $MarkerFile -Encoding utf8
        Write-Host "已清空 logcat 缓冲。现在按清单做动作："
        Write-Host "  A4 快速工具面板：划开 → 点面板外收起 → 半秒内再划（连做 3 次）"
        Write-Host "  A2 取词：全屏截图取词 → 全选 → 立刻切编辑/点按钮"
        Write-Host "  A5 贴边卡：来通知展开 → 按住 3 秒 → 松手；再来 2 条让旧卡被淘汰"
        Write-Host "做完后跑：pwsh scripts/verify-device-fixes.ps1 -Action stop"
    }
    "stop" {
        if ($LogFile) {
            if (-not (Test-Path $LogFile)) { throw "日志文件不存在：$LogFile" }
            $started = "离线复算"
            $raw = Get-Content $LogFile -Raw
        } else {
            if (-not (Test-Path $MarkerFile)) { throw "没有进行中的记录（先 -Action start）。" }
            $started = (Get-Content $MarkerFile -Raw).Trim()
            Get-DeviceStatus $adb | Out-Null
            $tagArgs = $Tags | ForEach-Object { "-s"; $_ }
            $raw = & $adb logcat -d -v time @tagArgs 2>&1 | Out-String
            Remove-Item $MarkerFile -Force -ErrorAction SilentlyContinue
            New-Item -ItemType Directory -Force -Path (Split-Path -Parent $outPath) | Out-Null
            ($raw -split "`r?`n" | Where-Object { $_ -match $RelevantLinePattern }) -join "`n" |
                Set-Content -Path $outPath -Encoding utf8
        }
        if (-not $raw.Trim()) {
            Write-Warning "日志是空的：抓取期间没有任何相关 tag 的日志（动作可能没触发到）。"
            return
        }

        $has = { param($pattern) [bool]($raw -match $pattern) }

        # A4：修复生效时会打印 reclaim；修复前是 attach failed（说明重开又被重复挂载挡住）。
        $a4Reclaim = & $has 'show: reclaiming window from dismissing panel'
        $a4AttachFailed = & $has 'OhoQuickToolsOverlay.*attach failed'
        $a4Verdict = if ($a4AttachFailed) { "FAIL" } elseif ($a4Reclaim) { "PASS" } else { "无法判定/未复现" }

        # A3：re-attach failed 是修复前的特征；修复后要么没摘窗、要么补挂成功。
        $a3Detached = & $has 'guard detached while session alive'
        $a3Failed = & $has 're-attach failed'
        $a3Pass = -not $a3Failed

        # A5：泄漏表现是"定时器循环重排"，没有日志特征，只能人工看。
        $a5Armed = ([regex]::Matches($raw, 'autoCollapse armed')).Count
        $crashes = ([regex]::Matches($raw, 'FATAL EXCEPTION')).Count

        # A6：取词多指豁免（2026-12）——多指后不应再结束会话。
        $multiTouchEnd = & $has 'REASON_MULTI_TOUCH'
        $cancelDecision = [regex]::Match($raw, '多指取消判定[^\r\n]*→\s*(REGIONAL|FLOAT_BALL|POINTER|NONE)')
        $cancelTarget = if ($cancelDecision.Success) { $cancelDecision.Groups[1].Value } else { "" }
        $a6Verdict = if ($multiTouchEnd) {
            "FAIL（会话仍被多指结束" + $(if ($cancelTarget) { "，判定=$cancelTarget" } else { "，且没看到判定日志" }) + "）"
        } elseif ($cancelTarget -and $cancelTarget -ne "NONE") {
            "PASS（豁免命中：$cancelTarget，会话继续）"
        } else {
            "无法判定/未复现"
        }

        Write-Host ""
        Write-Host ("=== 判定（记录自 $started；日志：$outPath）===")
        Write-Host ("A4 快速工具面板重开： " +
            $(if ($a4Reclaim) { "看到 reclaim" } else { "没看到 reclaim（没复现 / 手速不在 180ms 窗口内）" }) +
            $(if ($a4AttachFailed) { "；但出现 attach failed → 失败" } else { "" }) +
            "  → " + $a4Verdict)
        Write-Host ("A3 取词挡层补挂：   " +
            $(if ($a3Detached) { "ROM 确实摘过窗" } else { "本次没发生摘窗（ROM 不摘或未触发）" }) +
            $(if ($a3Failed) { "；出现 re-attach failed → 失败" } else { "" }) +
            "  → " + $(if ($a3Pass) { "PASS" } else { "FAIL" }))
        Write-Host ("A5 贴边卡定时器：   脚本无法判定（arm 次数=$a5Armed）；看卡片是否自己闪没 / 有残留")
        Write-Host ("A6 取词多指豁免：   " + $a6Verdict)
        Write-Host ("崩溃：             " + $(if ($crashes -gt 0) { "$crashes 条 FATAL（见日志）" } else { "无" }))
        Write-Host ""
        Write-Host "把这张表贴回对话即可。"
    }
}
