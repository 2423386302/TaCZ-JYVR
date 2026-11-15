param([switch]$OpenGL)
$ErrorActionPreference='Stop'
$repo=Split-Path -Parent $PSScriptRoot
$out=Join-Path $repo 'build\verification'
$core=Join-Path $out 'core'
New-Item -ItemType Directory -Force $core | Out-Null
$sources=foreach($name in 'ShotCameraShake','ShotDirection','SwapLatch','RecoilProfile','OffhandTrigger','RackGesture','MagazineMath','WeaponMechanics','VRHandRenderGate','InteractionGate','ContactMath','ScopeSceneFrame'){
    Join-Path $repo "src\main\java\com\tacz\guns\compat\jyvr\$name.java"
}
$tests='CameraShakeRegression','ShotDirectionRegression','SwapLatchRegression','ShotFeedbackRegression','RackGestureRegression','WeaponMechanicsRegression','HandRenderRegression','CoreRegression','DualScopeRegression'
$sources+=foreach($name in $tests){Join-Path $PSScriptRoot "$name.java"}
& javac -encoding UTF-8 -d $core $sources
if($LASTEXITCODE -ne 0){throw 'Core compile failed'}
foreach($test in $tests){
    & java -ea -cp $core $test
    if($LASTEXITCODE -ne 0){throw "$test failed"}
}
$context=Join-Path $out 'context'
New-Item -ItemType Directory -Force $context | Out-Null
$stubEntity=Join-Path $context 'LivingEntity.java'
$stubData=Join-Path $context 'ShooterDataHolder.java'
Set-Content $stubEntity 'package net.minecraft.world.entity; public class LivingEntity {}'
Set-Content $stubData 'package com.tacz.guns.entity.shooter; public class ShooterDataHolder {}'
& javac -encoding UTF-8 -d $context $stubEntity $stubData "$repo\src\main\java\com\tacz\guns\compat\jyvr\VRShotContext.java" "$PSScriptRoot\ShotContextRegression.java"
if($LASTEXITCODE -ne 0){throw 'Context compile failed'}
& java -ea -cp $context ShotContextRegression
if($LASTEXITCODE -ne 0){throw 'Context test failed'}
$cacheRoot=if($env:GRADLE_USER_HOME){$env:GRADLE_USER_HOME}else{Join-Path $env:USERPROFILE '.gradle'}
$luaRoot=Join-Path $cacheRoot 'caches\modules-2\files-2.1\com.github.FiguraMC.luaj'
$luaJars=Get-ChildItem -LiteralPath $luaRoot -Filter '*.jar' -Recurse | Where-Object {$_.Name -in 'luaj-core-3.0.8-figura.jar','luaj-jse-3.0.8-figura.jar'} | Select-Object -ExpandProperty FullName
if($luaJars.Count -ne 2){throw 'LuaJ dependencies missing. Run Gradle build first.'}
$luaOut=Join-Path $out 'lua';New-Item -ItemType Directory -Force $luaOut | Out-Null
$luaCp=$luaJars -join ';'
& javac -encoding UTF-8 -cp $luaCp -d $luaOut "$repo\src\main\java\com\tacz\guns\resource\manager\IsolatedLuaScripts.java" "$repo\src\main\java\com\tacz\guns\client\animation\statemachine\GunAnimationConstant.java" "$PSScriptRoot\OffhandAnimationRegression.java"
if($LASTEXITCODE -ne 0){throw 'Animation regression compile failed'}
& java -ea -cp "$luaCp;$luaOut" OffhandAnimationRegression "$repo\src\main\resources\assets\tacz\custom\tacz_default_gun\assets\tacz\scripts"
if($LASTEXITCODE -ne 0){throw 'Animation regression failed'}
& python "$PSScriptRoot\check-bullet-render.py"
if($LASTEXITCODE -ne 0){throw 'Projectile render regression failed'}
if($OpenGL){
    $cacheRoot=if($env:GRADLE_USER_HOME){$env:GRADLE_USER_HOME}else{Join-Path $env:USERPROFILE '.gradle'}
    $lwjglRoot=Join-Path $cacheRoot 'caches\forge_gradle\maven_downloader\org\lwjgl'
    $glJars=foreach($module in 'lwjgl','lwjgl-glfw','lwjgl-opengl'){
        Join-Path $lwjglRoot "$module\3.3.1\$module-3.3.1.jar"
        Join-Path $lwjglRoot "$module\3.3.1\$module-3.3.1-natives-windows.jar"
    }
    foreach($file in $glJars){if(!(Test-Path -LiteralPath $file)){throw "Missing LWJGL dependency: $file. Run Gradle build first."}}
    $glOut=Join-Path $out 'gl';New-Item -ItemType Directory -Force $glOut | Out-Null
    $cp=($glJars -join ';')
    & javac -encoding UTF-8 -cp $cp -d $glOut "$repo\src\main\java\com\tacz\guns\compat\jyvr\ScopeWorldCopy.java" "$PSScriptRoot\ShotBlurGLRegression.java"
    if($LASTEXITCODE -ne 0){throw 'Shader test compile failed'}
    & java -ea -cp "$cp;$glOut" ShotBlurGLRegression "$repo\src\main\resources\assets\tacz\shaders\core"
    if($LASTEXITCODE -ne 0){throw 'Shader test failed'}
}
