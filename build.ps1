#!/usr/bin/env pwsh
# 菜谱本 RecipeBook —— 离线一键构建脚本
# 用法：
#   .\build.ps1                  构建调试包（默认 assembleDebug）
#   .\build.ps1 assembleDebug    构建调试包
#   .\build.ps1 assembleRelease  构建发布包
param(
    [Parameter(ValueFromRemainingArguments = $true)]
    [string[]]$Tasks
)

$ErrorActionPreference = "Continue"
# 工程根目录 = 脚本所在目录（与 settings.gradle.kts 同级）
$Root = Split-Path -Parent $MyInvocation.MyCommand.Path
if (-not $Tasks -or $Tasks.Count -eq 0) { $Tasks = @("assembleDebug") }

# ---------------------------------------------------------------------------
# 工具链探测：一律用 Join-Path / Split-Path 相对推导，源码内不含任何写死的绝对路径
#   a) 脚本同级的 toolchain/
#   b) 脚本所在目录往上层级里的 new/toolchain/（逐级向上查找，用 Join-Path 相对拼出）
#   c) 都没有 -> 回落系统已有的 JAVA_HOME / ANDROID_HOME
# ---------------------------------------------------------------------------

# a) 优先：脚本同级的 toolchain/
$Toolchain = Join-Path $Root "toolchain"

# b) 次选：从脚本所在目录的上一级起，逐级向上寻找 "<上层>/new/toolchain/"
if (-not (Test-Path (Join-Path $Toolchain "gradle-8.7"))) {
    $dir = Split-Path -Parent $Root
    while (-not [string]::IsNullOrEmpty($dir)) {
        $maybe = Join-Path (Join-Path $dir "new") "toolchain"
        if (Test-Path (Join-Path $maybe "gradle-8.7")) {
            $Toolchain = $maybe
            break
        }
        $parent = Split-Path -Parent $dir
        if ($parent -eq $dir) { break }   # 已到盘符根，停止向上
        $dir = $parent
    }
}

$hasToolchain = Test-Path (Join-Path $Toolchain "gradle-8.7")

if ($hasToolchain) {
    # 命中离线工具链：设置全套环境变量
    Write-Host "使用离线工具链: $Toolchain"
    $T = $Toolchain
    $env:JAVA_HOME         = Join-Path $T "jdk-17.0.9+8"
    $env:GRADLE_USER_HOME  = Join-Path $T "gradle-home"
    $env:ANDROID_HOME      = Join-Path $T "android-sdk"
    $env:ANDROID_SDK_ROOT  = $env:ANDROID_HOME
    $env:ANDROID_USER_HOME = Join-Path $T "android-home"
    $env:ANDROID_PREFS_ROOT = $null
    $env:ANDROID_SDK_HOME   = $null

    $env:TMP  = Join-Path $T "tmp"
    $env:TEMP = $env:TMP
    $env:GRADLE_OPTS = "-Dorg.gradle.daemon=false -Djava.io.tmpdir=$($env:TMP)"

    New-Item -ItemType Directory -Force -Path $env:ANDROID_USER_HOME, $env:TMP, $env:GRADLE_USER_HOME | Out-Null

    # 把随工具链附带的 debug.keystore 复制到 ANDROID_USER_HOME
    $ksSrc = Join-Path $T "debug.keystore"
    $ksDst = Join-Path $env:ANDROID_USER_HOME "debug.keystore"
    if (Test-Path $ksSrc) {
        Copy-Item $ksSrc $ksDst -Force
    }

    # 生成工程根目录的 local.properties（sdk.dir 用正斜杠、ASCII 编码）
    $sdkPath = $env:ANDROID_HOME -replace '\\', '/'
    "sdk.dir=$sdkPath" | Set-Content -Path (Join-Path $Root "local.properties") -Encoding ascii
    Write-Host "local.properties -> sdk.dir=$sdkPath"

    $gradle = Join-Path $T "gradle-8.7\bin\gradle.bat"
} else {
    # c) 回落：沿用系统已有的 JAVA_HOME / ANDROID_HOME，不覆盖
    Write-Host "未找到离线工具链，回落到系统 JAVA_HOME / ANDROID_HOME。" -ForegroundColor Yellow
    Write-Host "提示：此模式需联网拉取 Gradle 插件与依赖，且依赖本机已装 JDK 17 / Android SDK 34 / Gradle 8.7，构建可能失败。" -ForegroundColor Yellow

    if ($env:ANDROID_HOME) {
        $sdkPath = $env:ANDROID_HOME -replace '\\', '/'
        "sdk.dir=$sdkPath" | Set-Content -Path (Join-Path $Root "local.properties") -Encoding ascii
        Write-Host "local.properties -> sdk.dir=$sdkPath"
    }

    $sysGradle = Get-Command gradle -ErrorAction SilentlyContinue
    if ($sysGradle) {
        $gradle = $sysGradle.Source
    } else {
        Write-Host "错误：系统 PATH 中未找到 gradle，且无离线工具链，无法构建。" -ForegroundColor Red
        exit 1
    }
}

Write-Host "任务: $($Tasks -join ' ')"
Push-Location $Root
& $gradle @Tasks --no-daemon --console=plain
Pop-Location

# 列出产出的 APK 路径与大小
$apkDir = Join-Path $Root "app\build\outputs\apk"
if (Test-Path $apkDir) {
    Get-ChildItem $apkDir -Recurse -Filter *.apk | ForEach-Object {
        Write-Host ("APK: {0}  ({1} MB)" -f $_.FullName, [math]::Round($_.Length / 1MB, 2))
    }
} else {
    Write-Host "未发现 APK 输出目录（构建可能未成功）。" -ForegroundColor Yellow
}

exit $LASTEXITCODE
