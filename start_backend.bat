@echo off
title Samgyupsal System - Realtime Backend Server
echo ===================================================
echo Starting Samgyupsal Central Backend (MS SQL CE API)
echo Listening on port 5000 (accessible to all emulators)
echo ===================================================

cd /d "%~dp0"

:: 1. Check for standalone self-contained executable first (requires ZERO .NET installed!)
if exist "%~dp0backend_somee\standalone\backend_somee.exe" (
    echo [OK] Running self-contained standalone backend...
    cd /d "%~dp0backend_somee\standalone"
    backend_somee.exe
    goto end
)

if exist "%~dp0backend_somee.exe" (
    echo [OK] Running standalone backend...
    backend_somee.exe
    goto end
)

:: 2. Fall back to installed dotnet SDK / runtime if present
set "PATH=C:\Program Files\dotnet;%PATH%"
cd /d "%~dp0backend_somee"

if exist "C:\Program Files\dotnet\dotnet.exe" (
    "C:\Program Files\dotnet\dotnet.exe" run --urls "http://0.0.0.0:5000"
    goto end
)

where dotnet >nul 2>nul
if %errorlevel% equ 0 (
    dotnet run --urls "http://0.0.0.0:5000"
    goto end
)

:: 3. If neither is found, provide clear instructions
echo.
echo [!] .NET 9 SDK / Runtime is not installed on this machine,
echo     and the self-contained 'backend_somee.exe' was not found.
echo.
echo Quick Fix Options:
echo   1. Copy the 'backend_somee\standalone' folder from your PC to this laptop.
echo      (It has 'backend_somee.exe' which runs with ZERO installation needed!)
echo   2. OR install .NET 9 from: https://dotnet.microsoft.com/download/dotnet/9.0
echo.

:end
pause
