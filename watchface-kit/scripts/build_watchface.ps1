param(
    [Parameter(Mandatory = $true)]
    [string]$Generator,

    [Parameter(Mandatory = $true)]
    [string]$OutHnt,

    [Parameter(Mandatory = $true)]
    [string]$TemplateWatchExe,

    [string]$JdkBin = "",
    [string]$FontDir = "C:\Windows\Fonts",
    [string]$ExtraFontDir = "",
    [string]$ProjectDir = "",
    [string]$VerifyActivePng = "",
    [string]$VerifyAodPng = ""
)

$ErrorActionPreference = "Stop"

$KitRoot = Split-Path -Parent $PSScriptRoot
$KitJava = Join-Path $KitRoot "java\Fit6WatchfaceKit.java"
$VerifyPy = Join-Path $PSScriptRoot "verify_hnt.py"

if (-not (Test-Path $Generator)) { throw "Generator not found: $Generator" }
if (-not (Test-Path $TemplateWatchExe)) { throw "TemplateWatch.exe not found: $TemplateWatchExe" }

if ($JdkBin -ne "") {
    $javac = Join-Path $JdkBin "javac.exe"
    $java = Join-Path $JdkBin "java.exe"
} else {
    $javac = "javac"
    $java = "java"
}

$workTmp = Join-Path ([System.IO.Path]::GetTempPath()) ("fit6_wf_" + [Guid]::NewGuid().ToString("N").Substring(0, 8))
$classesDir = Join-Path $workTmp "classes"
if ($ProjectDir -eq "") {
    $ProjectDir = Join-Path $workTmp "project"
}
New-Item -ItemType Directory -Force -Path $classesDir, $ProjectDir | Out-Null

$genBase = [System.IO.Path]::GetFileNameWithoutExtension($Generator)

try {
    & $javac -encoding UTF-8 -d $classesDir $KitJava $Generator
    if ($LASTEXITCODE -ne 0) { throw "javac failed with exit code $LASTEXITCODE" }

    $runArgs = @("-Dfile.encoding=UTF-8", "-cp", $classesDir, $genBase, $ProjectDir, $FontDir, $VerifyActivePng, $VerifyAodPng, $ExtraFontDir)
    & $java @runArgs
    if ($LASTEXITCODE -ne 0) { throw "Java generator failed with exit code $LASTEXITCODE" }

    $expDir = Split-Path -Parent $TemplateWatchExe
    Push-Location $expDir
    try {
        & $TemplateWatchExe $ProjectDir
        if ($LASTEXITCODE -ne 0) { throw "TemplateWatch.exe failed with exit code $LASTEXITCODE" }
    } finally {
        Pop-Location
    }

    $latest = Get-ChildItem (Join-Path $expDir "output\*.hnt") | Sort-Object LastWriteTime -Descending | Select-Object -First 1
    if (-not $latest) { throw "No .hnt produced in $expDir\output" }

    $outParent = Split-Path -Parent $OutHnt
    if ($outParent -ne "" -and -not (Test-Path $outParent)) {
        New-Item -ItemType Directory -Force -Path $outParent | Out-Null
    }
    Copy-Item -Force $latest.FullName $OutHnt
    Write-Host ("PACKED: " + $OutHnt + " (" + (Get-Item $OutHnt).Length + " B)")

    $pyCmd = Get-Command python -ErrorAction SilentlyContinue
    if (-not $pyCmd) { $pyCmd = Get-Command python3 -ErrorAction SilentlyContinue }
    if ($pyCmd -and (Test-Path $VerifyPy)) {
        $vArgs = @($VerifyPy, $OutHnt)
        if ($VerifyAodPng -ne "" -and (Test-Path $VerifyAodPng)) {
            $vArgs += @("--aod-png", $VerifyAodPng)
        }
        & $pyCmd.Source @vArgs
        if ($LASTEXITCODE -ne 0) { throw "verify_hnt.py failed with exit code $LASTEXITCODE" }
    } else {
        Write-Warning "Python not found; skipped verify_hnt.py"
    }
} finally {
    if (Test-Path $workTmp) {
        Remove-Item -Recurse -Force $workTmp -ErrorAction SilentlyContinue
    }
}
