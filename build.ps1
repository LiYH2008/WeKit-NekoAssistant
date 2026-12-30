param(
    [Parameter(Mandatory = $true)][string]$Jdk,
    [Parameter(Mandatory = $true)][string]$AndroidJar,
    [Parameter(Mandatory = $true)][string]$R8Jar,
    [string]$BeanShellJar
)

$ErrorActionPreference = 'Stop'
$PSNativeCommandUseErrorActionPreference = $true
$project = $PSScriptRoot
$java = Join-Path $Jdk 'bin/java.exe'
$javac = Join-Path $Jdk 'bin/javac.exe'
$jar = Join-Path $Jdk 'bin/jar.exe'
$scratch = Join-Path ([System.IO.Path]::GetTempPath()) ('neko-build-' + [guid]::NewGuid().ToString('N'))
$classes = Join-Path $scratch 'classes'
$testClasses = Join-Path $scratch 'tests'
$payload = Join-Path $scratch 'payload.jar'
$scriptDir = Join-Path $project 'script/neko-assistant'
$dist = Join-Path $project 'dist'
$versionLine = Get-Content (Join-Path $scriptDir 'info.prop') | Where-Object { $_ -match '^version=' }
$version = $versionLine.Substring('version='.Length)

try {
    New-Item -ItemType Directory -Path $scratch,$classes,$testClasses,$dist -Force | Out-Null
    $sources = (Get-ChildItem (Join-Path $project 'src/main/java') -Recurse -Filter '*.java').FullName
    & $javac '-J-Dfile.encoding=UTF-8' --release 8 -encoding UTF-8 '-Xlint:all,-options,-classfile' -Werror -cp $AndroidJar -d $classes $sources
    if ($LASTEXITCODE -ne 0) { throw 'Java 源码编译失败' }

    $tests = (Get-ChildItem (Join-Path $project 'tests') -Filter '*Test.java').FullName
    & $javac '-J-Dfile.encoding=UTF-8' --release 8 -encoding UTF-8 '-Xlint:all,-options' -Werror -cp $classes -d $testClasses $tests
    if ($LASTEXITCODE -ne 0) { throw '测试源码编译失败' }
    & $java '-Dfile.encoding=UTF-8' -cp "$classes;$testClasses" neko.wekit.NekoTest
    if ($LASTEXITCODE -ne 0) { throw 'JVM 测试失败' }
    if ($BeanShellJar) {
        & $java '-Dfile.encoding=UTF-8' --add-opens=java.base/java.lang=ALL-UNNAMED --add-opens=java.base/java.io=ALL-UNNAMED -cp "$testClasses;$BeanShellJar" neko.wekit.EntryTest (Join-Path $scriptDir 'main.java')
        if ($LASTEXITCODE -ne 0) { throw 'BeanShell 入口测试失败' }
    }

    & $jar cf $payload -C $classes .
    if ($LASTEXITCODE -ne 0) { throw 'Java 归档失败' }
    & $java -cp $R8Jar com.android.tools.r8.D8 --release --min-api 28 --lib $AndroidJar --output $scratch $payload
    if ($LASTEXITCODE -ne 0) { throw 'DEX 构建失败' }
    $dex = Join-Path $scratch 'classes.dex'
    Copy-Item -LiteralPath $dex -Destination (Join-Path $scriptDir 'neko.dex') -Force
    $staged = Join-Path $scratch 'neko-assistant'
    New-Item -ItemType Directory -Path $staged | Out-Null
    Copy-Item -LiteralPath (Join-Path $scriptDir 'main.java'),(Join-Path $scriptDir 'info.prop'),$dex,(Join-Path $project 'LICENSE') -Destination $staged
    Move-Item -LiteralPath (Join-Path $staged 'classes.dex') -Destination (Join-Path $staged 'neko.dex')
    $zip = Join-Path $dist "wekit-neko-assistant-$version.zip"
    Compress-Archive -LiteralPath $staged -DestinationPath $zip -Force
    Get-FileHash -Algorithm SHA256 -LiteralPath $zip | Format-List
} finally {
    if (Test-Path -LiteralPath $scratch) {
        $actual = (Resolve-Path -LiteralPath $scratch).ProviderPath
        $expected = [IO.Path]::GetFullPath($scratch)
        if ($actual -eq $expected -and (Split-Path $actual -Leaf) -match '^neko-build-[0-9a-f]{32}$') {
            Remove-Item -LiteralPath $actual -Recurse -Force
        }
    }
}
