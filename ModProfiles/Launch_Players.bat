@echo off
rem Starts every player in Launch_Players.txt, one after the other, each with its own mods (Mod Profiles).
cd /d "%~dp0"
title Launch players
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0launch_players.ps1"
pause
