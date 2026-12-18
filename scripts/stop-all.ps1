# Stop all application processes of the construction safety platform.
# Usage:
#   powershell -ExecutionPolicy Bypass -File stop-all.ps1
#   powershell -ExecutionPolicy Bypass -File stop-all.ps1 -WithMysql
# Docker MySQL on 3380 is shared. Stop only on explicit request.
param([switch]$WithMysql)

$ErrorActionPreference = "SilentlyContinue"
Write-Host "Stopping construction safety platform services ..."

# Match project-specific command lines only, to avoid killing unrelated apps.
$patterns = @(
    'smartbuildings-1\.0\.0\.jar',
    'ConsSafetySystem[\\/].*vite',
    'ConsSafetySystem[\\/].*esbuild',
    'tcpClient[\\/]tcpClient[\\/].*server\.js',
    'ai-service[\\/].*main\.py',
    'nginx-rtmp[\\/].*nginx\.exe',
    'monitor-demo\.mp4',
    'rtmp://127\.0\.0\.1:1935/live/'
)

$stopped = @{}
$procs = Get-CimInstance Win32_Process | Where-Object {
    $cmd = $_.CommandLine
    $cmd -and ($patterns | Where-Object { $cmd -match $_ })
}

foreach ($p in $procs) {
    if (-not $stopped.ContainsKey($p.ProcessId)) {
        Stop-Process -Id $p.ProcessId -Force -ErrorAction SilentlyContinue
        $stopped[$p.ProcessId] = $true
        Write-Host ("  stopped {0} (PID {1})" -f $p.Name, $p.ProcessId)
    }
}

# Fallback: release ports used by this project if an orphaned process still holds one.
foreach ($port in 8080, 8888, 5173, 3000, 5000, 1935, 8068) {
    $conns = Get-NetTCPConnection -LocalPort $port -State Listen -ErrorAction SilentlyContinue
    foreach ($c in $conns) {
        if (-not $stopped.ContainsKey($c.OwningProcess)) {
            $proc = Get-Process -Id $c.OwningProcess -ErrorAction SilentlyContinue
            if ($proc -and ($proc.ProcessName -in @("java", "node", "cmd", "python", "nginx"))) {
                Stop-Process -Id $c.OwningProcess -Force -ErrorAction SilentlyContinue
                $stopped[$c.OwningProcess] = $true
                Write-Host ("  stopped {0} on port {1} (PID {2})" -f $proc.ProcessName, $port, $c.OwningProcess)
            }
        }
    }
}

if ($stopped.Count -eq 0) {
    Write-Host "  no running project process found."
}

if ($WithMysql) {
    & "$PSScriptRoot\stop-mysql80.ps1"
} else {
    Write-Host "Shared Docker MySQL remains running."
}
Write-Host "Done."
