@echo off
rem Puts AsheronTV on a TV from a Windows PC, or takes it off again. See HOW-TO-INSTALL.txt.
setlocal
cd /d "%~dp0"
set "adb=platform-tools\adb.exe"
if exist "%adb%" goto menu
echo Getting Google's Android tools (adb), about 10 MB...
powershell -NoProfile -ExecutionPolicy Bypass -Command "$ProgressPreference='SilentlyContinue'; $ErrorActionPreference='Stop'; [Net.ServicePointManager]::SecurityProtocol='Tls12'; Invoke-WebRequest 'https://dl.google.com/android/repository/platform-tools-latest-windows.zip' -OutFile tools.zip; Expand-Archive tools.zip -DestinationPath . -Force; Remove-Item tools.zip"
if not exist "%adb%" set "why=That did not work. Is there an internet connection? Did you unpack the whole zip?" & goto stop
:menu
set "what=" & set "ip=" & set "pair=" & set "saver=" & set "yes=" & set "s="
echo.
echo 1  Install or update AsheronTV
echo 2  Remove AsheronTV and bring the old launcher back
set /p "what=Your choice: "
if "%what%"=="1" goto address
if "%what%"=="2" goto address
set "why=Nothing was changed." & goto stop
:address
set /p "ip=Address of the TV (for example 192.168.1.50): "
if "%ip%"=="" set "why=Nothing was changed." & goto stop
set "tv=%ip%"
echo %ip%| find ":" >nul
if errorlevel 1 set "tv=%ip%:5555"
set /p "pair=Does the TV show a pairing code? Most do not. (y/N) "
if /i not "%pair%"=="y" goto connect
set /p "at=Address and port beside the code: "
set /p "code=The code: "
"%adb%" pair %at% %code%
:connect
"%adb%" connect %tv%
echo If the TV asks to allow debugging: choose Always allow, then OK.
set n=0
:wait
"%adb%" -s %tv% get-state 2>nul | find "device" >nul
if not errorlevel 1 goto connected
set /a n+=1
if %n% geq 30 set "why=The TV does not answer. Is debugging on, and is the address right?" & goto stop
ping -n 3 127.0.0.1 >nul
"%adb%" connect %tv% >nul 2>&1
goto wait
:connected
set "sh=/data/local/tmp/asherontv.sh"
"%adb%" -s %tv% push on-tv.sh %sh% >nul
if errorlevel 1 set "why=Could not copy to the TV." & goto stop
if "%what%"=="1" goto install
"%adb%" -s %tv% shell sh %sh% remove
if errorlevel 1 set "why=AsheronTV was not removed." & goto stop
set "why=Done. The TV is as it was." & goto stop
:install
set /p "s=Also use its arcade game as the screensaver, after 5 minutes? (y/N) "
if /i "%s%"=="y" set "saver=saver"
"%adb%" -s %tv% install -r AsheronTV.apk
if errorlevel 1 set "why=The TV did not take the app. It needs Android 9 or newer." & goto stop
"%adb%" -s %tv% shell sh %sh% setup %saver%
set end=%errorlevel%
if "%end%"=="0" goto done
if not "%end%"=="3" goto nothome
echo.
echo The TV keeps its own launcher in front. AsheronTV can turn that one off.
echo It is not deleted: choice 2 of this installer turns it on again.
set /p "yes=Turn it off? (y/N) "
if /i not "%yes%"=="y" set "why=Left as it was. You can open AsheronTV from the list of apps." & goto stop
"%adb%" -s %tv% shell sh %sh% replace
if errorlevel 1 goto nothome
:done
echo.
echo Done. AsheronTV is the home screen now.
set "why=Before you ever uninstall it: use choice 2 here, so that the old launcher comes back." & goto stop
:nothome
set "why=AsheronTV is installed, but it is not the home screen."
:stop
echo.
echo %why%
pause
