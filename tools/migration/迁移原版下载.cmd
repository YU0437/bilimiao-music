@echo off
setlocal
chcp 65001 >nul
set "ADB=adb.exe"
if exist "%USERPROFILE%\Android\Sdk\platform-tools\adb.exe" set "ADB=%USERPROFILE%\Android\Sdk\platform-tools\adb.exe"
if exist "%LOCALAPPDATA%\Android\Sdk\platform-tools\adb.exe" set "ADB=%LOCALAPPDATA%\Android\Sdk\platform-tools\adb.exe"
if defined ANDROID_HOME if exist "%ANDROID_HOME%\platform-tools\adb.exe" set "ADB=%ANDROID_HOME%\platform-tools\adb.exe"
if exist "%~dp0platform-tools\adb.exe" set "ADB=%~dp0platform-tools\adb.exe"
if exist "%~dp0adb.exe" set "ADB=%~dp0adb.exe"
set "TRANSFER=%~dp0copy-downloads.sh"
echo.
echo    bilimiao   /   从原版迁移下载
echo.
echo 请只连接需要迁移的一台手机。请保留原版，打开一次改版，并暂停两边正在进行的下载。
echo 本工具只在手机内复制已完成的下载，不读取登录凭据，不覆盖已有下载。
echo.
if not exist "%TRANSFER%" goto nofile
"%ADB%" version >nul 2>nul
if errorlevel 1 goto noadb
set "DEVICE="
for /f "delims=" %%i in ('""%ADB%" -d get-serialno 2^>nul"') do set "DEVICE=%%i"
if not defined DEVICE goto nophone
if /i "%DEVICE%"=="unknown" goto nophone
echo 目标手机
"%ADB%" -s "%DEVICE%" shell getprop ro.product.model
if errorlevel 1 goto nophone
echo.
"%ADB%" -s "%DEVICE%" shell -T "tr -d '\r' | sh -s -- check" < "%TRANSFER%"
if errorlevel 1 goto failed
if /i "%~1"=="--check" exit /b 0
echo.
choice /c YN /n /m "确认在这台手机内迁移？按 Y 开始，按 N 退出。"
if errorlevel 2 exit /b 0
if not errorlevel 1 exit /b 1
"%ADB%" -s "%DEVICE%" shell -T "tr -d '\r' | sh -s -- copy" < "%TRANSFER%"
if errorlevel 1 goto failed
echo.
echo 确认导入成功后，可在开发者选项中关闭 USB 调试。
pause
exit /b 0
:noadb
echo 未找到 adb。请将 Android SDK Platform-Tools 的 platform-tools 文件夹放到此工具旁。
goto failed
:nofile
echo 缺少 copy-downloads.sh。请先解压整个迁移工具文件夹。
goto failed
:nophone
echo 请只连接一台手机，解锁后允许此电脑进行 USB 调试，再重试。
:failed
if /i not "%~1"=="--check" pause
exit /b 1
