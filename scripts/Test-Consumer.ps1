<#
.SYNOPSIS
    用 2.0 外部消费夹具验证单制品坐标。

.DESCRIPTION
    夹具 scripts/fixtures/consumer-2.0 只声明一条 com.github.asasa868:DuskMVX:<版本> 依赖，
    默认从构建机 mavenLocal 解析；可用 -DuskRepository 指向其他单坐标仓库。
    本脚本只做本地构建与取证，不提交、不推送、不发布。
#>
param(
    [string]$SourceRoot = '',
    [string]$DuskVersion = '',
    [string]$DuskRepository = ''
)

$ErrorActionPreference = 'Stop'
Set-StrictMode -Version Latest

if ([string]::IsNullOrWhiteSpace($SourceRoot)) {
    $SourceRoot = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
}
$source = (Resolve-Path -LiteralPath $SourceRoot).Path
if ([string]::IsNullOrWhiteSpace($DuskVersion)) {
    $versionLine = Get-Content -LiteralPath (Join-Path $source 'gradle.properties') |
        Where-Object { $_ -match '^PUBLISH_VERSION=' } | Select-Object -First 1
    if ($null -eq $versionLine) { throw '未配置发布版本' }
    $DuskVersion = ($versionLine -split '=', 2)[1].Trim()
}
Write-Host "仓库根：$source"
Write-Host "Dusk 版本：$DuskVersion"

$arguments = @(
    '--project-dir', 'scripts/fixtures/consumer-2.0',
    ('-PduskVersion=' + $DuskVersion),
    'testDebugUnitTest', 'assembleDebug', 'assembleRelease',
    'verifySingleCoordinate', 'reportPomDependencies', 'verifyConsumerProguard', 'verifyR8Trimming',
    '--stacktrace'
)
if (-not [string]::IsNullOrWhiteSpace($DuskRepository)) {
    $arguments += ('-PduskRepository=' + $DuskRepository)
}

Push-Location -LiteralPath $source
try {
    & bash gradlew @arguments
    if ($LASTEXITCODE -ne 0) { throw "外部消费验证失败，退出码 $LASTEXITCODE" }
} finally {
    Pop-Location
}

$report = Join-Path $source 'scripts/fixtures/consumer-2.0/build/reports/consumer-dependencies.txt'
if (-not (Test-Path -LiteralPath $report)) { throw '夹具未生成单坐标依赖报告' }
Get-Content -LiteralPath $report | Select-Object -First 3
Write-Host "单坐标依赖报告：$report"
