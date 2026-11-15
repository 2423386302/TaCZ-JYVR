$ErrorActionPreference='Stop'
$repo=Split-Path -Parent $PSScriptRoot
Push-Location $repo
try{
    & .\gradlew.bat classes writeVerificationClasspath -PvrReleaseBuild --no-daemon --max-workers=1
    if($LASTEXITCODE -ne 0){throw 'Regression classpath/build failed'}
    $taskCp=Get-Content -Raw -LiteralPath 'build/verification-classpath.txt'
    $out=Join-Path $repo 'build/verification/gun-pose-tests'
    New-Item -ItemType Directory -Force $out | Out-Null
    $tests='GunPoseRegression','GunPosePacketRegression','GunAnchorsRegression','VRMirrorRegression'
    $sources=foreach($test in $tests){Join-Path $PSScriptRoot "$test.java"}
    & javac -proc:none -implicit:none -encoding UTF-8 -cp $taskCp -d $out $sources
    if($LASTEXITCODE -ne 0){throw 'Regression compile failed'}
    foreach($test in $tests){
        & java -ea -cp "$taskCp;$out" $test "$repo/src/main/resources/assets/tacz/custom/tacz_default_gun/assets/tacz"
        if($LASTEXITCODE -ne 0){throw "$test failed"}
    }
}finally{Pop-Location}
