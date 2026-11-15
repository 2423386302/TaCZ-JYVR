param([switch]$OpenGL)
$ErrorActionPreference='Stop'
$repo=Split-Path -Parent $PSScriptRoot
$taskCp=Get-Content -Raw -LiteralPath (Join-Path $repo 'build/verification-classpath.txt')
$out=Join-Path $repo 'build/verification/fabric-tests'
New-Item -ItemType Directory -Force $out | Out-Null
$assets=Join-Path $repo 'build/verification/assets/assets/tacz/custom/tacz_default_gun/assets/tacz'
$tests='CameraShakeRegression','ShotDirectionRegression','SwapLatchRegression','ShotFeedbackRegression','RackGestureRegression','WeaponMechanicsRegression','HandRenderRegression','CoreRegression','DualScopeRegression','GunPoseRegression','GunPosePacketRegression','GunAnchorsRegression','VRMirrorRegression','OffhandAnimationRegression'
$sources=foreach($test in $tests){Join-Path $PSScriptRoot "$test.java"}
& javac -proc:none -implicit:none -encoding UTF-8 -cp $taskCp -d $out $sources
if($LASTEXITCODE -ne 0){throw 'Fabric regression compile failed'}
foreach($test in $tests){
    $arg=if($test -eq 'OffhandAnimationRegression'){Join-Path $assets 'scripts'}else{$assets}
    & java -ea -cp "$taskCp;$out" $test $arg
    if($LASTEXITCODE -ne 0){throw "$test failed"}
}
if($OpenGL){
    $glOut=Join-Path $repo 'build/verification/gl'
    New-Item -ItemType Directory -Force $glOut | Out-Null
    $cp=Get-Content -Raw -LiteralPath (Join-Path $repo 'build/verification-gl-classpath.txt')
    & javac -proc:none -encoding UTF-8 -cp $cp -d $glOut "$repo/src/main/java/com/tacz/guns/compat/jyvr/ScopeWorldCopy.java" "$PSScriptRoot/ShotBlurGLRegression.java"
    if($LASTEXITCODE -ne 0){throw 'Shader regression compile failed'}
    & java -ea -cp "$cp;$glOut" ShotBlurGLRegression "$repo/src/main/resources/assets/tacz/shaders/core"
    if($LASTEXITCODE -ne 0){throw 'Shader regression failed'}
}
