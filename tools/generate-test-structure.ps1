$ErrorActionPreference = 'Stop'
function Write-NbtString([System.IO.BinaryWriter] $writer, [string] $value) {
    $bytes = [System.Text.Encoding]::UTF8.GetBytes($value)
    $writer.Write([byte](($bytes.Length -shr 8) -band 255))
    $writer.Write([byte]($bytes.Length -band 255))
    $writer.Write($bytes)
}
function Write-NbtInt([System.IO.BinaryWriter] $writer, [int] $value) {
    $writer.Write([byte](($value -shr 24) -band 255))
    $writer.Write([byte](($value -shr 16) -band 255))
    $writer.Write([byte](($value -shr 8) -band 255))
    $writer.Write([byte]($value -band 255))
}
$target = Join-Path (Split-Path $PSScriptRoot -Parent) 'src/main/resources/data/createcraft_lumina/structure/event_test_empty.nbt'
New-Item -ItemType Directory -Path (Split-Path $target -Parent) -Force | Out-Null
$file = [System.IO.File]::Create($target)
$gzip = [System.IO.Compression.GZipStream]::new($file, [System.IO.Compression.CompressionMode]::Compress)
$writer = [System.IO.BinaryWriter]::new($gzip)
try {
    $writer.Write([byte]10)
    Write-NbtString $writer ''
    $writer.Write([byte]9)
    Write-NbtString $writer 'size'
    $writer.Write([byte]3)
    Write-NbtInt $writer 3
    1..3 | ForEach-Object { Write-NbtInt $writer 3 }
    $writer.Write([byte]9)
    Write-NbtString $writer 'palette'
    $writer.Write([byte]10)
    Write-NbtInt $writer 1
    $writer.Write([byte]8)
    Write-NbtString $writer 'Name'
    Write-NbtString $writer 'minecraft:air'
    $writer.Write([byte]0)
    foreach ($name in @('blocks', 'entities')) {
        $writer.Write([byte]9)
        Write-NbtString $writer $name
        $writer.Write([byte]10)
        Write-NbtInt $writer 0
    }
    $writer.Write([byte]0)
} finally {
    $writer.Dispose()
    $gzip.Dispose()
    $file.Dispose()
}
