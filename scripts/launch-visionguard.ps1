<#
.SYNOPSIS
    PowerShell launcher loop for VisionGuard.

.DESCRIPTION
    Starts VisionGuard.exe and automatically restarts it if it exits with a
    non-zero exit code (crash or JVM abort).  A clean exit (code 0) — triggered
    by the user choosing Quit from the tray — stops the loop.

    Intended for users who want resilience against rare JVM crashes without
    requiring a Windows Service wrapper.

.PARAMETER ExePath
    Full path to VisionGuard.exe.  Defaults to the standard MSI install location
    (%LOCALAPPDATA%\VisionGuard\VisionGuard.exe).

.PARAMETER RestartDelaySec
    Seconds to wait before restarting after a non-zero exit.  Default: 5.

.EXAMPLE
    # Run with defaults (MSI install location):
    .\launch-visionguard.ps1

    # Run a portable build:
    .\launch-visionguard.ps1 -ExePath "D:\VisionGuard\VisionGuard.exe"
#>

[CmdletBinding()]
param(
    [string] $ExePath = "$env:LOCALAPPDATA\VisionGuard\VisionGuard.exe",
    [int]    $RestartDelaySec = 5
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

if (-not (Test-Path -LiteralPath $ExePath -PathType Leaf)) {
    Write-Error "VisionGuard.exe not found at: $ExePath"
    exit 1
}

Write-Host "VisionGuard launcher started. Press Ctrl+C to stop the loop."
Write-Host "Executable : $ExePath"
Write-Host "Restart delay : ${RestartDelaySec}s on non-zero exit"
Write-Host ""

while ($true) {
    Write-Host "[$(Get-Date -Format 'HH:mm:ss')] Starting VisionGuard..."

    $proc = Start-Process -FilePath $ExePath -PassThru
    $proc.WaitForExit()
    $exitCode = $proc.ExitCode

    if ($exitCode -eq 0) {
        Write-Host "[$(Get-Date -Format 'HH:mm:ss')] VisionGuard exited cleanly (code 0). Launcher stopping."
        break
    }

    Write-Warning "[$(Get-Date -Format 'HH:mm:ss')] VisionGuard exited with code $exitCode. Restarting in ${RestartDelaySec}s..."
    Start-Sleep -Seconds $RestartDelaySec
}
