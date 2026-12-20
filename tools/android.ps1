param([Parameter(ValueFromRemainingArguments=$true)][string[]]$Tasks = @('assembleDebug'))
$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path $PSScriptRoot -Parent
$toolRoot = Join-Path (Split-Path $projectRoot -Parent) 'OneThingTools'
# A clone can live away from the shared SDK and Gradle cache.
if ($env:ONETHING_TOOLS) {
    $toolRoot = $env:ONETHING_TOOLS
} elseif (!(Test-Path -LiteralPath $toolRoot)) {
    $config = Join-Path $projectRoot 'local.properties'
    if (Test-Path -LiteralPath $config) {
        $sdkLine = Get-Content -LiteralPath $config | Where-Object { $_ -match '^sdk\.dir=' } | Select-Object -First 1
        if ($sdkLine) {
            $sdk = $sdkLine.Substring(8).Replace('\:', ':').Replace('\\','\')
            $candidate = Split-Path $sdk -Parent
            if ((Split-Path $candidate -Leaf) -eq 'OneThingTools' -and (Test-Path -LiteralPath $sdk)) {
                $toolRoot = $candidate
            }
        }
    }
}
$originalJava = $env:JAVA_HOME
$originalSdk = $env:ANDROID_HOME
$originalPath = $env:Path
$originalGradle = $env:GRADLE_USER_HOME
try {
    if (Test-Path -LiteralPath (Join-Path $toolRoot 'jdk21')) {
        $env:JAVA_HOME = (Get-ChildItem (Join-Path $toolRoot 'jdk21') -Directory | Select-Object -First 1).FullName
    }
    if (Test-Path -LiteralPath (Join-Path $toolRoot 'android-sdk')) {
        $env:ANDROID_HOME = Join-Path $toolRoot 'android-sdk'
    }
    if (!(Test-Path -LiteralPath "$env:JAVA_HOME\bin\java.exe")) { throw 'Please configure JAVA_HOME with JDK 17 or newer.' }
    $env:Path = "$env:JAVA_HOME\bin;" + $env:Path.Replace('"', '')
    if (Test-Path -LiteralPath (Join-Path $toolRoot 'gradle-home')) {
        $env:GRADLE_USER_HOME = Join-Path $toolRoot 'gradle-home'
    }
    $offlineInit = Join-Path $projectRoot '.gradle/local-cache/init.gradle'
    if (($Tasks -contains '--offline') -and (Test-Path -LiteralPath $offlineInit)) {
        $Tasks = @('-I', $offlineInit) + $Tasks
    }
    Push-Location $projectRoot
    try { & .\gradlew.bat @Tasks; if ($LASTEXITCODE -ne 0) { throw "Gradle failed: $LASTEXITCODE" } }
    finally { Pop-Location }
} finally {
    $env:JAVA_HOME = $originalJava
    $env:ANDROID_HOME = $originalSdk
    $env:Path = $originalPath
    $env:GRADLE_USER_HOME = $originalGradle
}
