@echo off
rem Asks which of your characters Launch_Players.bat starts, and on which server. Run it again to change them.
cd /d "%~dp0"
title Launch players - setup
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0launch_players.ps1" -Setup
pause
