@echo off
rem Local LiveKit server for testing live radio (see docs/live-funk.md).
rem The program itself is downloaded into tools\livekit\bin (not in Git).
cd /d "%~dp0"
title Traffic Jam LiveKit (Test)
bin\server\livekit-server.exe --config livekit-dev.yaml
