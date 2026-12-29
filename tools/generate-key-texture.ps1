$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Drawing
$rows = @(
    '................',
    '..........PPP...',
    '.........PCCCP..',
    '........PCWWCP..',
    '........PCWBCP..',
    '........PCBBCP..',
    '.........PCCCP..',
    '........PAPPP...',
    '.......PAP......',
    '......PAP.......',
    '.....PAP........',
    '....PAPPP.......',
    '...PAP..P.......',
    '..PAP...........',
    '..PP............',
    '................'
)
$colors = @{
    P = [System.Drawing.ColorTranslator]::FromHtml('#34224E')
    C = [System.Drawing.ColorTranslator]::FromHtml('#A780F0')
    W = [System.Drawing.ColorTranslator]::FromHtml('#D9F9FF')
    B = [System.Drawing.ColorTranslator]::FromHtml('#57C7F5')
    A = [System.Drawing.ColorTranslator]::FromHtml('#E6AF5B')
}
$bitmap = [System.Drawing.Bitmap]::new(16, 16)
try {
    for ($y = 0; $y -lt 16; $y++) {
        for ($x = 0; $x -lt 16; $x++) {
            $symbol = $rows[$y].Substring($x, 1)
            if ($colors.ContainsKey($symbol)) { $bitmap.SetPixel($x, $y, $colors[$symbol]) }
        }
    }
    $target = Join-Path (Split-Path $PSScriptRoot -Parent) 'src/main/resources/assets/createcraft_lumina/textures/item/event_crate_key.png'
    $bitmap.Save($target, [System.Drawing.Imaging.ImageFormat]::Png)
} finally {
    $bitmap.Dispose()
}
