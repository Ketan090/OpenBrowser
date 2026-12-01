# Generates the launcher icons and the Android TV banner.
# Pure GDI+ so the repository needs no binary design sources.
# Usage: powershell -ExecutionPolicy Bypass -File tools/make_icons.ps1

Add-Type -AssemblyName System.Drawing

$root = Split-Path -Parent $PSScriptRoot
$res = Join-Path $root 'app\src\main\res'

function New-RoundedPath([float]$x, [float]$y, [float]$w, [float]$h, [float]$r) {
    $path = New-Object System.Drawing.Drawing2D.GraphicsPath
    $d = $r * 2
    $path.AddArc($x, $y, $d, $d, 180, 90)
    $path.AddArc($x + $w - $d, $y, $d, $d, 270, 90)
    $path.AddArc($x + $w - $d, $y + $h - $d, $d, $d, 0, 90)
    $path.AddArc($x, $y + $h - $d, $d, $d, 90, 90)
    $path.CloseFigure()
    return $path
}

function New-Gradient([float]$x, [float]$y, [float]$w, [float]$h) {
    $rect = New-Object System.Drawing.RectangleF($x, $y, $w, $h)
    $c1 = [System.Drawing.Color]::FromArgb(255, 124, 92, 255)
    $c2 = [System.Drawing.Color]::FromArgb(255, 59, 130, 246)
    return New-Object System.Drawing.Drawing2D.LinearGradientBrush($rect, $c1, $c2, 45.0)
}

function Draw-Globe($g, [float]$cx, [float]$cy, [float]$r, $color, [float]$pen) {
    $p = New-Object System.Drawing.Pen($color, $pen)
    $p.StartCap = [System.Drawing.Drawing2D.LineCap]::Round
    $p.EndCap = [System.Drawing.Drawing2D.LineCap]::Round
    $g.DrawEllipse($p, $cx - $r, $cy - $r, $r * 2, $r * 2)
    # Meridian
    $g.DrawEllipse($p, $cx - $r * 0.46, $cy - $r, $r * 0.92, $r * 2)
    # Equator
    $g.DrawLine($p, $cx - $r, $cy, $cx + $r, $cy)
    $g.DrawLine($p, $cx - $r * 0.82, $cy - $r * 0.52, $cx + $r * 0.82, $cy - $r * 0.52)
    $g.DrawLine($p, $cx - $r * 0.82, $cy + $r * 0.52, $cx + $r * 0.82, $cy + $r * 0.52)
    $p.Dispose()
}

function Save-Icon([int]$size, [string]$path, [bool]$round) {
    $bmp = New-Object System.Drawing.Bitmap($size, $size, [System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
    $g = [System.Drawing.Graphics]::FromImage($bmp)
    $g.SmoothingMode = [System.Drawing.Drawing2D.SmoothingMode]::AntiAlias
    $g.InterpolationMode = [System.Drawing.Drawing2D.InterpolationMode]::HighQualityBicubic
    $g.Clear([System.Drawing.Color]::Transparent)

    $pad = [float]($size * 0.045)
    $w = [float]($size - $pad * 2)
    $radius = if ($round) { $w / 2.0 } else { $w * 0.235 }

    if ($round) {
        $pathShape = New-Object System.Drawing.Drawing2D.GraphicsPath
        $pathShape.AddEllipse($pad, $pad, $w, $w)
    } else {
        $pathShape = New-RoundedPath $pad $pad $w $w $radius
    }

    $brush = New-Gradient $pad $pad $w $w
    $g.FillPath($brush, $pathShape)

    # Inner glow disc
    $glow = New-Object System.Drawing.SolidBrush([System.Drawing.Color]::FromArgb(26, 255, 255, 255))
    $g.FillEllipse($glow, $pad + $w * 0.12, $pad + $w * 0.10, $w * 0.76, $w * 0.76)

    Draw-Globe $g ($size / 2.0) ($size / 2.0) ($w * 0.255) ([System.Drawing.Color]::White) ([float]($size * 0.042))

    $bmp.Save($path, [System.Drawing.Imaging.ImageFormat]::Png)
    $glow.Dispose()
    $brush.Dispose()
    $pathShape.Dispose()
    $g.Dispose()
    $bmp.Dispose()
}

function Save-Banner([string]$path) {
    $w = 320; $h = 180
    $bmp = New-Object System.Drawing.Bitmap($w, $h, [System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
    $g = [System.Drawing.Graphics]::FromImage($bmp)
    $g.SmoothingMode = [System.Drawing.Drawing2D.SmoothingMode]::AntiAlias
    $g.TextRenderingHint = [System.Drawing.Text.TextRenderingHint]::AntiAliasGridFit

    $bg = New-Object System.Drawing.Drawing2D.LinearGradientBrush(
        (New-Object System.Drawing.RectangleF(0, 0, $w, $h)),
        [System.Drawing.Color]::FromArgb(255, 7, 10, 28),
        [System.Drawing.Color]::FromArgb(255, 20, 11, 46),
        0.0)
    $g.FillRectangle($bg, 0, 0, $w, $h)

    # Soft violet glow behind the mark
    $glow = New-Object System.Drawing.Drawing2D.GraphicsPath
    $glow.AddEllipse(-40, -30, 200, 240)
    $glowBrush = New-Object System.Drawing.Drawing2D.PathGradientBrush($glow)
    $glowBrush.CenterColor = [System.Drawing.Color]::FromArgb(70, 124, 92, 255)
    $glowBrush.SurroundColors = @([System.Drawing.Color]::FromArgb(0, 124, 92, 255))
    $g.FillPath($glowBrush, $glow)

    # Mark
    $mark = 104.0
    $mx = 26.0
    $my = ($h - $mark) / 2.0
    $shape = New-RoundedPath $mx $my $mark $mark ($mark * 0.26)
    $markBrush = New-Gradient $mx $my $mark $mark
    $g.FillPath($markBrush, $shape)
    Draw-Globe $g ($mx + $mark / 2.0) ($my + $mark / 2.0) ($mark * 0.27) ([System.Drawing.Color]::White) 3.6

    # Wordmark
    $titleFont = New-Object System.Drawing.Font('Segoe UI', 25, [System.Drawing.FontStyle]::Bold, [System.Drawing.GraphicsUnit]::Pixel)
    $subFont = New-Object System.Drawing.Font('Segoe UI', 12, [System.Drawing.FontStyle]::Regular, [System.Drawing.GraphicsUnit]::Pixel)
    $white = New-Object System.Drawing.SolidBrush([System.Drawing.Color]::FromArgb(255, 245, 247, 255))
    $muted = New-Object System.Drawing.SolidBrush([System.Drawing.Color]::FromArgb(255, 154, 163, 192))
    $g.DrawString('Openbrowser', $titleFont, $white, 150.0, 62.0)
    $g.DrawString('Web for Android TV', $subFont, $muted, 151.0, 96.0)

    $bmp.Save($path, [System.Drawing.Imaging.ImageFormat]::Png)
    $white.Dispose(); $muted.Dispose()
    $titleFont.Dispose(); $subFont.Dispose()
    $markBrush.Dispose(); $shape.Dispose()
    $glowBrush.Dispose(); $glow.Dispose()
    $bg.Dispose(); $g.Dispose(); $bmp.Dispose()
}

$densities = @{
    'mipmap-mdpi'    = 48
    'mipmap-hdpi'    = 72
    'mipmap-xhdpi'   = 96
    'mipmap-xxhdpi'  = 144
    'mipmap-xxxhdpi' = 192
}

foreach ($entry in $densities.GetEnumerator()) {
    $dir = Join-Path $res $entry.Key
    New-Item -ItemType Directory -Force -Path $dir | Out-Null
    Save-Icon $entry.Value (Join-Path $dir 'ic_launcher.png') $false
    Save-Icon $entry.Value (Join-Path $dir 'ic_launcher_round.png') $true
}

$bannerDir = Join-Path $res 'drawable-xhdpi'
New-Item -ItemType Directory -Force -Path $bannerDir | Out-Null
Save-Banner (Join-Path $bannerDir 'tv_banner.png')

Write-Output 'Icons and banner generated.'
