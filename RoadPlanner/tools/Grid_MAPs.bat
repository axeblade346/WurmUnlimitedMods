@echo off
rem Double-click: everything in this RoadPlanner folder, cut into 256 x 256 squares for DeedPlanner 3.
rem Or drag one big .MAP (or files / folders) onto it. Squares go in the "squares" folder here.
cd /d "%~dp0"
if not exist squares mkdir squares
python "%~dp0combine_maps.py" %* --grid 256 -o "%~dp0squares\squares.MAP"
echo.
pause
