@echo off
title Traffic Jam - Android Auto Simulator
echo ================================================
echo   Android Auto Simulator (Desktop Head Unit)
echo ================================================
echo.
echo Vorher am Handy (per USB verbunden):
echo   Android Auto - Menue (3 Punkte) - "Server fuer Haupteinheit starten"
echo.
"%LOCALAPPDATA%\Android\Sdk\platform-tools\adb.exe" forward tcp:5277 tcp:5277
cd /d "%~dp0tools\desktop-head-unit"
desktop-head-unit.exe
pause
