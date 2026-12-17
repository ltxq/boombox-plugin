# ========================================================
# HanaBoombox build script
# ใช้ Maven เป็นทางเดียวในการ build (dependency ทุกตัวกำหนดไว้ใน pom.xml)
# ต้องมี JDK 21+ และ Maven อยู่ใน PATH
# ========================================================
param(
    [switch]$SkipTests
)

$ErrorActionPreference = "Stop"
Set-Location -Path $PSScriptRoot

if (-not (Get-Command mvn -ErrorAction SilentlyContinue)) {
    Write-Error "ไม่พบคำสั่ง mvn กรุณาติดตั้ง Apache Maven และเพิ่มลงใน PATH"
    exit 1
}

$mvnArgs = @("clean", "package")
if ($SkipTests) { $mvnArgs += "-DskipTests" }

Write-Host "Building HanaBoombox with Maven..." -ForegroundColor Cyan
& mvn @mvnArgs
if ($LASTEXITCODE -ne 0) {
    Write-Error "Build failed with exit code $LASTEXITCODE"
    exit $LASTEXITCODE
}

$jar = Get-ChildItem -Path "target" -Filter "HanaBoombox-*.jar" |
    Where-Object { $_.Name -notmatch "^original-|-shaded" } |
    Select-Object -First 1
Write-Host "Build complete: $($jar.FullName)" -ForegroundColor Green
