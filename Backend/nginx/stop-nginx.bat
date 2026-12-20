@echo off
setlocal
cd /d "%~dp0"
set "RUNTIME=%~dp0runtime"

if not exist "%RUNTIME%\nginx.exe" (
    echo [ERREUR] nginx est introuvable dans "%RUNTIME%".
    exit /b 1
)

tasklist /FI "IMAGENAME eq nginx.exe" 2>nul | find /I "nginx.exe" >nul
if errorlevel 1 (
    echo [INFO] nginx n'est pas demarre.
    exit /b 0
)

echo Arret de nginx...
"%RUNTIME%\nginx.exe" -p "%RUNTIME%/" -s stop

rem Attente de l'arret propre (max ~10 s)
set /a tries=0
:wait
ping -n 2 127.0.0.1 >nul
tasklist /FI "IMAGENAME eq nginx.exe" 2>nul | find /I "nginx.exe" >nul
if errorlevel 1 goto stopped
set /a tries+=1
if %tries% lss 5 goto wait

echo [ATTENTION] nginx ne repond pas a l'arret propre, arret force...
taskkill /IM nginx.exe /F >nul 2>&1

:stopped
echo [OK] nginx est arrete.
endlocal
