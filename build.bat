@echo off
REM 构建脚本：设置本地工具链环境并执行 Gradle 任务
setlocal

set "ROOT=D:\AccessiblePhone"
set "ANDROID_HOME=%ROOT%\.toolchain\android-sdk"
set "ANDROID_SDK_ROOT=%ANDROID_HOME%"
set "JAVA_HOME=%ROOT%\.toolchain\jdk17\jdk-17.0.21.1+2"
set "GRADLE=%ROOT%\.toolchain\gradle-8.7\bin\gradle.bat"

cd /d "%ROOT%"
call "%GRADLE%" %*
exit /b %ERRORLEVEL%
