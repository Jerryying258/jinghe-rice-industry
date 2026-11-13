$ErrorActionPreference = "Stop"

$toolchainJdk = Get-ChildItem -LiteralPath ".\.toolchain" -Directory -Filter "jdk-17*" -ErrorAction SilentlyContinue |
    Where-Object { Test-Path -LiteralPath (Join-Path $_.FullName "bin\java.exe") } |
    Select-Object -First 1
if ($toolchainJdk) {
    $env:JAVA_HOME = $toolchainJdk.FullName
} elseif (-not $env:JAVA_HOME -or -not (Test-Path -LiteralPath (Join-Path $env:JAVA_HOME "bin\java.exe"))) {
    throw "请先把 IDEA Gradle JVM 或 JAVA_HOME 设置为完整 JDK 17。"
}

$secure = Read-Host "输入 boss 的新密码（至少 8 位，不能全部为数字）" -AsSecureString
$pointer = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
try {
    $plain = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($pointer)
    $env:JINGHE_NEW_PASSWORD = $plain
    & .\gradlew.bat :server:run --args="reset-password"
} finally {
    if ($pointer -ne [IntPtr]::Zero) {
        [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($pointer)
    }
    Remove-Item Env:\JINGHE_NEW_PASSWORD -ErrorAction SilentlyContinue
}
