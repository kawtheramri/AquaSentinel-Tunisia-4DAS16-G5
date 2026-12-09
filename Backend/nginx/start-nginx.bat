@echo off
setlocal
cd /d "%~dp0"
set "RUNTIME=%~dp0runtime"

if not exist "%RUNTIME%\nginx.exe" (
    echo [ERREUR] nginx est introuvable dans "%RUNTIME%".
    echo Lancez d'abord :  powershell -ExecutionPolicy Bypass -File "%~dp0install-nginx.ps1"
    exit /b 1
)

tasklist /FI "IMAGENAME eq nginx.exe" 2>nul | find /I "nginx.exe" >nul
if not errorlevel 1 (
    echo [INFO] nginx semble deja demarre. Utilisez stop-nginx.bat avant de relancer.
    exit /b 1
)

echo Copie de la configuration...
copy /Y "%~dp0nginx.conf" "%RUNTIME%\conf\nginx.conf" >nul
if errorlevel 1 (
    echo [ERREUR] Impossible de copier nginx.conf.
    exit /b 1
)

rem nginx sous Windows refuse le BOM UTF-8 : on retire le BOM eventuel.
set "NGINX_CONF=%RUNTIME%\conf\nginx.conf"
powershell -NoProfile -ExecutionPolicy Bypass -Command "$p=$env:NGINX_CONF; $t=[IO.File]::ReadAllText($p); [IO.File]::WriteAllText($p,$t,(New-Object System.Text.UTF8Encoding($false)))"
if errorlevel 1 (
    echo [ERREUR] Impossible de normaliser nginx.conf en UTF-8 sans BOM.
    exit /b 1
)

echo Verification de la configuration...
"%RUNTIME%\nginx.exe" -p "%RUNTIME%/" -t
if errorlevel 1 (
    echo [ERREUR] Configuration nginx invalide.
    exit /b 1
)

echo Demarrage de nginx...
set "NGINX_EXE=%RUNTIME%\nginx.exe"
set "NGINX_PREFIX=%RUNTIME%/"
powershell -NoProfile -Command "Start-Process -FilePath $env:NGINX_EXE -ArgumentList @('-p', $env:NGINX_PREFIX) -WindowStyle Hidden"

rem Attente de l'ouverture du port 8888 (max ~10 s)
set /a tries=0
:wait
ping -n 2 127.0.0.1 >nul
netstat -ano | findstr ":8888" | findstr "LISTENING" >nul
if not errorlevel 1 goto ready
set /a tries+=1
if %tries% lss 10 goto wait
echo [ATTENTION] nginx n'a pas ouvert le port 8888. Voir "%RUNTIME%\logs\error.log".
exit /b 1

:ready
echo.
echo ==========================================================
echo   AquaSentinel HA - point d'entree unique
echo   Swagger : http://localhost:8888/swagger-ui.html
echo   API     : http://localhost:8888/api/...
echo   Sante   : http://localhost:8888/nginx-health
echo ==========================================================
echo.
endlocal
