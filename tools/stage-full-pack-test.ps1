param([Parameter(Mandatory = $true)][string] $ModsZip)
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.IO.Compression.FileSystem
$root = Split-Path $PSScriptRoot -Parent
$destination = Join-Path $root 'run-full/mods'
New-Item -ItemType Directory -Path $destination -Force | Out-Null
$zip = [System.IO.Compression.ZipFile]::OpenRead((Resolve-Path -LiteralPath $ModsZip).Path)
try {
    foreach ($entry in $zip.Entries) {
        $name = [System.IO.Path]::GetFileName($entry.FullName)
        if (!$name.EndsWith('.jar') -or $name -like 'createcraft-lumina-*' -or
                $name -like 'createcraft-player-utils-*') { continue }
        $input = $entry.Open()
        $output = [System.IO.File]::Create((Join-Path $destination $name))
        try { $input.CopyTo($output) } finally { $output.Dispose(); $input.Dispose() }
    }
} finally {
    $zip.Dispose()
}
