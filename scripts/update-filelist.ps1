Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

# Atualiza uma lista de arquivos versionados do repositório (self-hosted deploy/auditoria)
# Saída: FILELIST.md

$root = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$outFile = Join-Path $root 'FILELIST.md'

Push-Location $root
try {
    $ts = (Get-Date).ToUniversalTime().ToString('yyyy-MM-ddTHH:mm:ssZ')

    "# File list" | Set-Content -Encoding UTF8 $outFile
    "" | Add-Content -Encoding UTF8 $outFile
    "Gerado automaticamente em: $ts" | Add-Content -Encoding UTF8 $outFile
    "" | Add-Content -Encoding UTF8 $outFile
    "## Files" | Add-Content -Encoding UTF8 $outFile
    "" | Add-Content -Encoding UTF8 $outFile

    $files = git ls-files | Where-Object {
        $_ -notmatch '^(app/build/|build/|\.gradle/|\.idea/|app/\.cxx/|app/\.externalNativeBuild/)'
    } | Sort-Object

    foreach ($f in $files) {
        "- `$f`" | Add-Content -Encoding UTF8 $outFile
    }
}
finally {
    Pop-Location
}

