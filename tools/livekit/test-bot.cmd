@echo off
rem Test bot for live radio: joins a room on the local LiveKit test server and sends test audio,
rem so you hear something on the phone. Usage: test-bot.cmd jam-<groupId>   (room name)
rem Uses only the local test key from livekit-dev.yaml.
cd /d "%~dp0"
if "%~1"=="" (
  echo Usage: test-bot.cmd ROOM   e.g. jam-1234...
  exit /b 1
)
bin\cli\lk.exe load-test --url ws://127.0.0.1:7880 --api-key local-test --api-secret local-test-secret-only-for-this-pc-0001 --room %1 --audio-publishers 1 --duration 15m
