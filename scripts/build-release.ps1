# 一键构建正式签名 APK 并落到工程根 output/
# 用法（首次部署 gks-api 之后，把域名传进来）：
#   powershell -ExecutionPolicy Bypass -File scripts\build-release.ps1 -ApiBaseUrl https://api.example.com
# 前置条件：
#   1. 已在工程根 local.properties 写好 RELEASE_STORE_FILE / RELEASE_STORE_PASSWORD / RELEASE_KEY_ALIAS / RELEASE_KEY_PASSWORD（local.properties 已被 .gitignore 忽略）。
#   2. 已安装 JDK 17 与 Android SDK platform 37.1 + build-tools 36+。
#   3. 所有 Gradle 缓存、临时文件和构建目录默认落在 E 盘（可传 -WorkspaceRoot 覆盖到其它非 C 盘目录）。

[CmdletBinding()]
param(
    [Parameter(Mandatory = $true)]
    [string]$ApiBaseUrl,
    [string]$VersionName = "1.0.0",
    [int]$VersionCode = 1,
    [string]$WorkspaceRoot = "E:\dsh\Workspace\gks-build\release-build"
)

$ErrorActionPreference = "Stop"
$ProjectRoot = Split-Path -Parent (Split-Path -Parent $MyInvocation.MyCommand.Path)
Set-Location $ProjectRoot

if ($ApiBaseUrl -notmatch '^https://[^/]+') {
    throw "ApiBaseUrl 必须是 https:// 开头的根地址（不带路径），当前为：$ApiBaseUrl"
}
$ApiBaseUrl = $ApiBaseUrl.TrimEnd('/')

$LocalPropsPath = Join-Path $ProjectRoot "local.properties"
if (-not (Test-Path $LocalPropsPath)) {
    throw "缺少 $LocalPropsPath（正式签名口令放在这里，不进 Git）"
}

foreach ($dir in @($WorkspaceRoot, "$WorkspaceRoot\tmp", "$WorkspaceRoot\gradle-home", "$WorkspaceRoot\project-cache", "$WorkspaceRoot\out")) {
    New-Item -ItemType Directory -Force -Path $dir | Out-Null
}

$env:GRADLE_USER_HOME = "$WorkspaceRoot\gradle-home"
$env:TEMP = "$WorkspaceRoot\tmp"
$env:TMP = "$WorkspaceRoot\tmp"
$env:ANDROID_USER_HOME = "$WorkspaceRoot\android-user"
if (-not $env:ANDROID_HOME) { $env:ANDROID_HOME = "D:\Android\Sdk" }
$env:ANDROID_SDK_ROOT = $env:ANDROID_HOME
$env:GKS_BUILD_OUTPUT_DIR = "$WorkspaceRoot\out"

$JavaExe = if ($env:JAVA_HOME) { Join-Path $env:JAVA_HOME "bin\java.exe" } else { "java.exe" }
$WrapperJar = Join-Path $ProjectRoot "gradle\wrapper\gradle-wrapper.jar"

Write-Host "[build-release] ApiBaseUrl=$ApiBaseUrl versionName=$VersionName versionCode=$VersionCode"
& $JavaExe "-Dorg.gradle.appname=gks" -cp $WrapperJar org.gradle.wrapper.GradleWrapperMain `
    ":androidApp:assembleRelease" `
    "-PversionCode=$VersionCode" "-PversionName=$VersionName" `
    "-PgksVersionCode=$VersionCode" "-PgksVersionName=$VersionName" `
    "-PGKS_API_BASE_URL=$ApiBaseUrl" `
    "--no-daemon" "--console=plain" "--project-cache-dir" "$WorkspaceRoot\project-cache"
if ($LASTEXITCODE -ne 0) { throw "Gradle assembleRelease 失败（退出码 $LASTEXITCODE）" }

$Candidates = @(
    (Join-Path $WorkspaceRoot "out\androidApp\outputs\apk\release\androidApp-release.apk"),
    (Join-Path $ProjectRoot "androidApp\build\outputs\apk\release\androidApp-release.apk")
)
$BuiltApk = $Candidates | Where-Object { Test-Path $_ } | Select-Object -First 1
if (-not $BuiltApk -or -not (Test-Path $BuiltApk)) { throw "未找到 assembleRelease 输出 APK（已检查：$($Candidates -join ', ')）" }

$Timestamp = Get-Date -Format "yyyyMMdd-HHmmss"
$OutDir = Join-Path $ProjectRoot "output"
New-Item -ItemType Directory -Force -Path $OutDir | Out-Null
$Target = Join-Path $OutDir "gks_${VersionName}_${VersionCode}_release_${Timestamp}.apk"
Copy-Item -LiteralPath $BuiltApk -Destination $Target -Force

$BuildTools = Join-Path $env:ANDROID_HOME "build-tools\36.0.0"
$ApkSigner = Join-Path $BuildTools "apksigner.bat"
$Aapt = Join-Path $BuildTools "aapt.exe"
if (-not (Test-Path $ApkSigner)) { $ApkSigner = Join-Path $env:ANDROID_HOME "build-tools\35.0.0\apksigner.bat" }
if (-not (Test-Path $Aapt)) { $Aapt = Join-Path $env:ANDROID_HOME "build-tools\35.0.0\aapt.exe" }

Write-Host "[verify] apksigner ..."
& $ApkSigner verify --verbose --print-certs $Target
if ($LASTEXITCODE -ne 0) { throw "交付 APK 验签失败" }

# aapt 对非 ASCII 目录可能报错，因此在 ASCII 任务目录复制一份同一哈希文件执行 badging 核验。
$AsciiCopy = Join-Path "$WorkspaceRoot\tmp" "verify-release.apk"
Copy-Item -LiteralPath $Target -Destination $AsciiCopy -Force
Write-Host "[verify] aapt dump badging ..."
& $Aapt dump badging $AsciiCopy | Select-Object -First 14

$Hash = (Get-FileHash -Algorithm SHA256 $Target).Hash.ToLowerInvariant()
$Size = (Get-Item $Target).Length
Write-Host ""
Write-Host "交付 APK: $Target"
Write-Host "字节数  : $Size"
Write-Host "SHA-256 : $Hash"
