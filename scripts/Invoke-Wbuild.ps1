param([Parameter(Mandatory=$true)][string]$Snapshot, [Parameter(Mandatory=$true)][string]$ArgumentsBase64)
$ErrorActionPreference = 'Stop'
$resolved = [IO.Path]::GetFullPath($Snapshot)
Write-Output "实际构建目录：$resolved"
if ($resolved.Replace([char]92,[char]47) -notmatch '^[A-Za-z]:/.+/snapshots/[0-9]{8}-[0-9]{6}-[a-f0-9]{8}$') { throw '拒绝非隔离快照目录' }
Set-Location -LiteralPath $resolved
$decoded = ConvertFrom-Json ([Text.Encoding]::UTF8.GetString([Convert]::FromBase64String($ArgumentsBase64)))
# 参数数组只用于类型校验与审计；实际命令行已在开发机按进程参数规则编码。
if ($null -ne $decoded.arguments) {
    foreach ($argument in @($decoded.arguments)) {
        if ($argument -isnot [string]) { throw '构建参数必须是字符串数组' }
    }
}
$commandLine = $decoded.commandLine
if ($commandLine -isnot [string] -or -not $commandLine.StartsWith('-jar ')) { throw '构建命令行非法' }
if ($commandLine.IndexOf([char]0) -ge 0 -or $commandLine.Contains([char]13) -or $commandLine.Contains([char]10)) {
    throw '构建命令行不能包含空字符或换行'
}
if (-not $env:ANDROID_HOME) { throw '构建机必须配置安卓开发工具目录' }
# 仅配置远端必需的开发工具路径，不同步开发机私密属性；盘符冒号按属性文件规则转义。
'sdk.dir=' + $env:ANDROID_HOME.Replace([char]92,[char]47).Replace(':', '\:') | Set-Content -LiteralPath local.properties -Encoding Ascii
$env:CI = 'true'
# 消费者的真实 POSIX shell 场景使用构建机既有 Git for Windows，记录实际路径。
if (-not (Get-Command sh -ErrorAction SilentlyContinue)) {
    $gitCommand = Get-Command git -ErrorAction SilentlyContinue
    if ($gitCommand) {
        $gitRoot = Split-Path (Split-Path $gitCommand.Source -Parent) -Parent
        $shellDirectory = Join-Path $gitRoot 'bin'
        if (Test-Path -LiteralPath (Join-Path $shellDirectory 'sh.exe')) {
            $env:Path = $shellDirectory + [IO.Path]::PathSeparator + $env:Path
        }
    }
}
$shellCommand = Get-Command sh -ErrorAction SilentlyContinue
if ($shellCommand) {
    Write-Output ('实际 POSIX shell：' + $shellCommand.Source)
    & $shellCommand.Source --version
    if ($LASTEXITCODE -ne 0) { throw 'POSIX shell 预检失败' }
}

# 找到 Java 启动器，复现 gradlew.bat 的默认 JVM 参数；构建参数已按进程命令行规则编码。
# 与 gradlew.bat 保持一致：JAVA_HOME 已设置时只认其下的 java.exe，不回退到 PATH 上的其他 JDK。
$javaHome = $env:JAVA_HOME
if ($javaHome) { $javaHome = $javaHome.Trim('"') }
$javaExe = $null
if ($javaHome) {
    $candidate = Join-Path $javaHome 'bin\java.exe'
    if (-not (Test-Path -LiteralPath $candidate)) { throw "JAVA_HOME 指向无效目录：$javaHome" }
    $javaExe = $candidate
} else {
    $javaCommand = Get-Command java.exe -ErrorAction SilentlyContinue
    if (-not $javaCommand) { throw 'JAVA_HOME 未设置且 PATH 中找不到 java.exe' }
    $javaExe = $javaCommand.Source
}
Write-Output ('实际 Java：' + $javaExe)
$javaOptions = '-Dfile.encoding=UTF-8 -Xmx64m -Xms64m'
foreach ($extra in @($env:JAVA_OPTS, $env:GRADLE_OPTS)) {
    if (-not [string]::IsNullOrWhiteSpace($extra)) { $javaOptions = $javaOptions + ' ' + $extra }
}
# 直接启动 java.exe：不经过 cmd 与批处理，避免嵌入引号和反斜杠被二次解释。
$invocation = [Diagnostics.ProcessStartInfo]::new()
$invocation.FileName = $javaExe
$invocation.UseShellExecute = $false
$invocation.WorkingDirectory = $resolved
$invocation.Arguments = $javaOptions + ' -Dorg.gradle.appname=gradlew ' + $commandLine
Write-Output ('开始时间：' + [DateTime]::UtcNow.ToString('o'))
$taskProcess = [Diagnostics.Process]::new()
$taskProcess.StartInfo = $invocation
try {
    if (-not $taskProcess.Start()) { throw '原生构建入口未启动' }
    $taskProcess.WaitForExit()
    $code = $taskProcess.ExitCode
} finally {
    $taskProcess.Dispose()
}
Write-Output ('结束时间：' + [DateTime]::UtcNow.ToString('o') + ' 退出码=' + $code)
# 单目录同样保留数组类型，避免原生命令展开字符串时逐字符传参。
$paths = @(@('dusk/api','dusk/build/reports','dusk/build/test-results','dusk/build/outputs','dusk/build/publications','dusk/build/candidate-repository','dusk/build/abi','dusk-ui/api','dusk-ui/build/reports','dusk-ui/build/test-results','dusk-ui/build/outputs','dusk-ui/build/publications','dusk-ui/build/candidate-repository','dusk-ui/build/abi','dawn/build/reports','dawn/build/test-results','dawn/build/outputs','dawn/build/publications','dawn/build/candidate-repository','dawn/build/abi','examples/modules/app/build/reports','examples/modules/app/build/test-results','examples/modules/app/build/outputs','auto-service-ksp/build/reports','auto-service-ksp/build/test-results','auto-service-ksp/build/ksp-fixtures','examples/modules/login/build/reports','examples/modules/login/build/test-results','examples/modules/main-compose/build/reports','examples/modules/main-compose/build/test-results','buildSrc/build/reports','buildSrc/build/test-results','examples/starter/app/build/reports','examples/starter/app/build/test-results','examples/starter/app/build/outputs','examples/wanandroid/app/build/reports','examples/wanandroid/app/build/test-results','examples/wanandroid/app/build/outputs','examples/wanandroid/core/build/reports','examples/wanandroid/core/build/test-results','examples/wanandroid/ui-modules/build/reports','examples/wanandroid/ui-modules/build/test-results','examples/wanandroid/ui-modules/build/outputs','examples/wanandroid/benchmark/build/reports','examples/wanandroid/benchmark/build/test-results','examples/wanandroid/benchmark/build/outputs','examples/wanandroid/hilt-demo/build/reports','examples/wanandroid/hilt-demo/build/test-results','examples/wanandroid/hilt-demo/build/outputs','examples/wanandroid/recipes/build/reports','examples/wanandroid/recipes/build/test-results','examples/wanandroid/recipes/build/outputs','scripts/api-metadata/build/reports','scripts/api-metadata/build/test-results','scripts/api-metadata/build/outputs','scripts/fixtures/consumer-2.5/build/reports','scripts/fixtures/consumer-2.5/build/test-results','scripts/fixtures/consumer-2.5/build/outputs','scripts/fixtures/consumer-2.0/build/reports','scripts/fixtures/consumer-2.0/build/test-results','scripts/fixtures/consumer-2.0/build/outputs','scripts/fixtures/consumer-2.1/build/reports','scripts/fixtures/consumer-2.1/build/test-results','scripts/fixtures/consumer-2.1/build/outputs','scripts/fixtures/consumer-2.2/build/reports','scripts/fixtures/consumer-2.2/build/test-results','scripts/fixtures/consumer-2.2/build/outputs','scripts/fixtures/consumer-2.3/build/reports','scripts/fixtures/consumer-2.3/build/test-results','scripts/fixtures/consumer-2.3/build/outputs','scripts/fixtures/consumer-2.4/build/reports','scripts/fixtures/consumer-2.4/build/test-results','scripts/fixtures/consumer-2.4/build/outputs','scripts/fixtures/consumer-2.6/build/reports','scripts/fixtures/consumer-2.6/build/test-results','scripts/fixtures/consumer-2.6/build/outputs','scripts/fixtures/consumer-2.7/build/reports','scripts/fixtures/consumer-2.7/build/test-results','scripts/fixtures/consumer-2.7/build/outputs','scripts/fixtures/consumer-ui-core/build/reports','scripts/fixtures/consumer-ui-core/build/test-results','scripts/fixtures/consumer-ui-core/build/outputs','scripts/fixtures/consumer-ui-studio/build/reports','scripts/fixtures/consumer-ui-studio/build/test-results','scripts/fixtures/consumer-ui-studio/build/outputs','scripts/fixtures/consumer-runtime-observe/build/reports','scripts/fixtures/consumer-runtime-observe/build/test-results','scripts/fixtures/consumer-runtime-observe/build/outputs') | Where-Object { Test-Path -LiteralPath $_ })
if ($paths.Count -gt 0) {
    & tar -czf reports.tgz @paths
    if ($LASTEXITCODE -ne 0 -and $code -eq 0) { $code = $LASTEXITCODE }
} else {
    & tar -czf reports.tgz --files-from NUL
    if ($LASTEXITCODE -ne 0 -and $code -eq 0) { $code = $LASTEXITCODE }
}
exit $code

