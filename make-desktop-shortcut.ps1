# Creates a simple icon (app-icon.ico) and a desktop shortcut that launches
# the game with a double-click - no console window, no terminal needed.
# Run once (after build-jar.ps1):
#   .\make-desktop-shortcut.ps1

$ErrorActionPreference = "Stop"
$projectDir = (Get-Location).Path

if (-not (Test-Path (Join-Path $projectDir "MedicalSim3D.jar"))) {
    throw "MedicalSim3D.jar not found - run .\build-jar.ps1 first"
}
if (-not (Test-Path (Join-Path $projectDir "app-icon-source.png"))) {
    throw "app-icon-source.png not found in the project folder"
}

# --- Step 1: build the icon from the user-supplied source image ---
Add-Type -AssemblyName System.Drawing

$sourcePath = Join-Path $projectDir "app-icon-source.png"
$size = 256
$source = [System.Drawing.Image]::FromFile($sourcePath)
$bmp = New-Object System.Drawing.Bitmap $size, $size
$g = [System.Drawing.Graphics]::FromImage($bmp)
$g.InterpolationMode = [System.Drawing.Drawing2D.InterpolationMode]::HighQualityBicubic
$g.SmoothingMode = [System.Drawing.Drawing2D.SmoothingMode]::AntiAlias
$g.DrawImage($source, 0, 0, $size, $size)
$g.Dispose()
$source.Dispose()

$iconPath = Join-Path $projectDir "app-icon.ico"
$iconHandle = $bmp.GetHicon()
$icon = [System.Drawing.Icon]::FromHandle($iconHandle)
$fs = New-Object System.IO.FileStream $iconPath, ([System.IO.FileMode]::Create)
$icon.Save($fs)
$fs.Close()
$icon.Dispose()
$bmp.Dispose()

Write-Host "Icon created: $iconPath"

# --- Step 2: desktop shortcut ---
$javawPath = (Get-Command javaw.exe).Source
$desktopPath = [Environment]::GetFolderPath("Desktop")
$shortcutPath = Join-Path $desktopPath "Casualty Treatment Simulator.lnk"

$WshShell = New-Object -ComObject WScript.Shell
$Shortcut = $WshShell.CreateShortcut($shortcutPath)
$Shortcut.TargetPath = $javawPath
# -Xmx caps the JVM heap request - this machine's paging file is too small for
# the JVM's default (RAM-based) heap reservation, which crashes G1GC on startup
$Shortcut.Arguments = "-Xmx512m -jar MedicalSim3D.jar"
$Shortcut.WorkingDirectory = $projectDir
$Shortcut.IconLocation = $iconPath
$Shortcut.Description = "Casualty Treatment Simulator"
$Shortcut.Save()

Write-Host "Shortcut created: $shortcutPath"
Write-Host "Before double-clicking it, make sure GEMINI_API_KEY is set as a permanent user environment variable."
