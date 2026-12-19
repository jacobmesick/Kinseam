# Kinseam installer helper: find (and close) the Java programs running from this Kinseam folder.
# Only Java started from <Dir>\runtime is touched - Kinseam itself, or Claude Desktop's connection
# to Kinseam (the MCP bridge) - never any other Java program on the computer.
#   -Mode list   prints what is running; the exit code is how many
#   -Mode close  asks each Kinseam window to close (so it can save), waits, then stops whatever is
#                left; the exit code is how many are still running afterwards (0: all closed)
param(
    [Parameter(Mandatory = $true)][string]$Dir,
    [ValidateSet('list', 'close')][string]$Mode = 'list',
    [int]$WaitSeconds = 15
)

$root = [System.IO.Path]::GetFullPath((Join-Path $Dir 'runtime')).TrimEnd('\', '/') + [System.IO.Path]::DirectorySeparatorChar

function Get-KinseamJava {
    Get-Process -Name 'java', 'javaw' -ErrorAction SilentlyContinue | Where-Object {
        $p = $null
        try { $p = $_.Path } catch { }
        $p -and $p.StartsWith($root, [System.StringComparison]::OrdinalIgnoreCase)
    }
}

$found = @(Get-KinseamJava)
if ($Mode -eq 'list') {
    foreach ($p in $found) {
        $what = if ($p.MainWindowHandle -ne [IntPtr]::Zero) { 'Kinseam' } else { "Claude's connection to Kinseam" }
        Write-Output ("{0} (process {1})" -f $what, $p.Id)
    }
    exit $found.Count
}

# close: windows first, politely
foreach ($p in $found) {
    try {
        if ($p.MainWindowHandle -ne [IntPtr]::Zero) { [void]$p.CloseMainWindow() }
    } catch { }
}
$deadline = (Get-Date).AddSeconds($WaitSeconds)
while ((Get-Date) -lt $deadline) {
    $left = @(Get-KinseamJava | Where-Object { $_.MainWindowHandle -ne [IntPtr]::Zero })
    if ($left.Count -eq 0) { break }
    Start-Sleep -Milliseconds 500
}
# then whatever is left (the Claude connection has no window; a window that did not close in time)
foreach ($p in @(Get-KinseamJava)) {
    try { Stop-Process -Id $p.Id -Force -ErrorAction Stop } catch { }
}
Start-Sleep -Milliseconds 700
exit @(Get-KinseamJava).Count
