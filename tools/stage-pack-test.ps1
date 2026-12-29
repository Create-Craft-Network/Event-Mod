param([Parameter(Mandatory = $true)][string] $ModsZip, [switch] $Dedicated)
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.IO.Compression.FileSystem
$root = Split-Path $PSScriptRoot -Parent
$destination = Join-Path $root $(if ($Dedicated) { 'run-pack-server/mods' } else { 'run-pack/mods' })
New-Item -ItemType Directory -Path $destination -Force | Out-Null
if ($Dedicated) {
    $properties = Join-Path $root 'run-pack-server/server.properties'
    if (!(Test-Path -LiteralPath $properties)) {
        Set-Content -LiteralPath $properties -Encoding ascii -Value @(
            'server-port=0', 'server-ip=127.0.0.1', 'level-name=event-test',
            'view-distance=4', 'simulation-distance=4'
        )
    }
}
$names = @(
    'advancednetherite-neoforge-', 'create-aeronautics-bundled-', 'createaddition-',
    'createbigcannons-', 'create_radar-', 'railways-', 'createdieselgenerators-',
    'createnuclear-', 'cc-tweaked-', 'cosmonautics-', 'cosmonauticsdeepair-',
    'create-1.21.1-', 'sable-neoforge-', 'createpropulsion-', 'architectury-',
    'curios-neoforge-', 'resourcefullib-neoforge-', 'resourcefulconfig-neoforge-',
    'geckolib-neoforge-', 'create_aeronautics_transmission_linkage-', 'ritchiesprojectilelib-', 'create_submarine-'
)
$zip = [System.IO.Compression.ZipFile]::OpenRead((Resolve-Path -LiteralPath $ModsZip).Path)
try {
    foreach ($entry in $zip.Entries) {
        $name = [System.IO.Path]::GetFileName($entry.FullName)
        if (!$name.EndsWith('.jar') -or !($names | Where-Object { $name.StartsWith($_, [System.StringComparison]::OrdinalIgnoreCase) })) { continue }
        $input = $entry.Open()
        $output = [System.IO.File]::Create((Join-Path $destination $name))
        try { $input.CopyTo($output) } finally { $output.Dispose(); $input.Dispose() }
        Write-Output $name
    }
} finally {
    $zip.Dispose()
}
