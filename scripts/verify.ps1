[CmdletBinding()]
param(
  [switch]$Verbose,
  [switch]$SshVerbose,
  [switch]$CurlVerbose,
  [switch]$WgetVerbose
)

$ErrorActionPreference = 'Stop'

function Get-WslDistroCount {
  try {
    $out = & wsl.exe --list --quiet 2>$null
    if ($LASTEXITCODE -ne 0) { return 0 }
    $lines = @($out | Where-Object { $_ -and $_.Trim().Length -gt 0 })
    return $lines.Count
  } catch {
    return 0
  }
}

$distroCount = Get-WslDistroCount
if ($distroCount -le 0) {
  Write-Host 'WSL não está instalado ou não há distribuições instaladas.'
  Write-Host 'Instale uma distro (ex.: Ubuntu) e tente novamente.'
  exit 2
}

$scriptDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$bashScript = Join-Path $scriptDir 'verify-bash.bash'
if (-not (Test-Path $bashScript)) {
  Write-Error "Arquivo não encontrado: $bashScript"
}

# Monta variáveis de ambiente (pass-through), adicionando flags de verbose via env.
$env:VERBOSE = if ($Verbose) { '1' } else { $env:VERBOSE }
$env:SSH_VERBOSE = if ($SshVerbose) { '1' } else { $env:SSH_VERBOSE }
$env:CURL_VERBOSE = if ($CurlVerbose) { '1' } else { $env:CURL_VERBOSE }
$env:WGET_VERBOSE = if ($WgetVerbose) { '1' } else { $env:WGET_VERBOSE }

# Executa via WSL. Usa bash -lc para respeitar shebang/paths.
# Nota: o script deve estar em um path montado pelo WSL (/mnt/c/...).
$wslPath = $bashScript -replace '^([A-Za-z]):', '/mnt/$1' -replace '\\','/'

& wsl.exe bash -lc "chmod +x '$wslPath' >/dev/null 2>&1 || true; '$wslPath'"
exit $LASTEXITCODE

