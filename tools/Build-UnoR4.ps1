param([string]$Cli = "", [string]$Config = "")
$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot
if (-not $Cli) { $Cli = Join-Path $projectRoot '.local\tools\arduino-cli\arduino-cli.exe' }
if (-not $Config) { $Config = Join-Path $projectRoot '.local\arduino-cli.yaml' }
if (-not (Test-Path -LiteralPath $Cli)) { throw 'Instala Arduino CLI o indica -Cli con su ruta.' }
$buildArgs = @('compile', '--fqbn', 'arduino:renesas_uno:unor4wifi', '--config-file', $Config,
    '--build-path', (Join-Path $projectRoot '.local\build-uno-r4'),
    '--output-dir', (Join-Path $projectRoot 'artifacts\uno-r4'))
# GCC 7 on Windows cannot open some standard-library headers through long paths.
$gccDirectory = Join-Path $projectRoot '.local\arduino\data\packages\arduino\tools\arm-none-eabi-gcc\7-2017q4'
if (Test-Path -LiteralPath $gccDirectory) {
    $aliasPath = Join-Path $projectRoot '.local\gcc'
    if (-not (Test-Path -LiteralPath $aliasPath)) {
        New-Item -ItemType Junction -Path $aliasPath -Target $gccDirectory | Out-Null
    }
    $buildArgs += @('--build-property', ('compiler.path=' + $aliasPath.Replace('\','/') + '/bin/'))
}
& $Cli @buildArgs (Join-Path $projectRoot 'hardware\PokedexUnoR4')
if ($LASTEXITCODE -ne 0) { throw "La compilación UNO R4 falló ($LASTEXITCODE)." }
