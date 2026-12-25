@echo off
rem Tidies up after a Launch_Players run that was cut off: continue it, clean up, or undo it.
cd /d "%~dp0"
title Launch players - tidy up
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0launch_players.ps1" -Recover
pause
