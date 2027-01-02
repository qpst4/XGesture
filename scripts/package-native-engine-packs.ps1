# 生成待发布的引擎包。公开 URL 指向的旧版本文件不能覆盖。
param(
    [string]$ProjectRoot = (Resolve-Path "$PSScriptRoot\..").Path,
    [string]$SherpaAar
)
$ErrorActionPreference = 'Stop'
Set-Location -LiteralPath $ProjectRoot
& .\gradlew.bat :app:packageNativeEnginePacks --offline
if ($LASTEXITCODE) { throw "Gradle packageNativeEnginePacks failed" }

$outputDir = Join-Path $ProjectRoot 'build/native-engine-release'
New-Item -ItemType Directory -Path $outputDir -Force | Out-Null
$names = @('onnx-runtime-arm64-v1', 'ocr-engine-arm64-v8', 'translate-engine-arm64-v1')
foreach ($name in $names) {
    Copy-Item -LiteralPath "build/native-engine-packs/$name.zip" -Destination $outputDir
}
if ($SherpaAar) {
    # 同名正式版使用不同的 ORT。校验官方 CI 产物后只打包 JNI。
    if ((Get-FileHash -Algorithm SHA256 -LiteralPath $SherpaAar).Hash -ne '5f52167e965994ce6f2ee5e1c5c252e116b6d77b8d5295c0b7033507c5d11211') {
        throw 'Unexpected Sherpa AAR. See vendor/sherpa-onnx/README.md'
    }
    $names += 'sherpa-jni-arm64-v1'
    @"
from pathlib import Path
from zipfile import ZipFile, ZipInfo, ZIP_DEFLATED
import sys
with ZipFile(sys.argv[1]) as aar:
    if aar.read("classes.jar") != Path("vendor/sherpa-onnx/sherpa-onnx-372085d359.jar").read_bytes():
        raise ValueError("Sherpa classes.jar mismatch")
    with ZipFile(sys.argv[2], "w") as out:
        name = "arm64-v8a/libsherpa-onnx-jni.so"
        out.writestr(ZipInfo("lib/" + name), aar.read("jni/" + name), ZIP_DEFLATED)
"@ | python - $SherpaAar "$outputDir/sherpa-jni-arm64-v1.zip"
    if ($LASTEXITCODE) { throw "Failed to package Sherpa" }
}

$packs = foreach ($name in $names) {
    $file = Get-Item -LiteralPath "$outputDir/$name.zip"
    [ordered]@{
        id = $name -replace '-arm64-v\d+$', ''
        file = $file.Name
        sizeBytes = $file.Length
        sha256 = (Get-FileHash -Algorithm SHA256 -LiteralPath $file.FullName).Hash.ToLowerInvariant()
    }
}
@{ version = 1; packs = $packs } | ConvertTo-Json -Depth 4 | Set-Content -Encoding UTF8 "$outputDir/pack-manifest.json"
Write-Host "Check sizes and SHA-256 against native_engine_packs.json before release: $outputDir"
