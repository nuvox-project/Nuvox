[CmdletBinding()]
param()

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$manifest = Get-Content -LiteralPath (Join-Path $root 'version.json') -Raw -Encoding UTF8 | ConvertFrom-Json
$channels = @(
    @{ key = 'android';   repo = 'Nuvox-Android'; prefix = 'v';         ext = '.apk' }
    @{ key = 'nuvoxtube'; repo = 'Nuvox-Tube';    prefix = 'tube-v';    ext = '.apk' }
    @{ key = 'desktop';   repo = 'Nuvox-Desktop'; prefix = 'desktop-v'; ext = '.msi' }
)

foreach ($channel in $channels) {
    $repo = "nuvox-project/$($channel.repo)"
    $entry = $manifest.($channel.key)
    if ($entry.latestVersion -notmatch '^\d+\.\d+\.\d+$') { throw "Version no valida para $repo" }
    $tag = $channel.prefix + $entry.latestVersion
    $base = "https://github.com/$repo/releases"
    $page = if ($channel.key -eq 'android') { "$base/latest" } else { "$base/tag/$tag" }
    if ($entry.releaseUrl -cne $page) { throw "releaseUrl debe ser $page" }

    # Verificar el canal estable que tambien usan los botones sin JavaScript.
    $json = gh api "repos/$repo/releases/latest"
    if ($LASTEXITCODE) { throw "No se pudo consultar $repo" }
    $release = $json | ConvertFrom-Json
    if ($release.draft -or $release.prerelease -or $release.tag_name -cne $tag) {
        throw "Se esperaba $tag en $repo. GitHub indica $($release.tag_name)"
    }
    $assets = @($release.assets | Where-Object {
        $_.state -eq 'uploaded' -and $_.size -gt 0 -and
        $_.name -cmatch '^[a-zA-Z0-9_.-]+$' -and $_.name.EndsWith($channel.ext) -and
        $_.browser_download_url -ceq "$base/download/$tag/$($_.name)" -and
        $_.browser_download_url -ceq $entry.downloadUrl
    })
    if ($assets.Count -ne 1) { throw "Revisar downloadUrl y el instalador de $repo ($tag)" }
    Write-Output "OK $repo $tag $($assets[0].name) $($assets[0].digest)"
}
