# Run after a gesture on a connected device, or pass -Capture with saved gfxinfo framestats.
# Use -Reset immediately before a run to discard older samples.
[CmdletBinding(DefaultParameterSetName='device')]
param(
    [Parameter(ParameterSetName='device')][switch]$Reset,
    [Parameter(ParameterSetName='device')][string]$Serial,
    [Parameter(ParameterSetName='file', Mandatory)][string]$Capture
)
$ErrorActionPreference = 'Stop'
if ($Capture) {
    $lines = Get-Content -LiteralPath $Capture
} else {
    $adb = Join-Path $PSScriptRoot '../.toolchain/android-sdk/platform-tools/adb.exe'
    if (!(Test-Path -LiteralPath $adb)) { $adb = 'adb' }
    $options = @()
    if ($Serial) { $options += @('-s', $Serial) }
    $operation = if ($Reset) { 'reset' } else { 'framestats' }
    $lines = & $adb @options shell dumpsys gfxinfo com.hfuu.schedule $operation
    if ($LASTEXITCODE -ne 0) { throw 'Cannot read frame stats. Check adb devices.' }
    if ($Reset) { return }
}

# Each window has a separate block. Skip flagged and unfinished frames.
$header = $null
$frames = foreach ($line in $lines) {
    if ($line -match '^\s*---PROFILEDATA---') { $header = $null; continue }
    if ($line -match '^\s*Flags,') {
        $header = $line.Trim().TrimEnd(',').Split(',')
        continue
    }
    if (!$header -or $line -notmatch '^\s*0,') { continue }
    $row = $line.Trim().TrimEnd(',') | ConvertFrom-Csv -Header $header
    $start = [long]$row.IntendedVsync
    $end = [long]$row.FrameCompleted
    if ($start -le 0 -or $end -le $start -or $end -eq [long]::MaxValue) { continue }
    [pscustomobject]@{ Milliseconds = ($end - $start) / 1e6 }
}
$times = @($frames.Milliseconds | Where-Object { $_ -gt 0 } | Sort-Object)
if (!$times.Count) { throw 'No completed frames. Interact with HfuuSchedule first.' }
[pscustomobject]@{
    Frames = $times.Count
    MedianMs = [math]::Round($times[[math]::Ceiling(.50 * $times.Count) - 1], 2)
    P95Ms = [math]::Round($times[[math]::Ceiling(.95 * $times.Count) - 1], 2)
    MaxMs = [math]::Round($times[-1], 2)
}
