@echo off
rem Double-click: cut a deed (with tiles around it) or an area out of the newest combined_*.MAP here.
rem Or drag a .MAP onto it to cut from that one. Cuts are saved in the cuts folder.
rem It asks what to cut: a deed name, "list", or four numbers X1 Y1 X2 Y2 (game tiles).
cd /d "%~dp0"
python "%~dp0cut_map.py" %*
echo.
pause
