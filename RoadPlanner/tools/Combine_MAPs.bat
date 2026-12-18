@echo off
rem Double-click: combines everything in this RoadPlanner folder (your rp exports and all autosaves).
rem Or drag .MAP files / folders onto it to combine just those.
rem The result, combined_<date-time>.MAP, is saved here in the RoadPlanner folder.
rem Where maps overlap the newer day wins; on the same day an autosave beats an export.
cd /d "%~dp0"
python "%~dp0combine_maps.py" %*
echo.
pause
