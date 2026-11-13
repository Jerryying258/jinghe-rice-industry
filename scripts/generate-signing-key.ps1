param(
    [string]$OutputDirectory = (Join-Path $env:USERPROFILE ".jinghe-keys"),
    [string]$Alias = "jinghe-release"
)

$ErrorActionPreference = "Stop"

$javaHome = $env:JAVA_HOME
if (-not $javaHome -or -not (Test-Path -LiteralPath (Join-Path $javaHome "bin\keytool.exe"))) {
    $toolchainJdk = Get-ChildItem -LiteralPath ".\.toolchain" -Directory -Filter "jdk-17*" -ErrorAction SilentlyContinue |
        Select-Object -First 1
    if (-not $toolchainJdk) {
        throw "请先把 JAVA_HOME 设置为完整 JDK 17。"
    }
    $javaHome = $toolchainJdk.FullName
}

New-Item -ItemType Directory -Path $OutputDirectory -Force | Out-Null
$keystore = Join-Path $OutputDirectory "jinghe-release.jks"
if (Test-Path -LiteralPath $keystore) {
    throw "签名密钥已存在，拒绝覆盖：$keystore"
}

$secure = Read-Host "输入新的签名密钥口令（至少 8 位）" -AsSecureString
$pointer = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
try {
    $password = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($pointer)
    if ($password.Length -lt 8) {
        throw "签名口令至少 8 位。"
    }
    $env:JINGHE_SIGNING_PASS = $password
    & (Join-Path $javaHome "bin\keytool.exe") `
        -genkeypair `
        -keystore $keystore `
        -storetype PKCS12 `
        -alias $Alias `
        -keyalg RSA `
        -keysize 3072 `
        -validity 10000 `
        -dname "CN=Jinghe Rice Industry, O=Jinghe Rice Industry, C=CN" `
        "-storepass:env" JINGHE_SIGNING_PASS `
        "-keypass:env" JINGHE_SIGNING_PASS
    if ($LASTEXITCODE -ne 0) {
        throw "keytool 创建签名密钥失败。"
    }
} finally {
    if ($pointer -ne [IntPtr]::Zero) {
        [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($pointer)
    }
    Remove-Item Env:\JINGHE_SIGNING_PASS -ErrorAction SilentlyContinue
}

Write-Host "签名密钥已生成：$keystore"
Write-Host "请立即做两份离线备份，并把口令放入受控密码库。密钥和口令不得进入 Git。"
Write-Host "发行构建前设置："
Write-Host "  JINGHE_KEYSTORE_PATH=$keystore"
Write-Host "  JINGHE_KEYSTORE_PASSWORD=<口令>"
Write-Host "  JINGHE_KEY_ALIAS=$Alias"
Write-Host "  JINGHE_KEY_PASSWORD=<口令>"
