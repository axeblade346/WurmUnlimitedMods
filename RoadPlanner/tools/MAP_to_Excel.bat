@echo off
rem Double-click: lists the tiles of the newest combined_*.MAP in this folder in an Excel file.
rem Or drag .MAP files onto it. The result, <name>_tiles.xlsx, is saved next to the .MAP.
rem Filter the Tile / Trees ^& bushes columns in Excel for Oak tree, Tar, Clay ...
cd /d "%~dp0"
python "%~dp0map_to_excel.py" %*
echo.
pause
