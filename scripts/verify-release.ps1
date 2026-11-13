$ErrorActionPreference = "Stop"

$files = @(
    ".\app\build\outputs\apk\release\app-release.apk",
    ".\merchant\build\outputs\apk\release\merchant-release.apk"
)
foreach ($file in $files) {
    if (-not (Test-Path -LiteralPath $file)) {
        throw "缺少正式签名 APK：$file。请先设置签名环境变量并构建 release。"
    }
}

$sdkRoot = $env:ANDROID_HOME
if (-not $sdkRoot -and (Test-Path -LiteralPath ".\local.properties")) {
    $sdkLine = Get-Content -LiteralPath ".\local.properties" |
        Where-Object { $_ -match '^sdk\.dir=' } |
        Select-Object -First 1
    if ($sdkLine) {
        $sdkRoot = ($sdkLine -replace '^sdk\.dir=', '') -replace '\\:', ':' -replace '\\\\', '\'
    }
}
if (-not $sdkRoot) {
    throw "未找到 Android SDK，请设置 ANDROID_HOME。"
}
$apksigner = Get-ChildItem -LiteralPath (Join-Path $sdkRoot "build-tools") -Filter "apksigner.bat" -Recurse |
    Sort-Object FullName -Descending |
    Select-Object -First 1 -ExpandProperty FullName
if (-not $apksigner) {
    throw "未找到 apksigner：$sdkRoot\build-tools"
}
foreach ($file in $files) {
    Write-Host "验证 $file"
    & $apksigner verify --verbose --print-certs $file
    if ($LASTEXITCODE -ne 0) {
        throw "APK 签名验证失败：$file"
    }
}
