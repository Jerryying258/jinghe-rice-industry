$ErrorActionPreference = "Stop"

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
