# Build core module and run JUnit tests (PowerShell, Windows).
# Usage: powershell -ExecutionPolicy Bypass -File run_tests.ps1 [TestClassName]
param([string]$Filter = "")

$ErrorActionPreference = "Stop"

$Root = "D:\AccessiblePhone"
$Tool = "$Root\.toolchain"
$JDK = "$Tool\jdk17\jdk-17.0.21.1+2\bin\java.exe"

$CompilerCp = "$Tool\kotlin-compiler-embeddable-2.2.20.jar;$Tool\kotlin-stdlib-2.2.20.jar;$Tool\kotlin-reflect-2.2.20.jar;$Tool\trove4j.jar;$Tool\kotlinx-coroutines-core-jvm.jar;$Tool\kotlin-annotations-jvm.jar"
$StdlibCp = "$Tool\kotlin-stdlib-2.2.20.jar;$Tool\kotlin-annotations-jvm.jar"
$TestCp = "$Tool\junit-4.13.2.jar;$Tool\hamcrest-core-1.3.jar"

$MainSrc = "$Root\core\src\main\java"
$TestSrc = "$Root\core\src\test\java"
$Out = "$Root\.build\classes"
$TestOut = "$Root\.build\test-classes"
$Build = "$Root\.build"
$KHome = "$Tool\khome"

New-Item -ItemType Directory -Force -Path $Out, $TestOut, $Build | Out-Null

$mainFiles = Get-ChildItem -Path $MainSrc -Recurse -Filter "*.kt" | ForEach-Object { $_.FullName }
$testFiles = Get-ChildItem -Path $TestSrc -Recurse -Filter "*.kt" | ForEach-Object { $_.FullName }

$mainArg = "$Build\main-sources.txt"
$testArg = "$Build\test-sources.txt"
$utf8NoBom = New-Object System.Text.UTF8Encoding($false)
[System.IO.File]::WriteAllLines($mainArg, $mainFiles, $utf8NoBom)
[System.IO.File]::WriteAllLines($testArg, $testFiles, $utf8NoBom)

Write-Host "==> compile main ($($mainFiles.Count) files)"
& $JDK -cp $CompilerCp org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -kotlin-home $KHome -no-reflect -classpath $StdlibCp -d $Out "@$mainArg"
if ($LASTEXITCODE -ne 0) { Write-Host "main compile failed"; exit 1 }

Write-Host "==> compile test ($($testFiles.Count) files)"
& $JDK -cp $CompilerCp org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -kotlin-home $KHome -no-reflect -classpath "$StdlibCp;$TestCp;$Out" -d $TestOut "@$testArg"
if ($LASTEXITCODE -ne 0) { Write-Host "test compile failed"; exit 1 }

Write-Host "==> run JUnit tests"
$RunCp = "$TestOut;$Out;$StdlibCp;$TestCp"
if ($Filter -ne "") {
  & $JDK -cp $RunCp org.junit.runner.JUnitCore $Filter
  exit $LASTEXITCODE
}

# Auto-discover all *Test classes compiled under test-classes
$testClasses = @(Get-ChildItem -Path $TestOut -Recurse -Filter "*Test.class" | ForEach-Object {
  $_.FullName.Substring($TestOut.Length + 1).Replace("\", ".").Replace(".class", "")
})
if ($testClasses.Count -eq 0) { Write-Host "no test classes found"; exit 1 }
Write-Host ("==> discovered test classes: " + ($testClasses -join ", "))
& $JDK -cp $RunCp org.junit.runner.JUnitCore $testClasses
exit $LASTEXITCODE
