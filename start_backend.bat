@echo off
title Samgyupsal System - Realtime Backend Server
echo ===================================================
echo Starting Samgyupsal Central Backend (MS SQL CE API)
echo Listening on port 5000 (accessible to all emulators)
echo ===================================================

:: Add standard .NET installation folder to PATH
set "PATH=C:\Program Files\dotnet;%PATH%"

cd /d "%~dp0backend_somee"

if exist "C:\Program Files\dotnet\dotnet.exe" (
    "C:\Program Files\dotnet\dotnet.exe" run --urls "http://0.0.0.0:5000"
) else (
    dotnet run --urls "http://0.0.0.0:5000"
)

pause
