[CmdletBinding()]
param(
    [Parameter(Mandatory)]
    [string]$Keystore,

    [string]$Alias,

    [switch]$Upload
)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$keystorePath = (Resolve-Path -LiteralPath $Keystore).Path
$keytool = if ($env:JAVA_HOME -and (Test-Path -LiteralPath "$env:JAVA_HOME\bin\keytool.exe")) {
    "$env:JAVA_HOME\bin\keytool.exe"
} else {
    (Get-Command keytool -CommandType Application -ErrorAction Stop).Source
}
$sdk = @($env:ANDROID_HOME, $env:ANDROID_SDK_ROOT, "$env:LOCALAPPDATA\Android\Sdk") |
    Where-Object { $_ -and (Test-Path -LiteralPath "$_\build-tools") } |
    Select-Object -First 1
if (-not $sdk) { throw 'Configurá ANDROID_HOME con la ruta del Android SDK.' }

$signer = Get-ChildItem -LiteralPath (Join-Path $sdk 'build-tools') -Directory |
    Where-Object { $_.Name -match '^\d+(\.\d+){1,3}$' -and (Test-Path -LiteralPath (Join-Path $_.FullName 'apksigner.bat')) } |
    Sort-Object { [version]$_.Name } -Descending |
    Select-Object -First 1
if (-not $signer) { throw 'Instalá Android SDK Build-Tools desde Android Studio.' }
$apksigner = Join-Path $signer.FullName 'apksigner.bat'
if ($Upload) {
    $gh = (Get-Command gh -CommandType Application -ErrorAction Stop).Source
    & $gh auth status --hostname github.com
    if ($LASTEXITCODE -ne 0) { throw 'Iniciá sesión con gh auth login.' }
}

$savedEnv = @{}
$settings = @{
    NUVOX_KEYSTORE = $keystorePath
    NUVOX_KEYSTORE_PASSWORD = [System.Net.NetworkCredential]::new('', (Read-Host 'Contraseña del almacén de Tube' -AsSecureString)).Password
}

Push-Location -LiteralPath $root
try {
    foreach ($name in $settings.Keys) {
        $savedEnv[$name] = [Environment]::GetEnvironmentVariable($name, 'Process')
        [Environment]::SetEnvironmentVariable($name, $settings[$name], 'Process')
    }
    $listing = & $keytool '-J-Duser.language=en' '-J-Duser.country=US' -list -v -keystore $keystorePath -storepass:env NUVOX_KEYSTORE_PASSWORD
    if ($LASTEXITCODE -ne 0) { throw 'No se pudo abrir el almacén de Tube. Revisá la contraseña.' }
    $aliases = @([regex]::Matches(($listing -join [Environment]::NewLine), '(?m)^Alias name: ([^\r\n]+)\r?\n[^\r\n]*\r?\nEntry type: PrivateKeyEntry\s*$') |
        ForEach-Object { $_.Groups[1].Value.Trim() })
    if (-not $aliases.Count) { throw 'El almacén de Tube no contiene ninguna clave privada.' }
    if (-not $Alias -or $Alias -eq 'TU_ALIAS_DE_TUBE') {
        if ($aliases.Count -ne 1) {
            throw "El almacén contiene varias claves. Elegí una con -Alias: $($aliases -join ', ')."
        }
        $Alias = $aliases[0]
    } elseif ($Alias -notin $aliases) {
        throw "No existe una clave privada con ese alias. Alias disponibles: $($aliases -join ', ')."
    }
    Write-Host "Alias de firma: $Alias"
    $keyPassword = [System.Net.NetworkCredential]::new('', (Read-Host 'Contraseña de la clave de Tube (Enter si es la misma)' -AsSecureString)).Password
    if (-not $keyPassword) { $keyPassword = $settings.NUVOX_KEYSTORE_PASSWORD }
    foreach ($name in @('NUVOX_KEY_ALIAS', 'NUVOX_KEY_PASSWORD')) {
        $savedEnv[$name] = [Environment]::GetEnvironmentVariable($name, 'Process')
    }
    $env:NUVOX_KEY_ALIAS = $Alias
    $env:NUVOX_KEY_PASSWORD = $keyPassword
    & .\gradlew.bat :app-tube:assembleRelease --no-configuration-cache
    if ($LASTEXITCODE -ne 0) { throw 'Falló la compilación de Nuvox Tube.' }
} finally {
    foreach ($name in $savedEnv.Keys) {
        [Environment]::SetEnvironmentVariable($name, $savedEnv[$name], 'Process')
    }
    $settings.Clear()
    $savedEnv.Clear()
    Pop-Location
}

$outputDir = Join-Path $root 'app-tube\build\outputs\apk\release'
$metadata = Get-Content -LiteralPath (Join-Path $outputDir 'output-metadata.json') -Raw | ConvertFrom-Json
$entries = @($metadata.elements)
if ($metadata.applicationId -ne 'com.marco.nuvoxtube' -or $entries.Count -ne 1) {
    throw 'Gradle no devolvió un único APK de Nuvox Tube.'
}
$version = $entries[0].versionName
if ($version -notmatch '^\d+\.\d+\.\d+$') { throw "Versión inesperada: $version" }
$apk = Join-Path $outputDir $entries[0].outputFile
& $apksigner verify --verbose $apk
if ($LASTEXITCODE -ne 0) { throw 'El APK no tiene una firma válida.' }

$dist = New-Item -ItemType Directory -Force -Path (Join-Path $root 'build\apk')
$asset = Join-Path $dist.FullName "Nuvox-Tube-$version.apk"
Copy-Item -LiteralPath $apk -Destination $asset
Get-FileHash -LiteralPath $asset -Algorithm SHA256

if ($Upload) {
    & $gh release upload "tube-v$version" $asset --repo nuvox-project/Nuvox-Tube
    if ($LASTEXITCODE -ne 0) { throw 'No se pudo subir el APK. Revisá que la release exista y que el archivo no esté ya publicado.' }
}
