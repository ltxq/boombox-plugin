# ========================================================
# HanaBoombox 1.21.11 Build Script
# ========================================================

$JAVAC = "C:\Program Files\Java\jdk-21\bin\javac.exe"
$JAR_TOOL = "C:\Program Files\Java\jdk-21\bin\jar.exe"
$M2 = "$env:USERPROFILE\.m2\repository"
$PROJECT_DIR = "F:\filecode\BoomboxPlugin"
$CLASSES_DIR = "$PROJECT_DIR\build\classes"
$TARGET_DIR = "$PROJECT_DIR\target"

Write-Host "================================================" -ForegroundColor Cyan
Write-Host " Building HanaBoombox 1.21.11 for Minecraft" -ForegroundColor Cyan
Write-Host "================================================" -ForegroundColor Cyan

# Check dependencies
$jars = @(
    "$M2\io\papermc\paper\paper-api\1.21.11-R0.1-SNAPSHOT\paper-api-1.21.11-R0.1-SNAPSHOT.jar",
    "$M2\org\spigotmc\spigot-api\1.21-R0.1-SNAPSHOT\spigot-api-1.21-R0.1-SNAPSHOT.jar",
    "$M2\net\md-5\bungeecord-chat\1.21-R0.2-deprecated+build.21\bungeecord-chat-1.21-R0.2-deprecated+build.21.jar",
    "$PROJECT_DIR\lib\voicechat-api-2.5.0.jar",
    "$PROJECT_DIR\lib\lavaplayer-2.2.7.jar",
    "$PROJECT_DIR\lib\youtube-common-latest.jar",
    "$PROJECT_DIR\lib\nanojson-1.9.jar",
    "$PROJECT_DIR\lib\rhino-engine-1.7.15.jar",
    "$PROJECT_DIR\lib\rhino-1.7.15.jar"
)

Get-ChildItem -Path "$M2\com\google\code\gson" -Recurse -Filter "*.jar" -ErrorAction SilentlyContinue | ForEach-Object { $jars += $_.FullName }
Get-ChildItem -Path "$M2\net\kyori" -Recurse -Filter "*.jar" -ErrorAction SilentlyContinue | Where-Object { $_.Name -notmatch "sources|javadoc" } | ForEach-Object { $jars += $_.FullName }
Get-ChildItem -Path "$M2\org\apache\httpcomponents" -Recurse -Filter "*.jar" -ErrorAction SilentlyContinue | Where-Object { $_.Name -notmatch "sources|javadoc" } | ForEach-Object { $jars += $_.FullName }
Get-ChildItem -Path "$M2\org\joml" -Recurse -Filter "*.jar" -ErrorAction SilentlyContinue | Where-Object { $_.Name -notmatch "sources|javadoc" } | ForEach-Object { $jars += $_.FullName }

$cp = $jars -join ";"

# Clean previous build
if (Test-Path "$PROJECT_DIR\build") { Remove-Item -Recurse -Force "$PROJECT_DIR\build" }
New-Item -ItemType Directory -Force $CLASSES_DIR | Out-Null
New-Item -ItemType Directory -Force $TARGET_DIR | Out-Null

# Collect sources
$sources = @()
Get-ChildItem -Path "$PROJECT_DIR\src\main\java" -Recurse -Filter "*.java" | ForEach-Object { $sources += $_.FullName }

Write-Host "[1/4] Compiling Java 21 sources..." -ForegroundColor Yellow
& $JAVAC -encoding UTF-8 -cp $cp -d $CLASSES_DIR $sources

if ($LASTEXITCODE -ne 0) {
    Write-Error "Compilation failed with exit code $LASTEXITCODE"
    exit 1
}

Write-Host "[2/4] Bundling modern YouTube source manager & dependencies (nanojson, rhino)..." -ForegroundColor Yellow
Push-Location $CLASSES_DIR
& $JAR_TOOL -xf "$PROJECT_DIR\lib\youtube-common-latest.jar"
& $JAR_TOOL -xf "$PROJECT_DIR\lib\nanojson-1.9.jar"
& $JAR_TOOL -xf "$PROJECT_DIR\lib\rhino-engine-1.7.15.jar"
& $JAR_TOOL -xf "$PROJECT_DIR\lib\rhino-1.7.15.jar"
Pop-Location

Write-Host "[3/4] Copying resources (plugin.yml, config.yml)..." -ForegroundColor Yellow
Copy-Item -Path "$PROJECT_DIR\src\main\resources\*" -Destination $CLASSES_DIR -Recurse -Force

Write-Host "[4/4] Packaging JAR file..." -ForegroundColor Yellow
$FINAL_JAR = "$TARGET_DIR\HanaBoombox-1.0.0.jar"
& $JAR_TOOL --create --file $FINAL_JAR -C $CLASSES_DIR .

if ($LASTEXITCODE -ne 0) {
    Write-Error "Packaging failed with exit code $LASTEXITCODE"
    exit 1
}

Write-Host "================================================" -ForegroundColor Green
Write-Host " Build Complete!" -ForegroundColor Green
Write-Host " Output: $FINAL_JAR" -ForegroundColor Green
Write-Host "================================================" -ForegroundColor Green
