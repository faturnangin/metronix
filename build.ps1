param(
    [string]$Keystore = "",
    [string]$StorePass = "android",
    [string]$OutApk = "MetroNix.apk"
)

$ErrorActionPreference = "Stop"
$B = "$PSScriptRoot\app"
$BT = "$env:LOCALAPPDATA\Android\Sdk\build-tools\36.0.0"
$PLAT = "$env:LOCALAPPDATA\Android\Sdk\platforms\android-35\android.jar"

Remove-Item -Recurse -Force "$B\classes","$B\dex","$B\gen" -ErrorAction SilentlyContinue
Remove-Item -Force "$B\res.zip","$B\base.apk","$B\un.apk","$B\al.apk",$OutApk -ErrorAction SilentlyContinue
New-Item -ItemType Directory -Force "$B\classes","$B\dex","$B\gen" | Out-Null

& "$BT\aapt2.exe" compile --dir "$B\res" -o "$B\res.zip"
if ($LASTEXITCODE -ne 0) { throw "aapt2 compile failed" }
& "$BT\aapt2.exe" link --auto-add-overlay -I $PLAT --manifest "$B\AndroidManifest.xml" --java "$B\gen" --min-sdk-version 33 --target-sdk-version 36 -o "$B\base.apk" "$B\res.zip"
if ($LASTEXITCODE -ne 0) { throw "aapt2 link failed" }

$javaFiles = @(Get-ChildItem "$B\src\org\metronix\*.java","$B\gen\org\metronix\R.java" | ForEach-Object { $_.FullName })
& javac -encoding UTF-8 -source 17 -target 17 -cp $PLAT -d "$B\classes" $javaFiles
if ($LASTEXITCODE -ne 0) { throw "javac failed" }

$classFiles = @(Get-ChildItem "$B\classes" -Recurse -Filter "*.class" | ForEach-Object { $_.FullName })
& "$BT\d8.bat" --min-api 33 --lib $PLAT --output "$B\dex" $classFiles
if ($LASTEXITCODE -ne 0) { throw "d8 failed" }

python -c "
import zipfile, os
B = r'$B'
out = os.path.join(B, 'un.apk')
with zipfile.ZipFile(out, 'w') as z:
    with zipfile.ZipFile(os.path.join(B, 'base.apk'), 'r') as base:
        for info in base.infolist():
            ct = zipfile.ZIP_STORED if info.filename == 'resources.arsc' else info.compress_type
            zi = zipfile.ZipInfo(info.filename)
            zi.compress_type = ct
            z.writestr(zi, base.read(info.filename))
    with open(os.path.join(B, 'dex', 'classes.dex'), 'rb') as f:
        z.writestr('classes.dex', f.read(), compress_type=zipfile.ZIP_DEFLATED)
    lib_dir = os.path.join(B, 'lib', 'arm64-v8a')
    for fn in sorted(os.listdir(lib_dir)):
        if fn.endswith('.so'):
            with open(os.path.join(lib_dir, fn), 'rb') as f:
                z.writestr('lib/arm64-v8a/' + fn, f.read(), compress_type=zipfile.ZIP_STORED)
"
if ($LASTEXITCODE -ne 0) { throw "pack failed" }

& "$BT\zipalign.exe" -f -P 16 4 "$B\un.apk" "$B\al.apk"
if ($LASTEXITCODE -ne 0) { throw "zipalign failed" }

if ($Keystore -and (Test-Path $Keystore)) {
    & "$BT\apksigner.bat" sign --ks $Keystore --ks-pass "pass:$StorePass" --out $OutApk "$B\al.apk"
    if ($LASTEXITCODE -ne 0) { throw "apksigner failed" }
    Write-Host "Built & signed: $OutApk"
} else {
    Copy-Item -Force "$B\al.apk" $OutApk
    Write-Host "Built (unsigned): $OutApk — pass -Keystore to sign."
}
