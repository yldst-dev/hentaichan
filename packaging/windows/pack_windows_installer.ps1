param(
    [Parameter(Mandatory = $true)][string]$AppImageDir,
    [Parameter(Mandatory = $true)][string]$OutExe,
    [Parameter(Mandatory = $true)][string]$Version
)

$ErrorActionPreference = "Stop"

$repoRoot = (Resolve-Path (Join-Path $PSScriptRoot "..\..")).Path
$csproj = Join-Path $PSScriptRoot "installer\HentaiChanInstaller.csproj"
$resolvedAppDir = (Resolve-Path $AppImageDir).Path

if (-not (Test-Path (Join-Path $resolvedAppDir "HentaiChan.exe"))) {
    throw "HentaiChan.exe not found inside $resolvedAppDir"
}

$buildOut = Join-Path $repoRoot "desktopApp\build\windows-installer-stub"
if (Test-Path $buildOut) { Remove-Item -Recurse -Force $buildOut }

dotnet build $csproj -c Release -o $buildOut "-p:InstallerVersion=$Version"
if ($LASTEXITCODE -ne 0) { throw "dotnet build failed with exit code $LASTEXITCODE" }

$stubExe = Join-Path $buildOut "HentaiChanInstaller.exe"
if (-not (Test-Path $stubExe)) { throw "Built installer stub missing: $stubExe" }

$payloadZip = Join-Path $repoRoot "desktopApp\build\windows-installer-payload.zip"
if (Test-Path $payloadZip) { Remove-Item -Force $payloadZip }

Add-Type -AssemblyName System.IO.Compression.FileSystem
[System.IO.Compression.ZipFile]::CreateFromDirectory(
    $resolvedAppDir,
    $payloadZip,
    [System.IO.Compression.CompressionLevel]::Optimal,
    $false
)

$outDir = Split-Path -Parent $OutExe
if ($outDir) { New-Item -ItemType Directory -Force -Path $outDir | Out-Null }
if (Test-Path $OutExe) { Remove-Item -Force $OutExe }

$stubBytes = [System.IO.File]::ReadAllBytes($stubExe)
$payloadInfo = Get-Item $payloadZip
$payloadOffset = [int64]$stubBytes.LongLength
$payloadLength = [int64]$payloadInfo.Length

$outStream = [System.IO.File]::Open($OutExe, [System.IO.FileMode]::Create, [System.IO.FileAccess]::Write)
try {
    $outStream.Write($stubBytes, 0, $stubBytes.Length)
    $zipStream = [System.IO.File]::OpenRead($payloadZip)
    try {
        $zipStream.CopyTo($outStream)
    } finally {
        $zipStream.Dispose()
    }
    $magic = [System.Text.Encoding]::ASCII.GetBytes("HCSETUP1")
    $offsetBytes = [System.BitConverter]::GetBytes($payloadOffset)
    $lengthBytes = [System.BitConverter]::GetBytes($payloadLength)
    $outStream.Write($magic, 0, 8)
    $outStream.Write($offsetBytes, 0, 8)
    $outStream.Write($lengthBytes, 0, 8)
    $outStream.Flush()
} finally {
    $outStream.Dispose()
}

Remove-Item -Force $payloadZip

& $OutExe --verify-payload
if ($LASTEXITCODE -ne 0) {
    throw "Self-verification of custom Windows installer failed with exit code $LASTEXITCODE"
}

Get-Item $OutExe | Format-Table Name, Length
