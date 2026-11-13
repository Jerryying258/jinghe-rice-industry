param(
    [Parameter(Mandatory = $true)]
    [string]$BackupPath,

    [string]$Destination
)

$ErrorActionPreference = "Stop"
Add-Type -AssemblyName System.IO.Compression.FileSystem

$resolvedBackup = (Resolve-Path -LiteralPath $BackupPath).Path
if ([System.IO.Path]::GetExtension($resolvedBackup) -ne ".zip") {
    throw "备份文件必须是 .zip：$resolvedBackup"
}

if ([string]::IsNullOrWhiteSpace($Destination)) {
    $stamp = Get-Date -Format "yyyyMMdd-HHmmss"
    $Destination = Join-Path (Get-Location) "restore-check-$stamp"
}

$destinationPath = [System.IO.Path]::GetFullPath($Destination)
if (Test-Path -LiteralPath $destinationPath) {
    $existing = Get-ChildItem -LiteralPath $destinationPath -Force -ErrorAction SilentlyContinue
    if ($existing.Count -gt 0) {
        throw "恢复目标非空，已停止以避免覆盖：$destinationPath"
    }
} else {
    New-Item -ItemType Directory -Path $destinationPath | Out-Null
}

$destinationRoot = [System.IO.Path]::GetFullPath($destinationPath).TrimEnd(
    [System.IO.Path]::DirectorySeparatorChar
) + [System.IO.Path]::DirectorySeparatorChar

$archive = [System.IO.Compression.ZipFile]::OpenRead($resolvedBackup)
try {
    foreach ($entry in $archive.Entries) {
        $target = [System.IO.Path]::GetFullPath((Join-Path $destinationPath $entry.FullName))
        if (-not $target.StartsWith($destinationRoot, [System.StringComparison]::OrdinalIgnoreCase)) {
            throw "备份包含越界路径，已停止：$($entry.FullName)"
        }
    }
} finally {
    $archive.Dispose()
}

[System.IO.Compression.ZipFile]::ExtractToDirectory($resolvedBackup, $destinationPath)
$database = Join-Path $destinationPath "database\jinghe.db"
if (-not (Test-Path -LiteralPath $database)) {
    throw "备份解压完成，但缺少 database/jinghe.db"
}

Write-Host "备份已恢复到隔离目录：$destinationPath"
Write-Host "数据库：$database"
Write-Host "请在启动测试服务前核对数据库、图片和收款码，不要把测试恢复目录直接覆盖生产数据。"
