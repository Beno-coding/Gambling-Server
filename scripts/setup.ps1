# Richtet den Server im Ordner run\ ein (Windows). Ausführen per Rechtsklick -> "Mit PowerShell ausführen"
# oder: powershell -ExecutionPolicy Bypass -File scripts\setup.ps1
$ErrorActionPreference = "Stop"
$ProgressPreference = "SilentlyContinue"   # macht Invoke-WebRequest viel schneller
[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
$McVersion = if ($env:MC_VERSION) { $env:MC_VERSION } else { "1.21.11" }
$Root = Split-Path -Parent $PSScriptRoot
$Run = Join-Path $Root "run"
$Plugins = Join-Path $Run "plugins"
New-Item -ItemType Directory -Force -Path $Plugins | Out-Null
$Headers = @{ "User-Agent" = "gambling-server-setup/1.0" }

if (-not (Get-Command java -ErrorAction SilentlyContinue)) {
    Write-Host "!! Java wurde nicht gefunden. Bitte Java 21 installieren: https://adoptium.net/temurin/releases/?version=21" -ForegroundColor Yellow
}

Write-Host "==> Paper $McVersion"
$build = Invoke-RestMethod -UseBasicParsing -Headers $Headers "https://fill.papermc.io/v3/projects/paper/versions/$McVersion/builds/latest"
Invoke-WebRequest -UseBasicParsing -Headers $Headers -Uri $build.downloads.'server:default'.url -OutFile (Join-Path $Run "paper.jar")

Write-Host "==> Plugins (Modrinth)"
foreach ($line in Get-Content (Join-Path $Root "server\plugins.txt")) {
    $entry = ($line -split '#')[0].Trim()
    if (-not $entry) { continue }
    $slug, $want = $entry -split '@', 2
    $loaders = [uri]::EscapeDataString('["paper","bukkit","spigot"]')
    $versions = [uri]::EscapeDataString("[`"$McVersion`"]")
    # ForEach-Object entpackt die Liste (Windows PowerShell 5.1 liefert JSON-Arrays als ein Objekt)
    $res = @(Invoke-RestMethod -UseBasicParsing -Headers $Headers "https://api.modrinth.com/v2/project/$slug/version?loaders=$loaders&game_versions=$versions" | ForEach-Object { $_ })
    if ($want) { $res = @($res | Where-Object { $_.version_number -eq $want }) }
    if (-not $res -or $res.Count -eq 0) { Write-Host "   !! ${slug}: keine Version gefunden"; continue }
    $file = ($res[0].files | Where-Object { $_.primary } | Select-Object -First 1)
    if (-not $file) { $file = $res[0].files[0] }
    Get-ChildItem $Plugins -Filter "*.jar" | Where-Object { $_.Name -like "*$($slug.Split('-')[0])*" -and $_.Name -ne $file.filename } | Remove-Item
    $target = Join-Path $Plugins $file.filename
    if (-not (Test-Path $target)) { Invoke-WebRequest -UseBasicParsing -Headers $Headers -Uri $file.url -OutFile $target }
    Write-Host "   $slug -> $($file.filename)"
}

Write-Host "==> GamblingCore"
Copy-Item (Join-Path $Root "dist\GamblingCore.jar") (Join-Path $Plugins "GamblingCore.jar") -Force

Write-Host "==> Konfiguration"
if (-not (Test-Path (Join-Path $Run "server.properties"))) { Copy-Item (Join-Path $Root "server\config\server.properties") $Run }
if (-not (Test-Path (Join-Path $Run "eula.txt"))) { Copy-Item (Join-Path $Root "server\config\eula.txt") $Run }

Write-Host ""
Write-Host "Fertig! Starten mit: scripts\start.bat"
Write-Host "Hinweis: Mit dem Start akzeptierst du die Minecraft-EULA (https://aka.ms/MinecraftEULA)."
