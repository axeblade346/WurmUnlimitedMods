@echo off
rem Drag old Softimage .xsi models, or folders with them, onto this file to convert them to .obj for Blender.
rem A folder X is converted into X_obj next to it (same subfolders); an .xsi file is converted next to itself.
rem The texture each material uses is copied next to the .obj. Like: wom_tool.py xsi2obj X
setlocal
set "PY=py"
where python >nul 2>nul && set "PY=python"
if "%~1"=="" (
  echo Drag .xsi files or a folder with .xsi files onto this file.
  echo Example: D:\WORKSPACE\CLEANUP\Wurm Dae models  -^>  D:\WORKSPACE\CLEANUP\Wurm Dae models_obj
  pause
  goto :eof
)
:next
if "%~1"=="" goto done
if exist "%~1\*" (
  echo.
  echo ===== %~1  -^>  %~1_obj
  %PY% "%~dp0wom_tool.py" xsi2obj "%~1"
) else if /i "%~x1"==".xsi" (
  %PY% "%~dp0wom_tool.py" xsi2obj "%~1"
) else (
  echo Skipped %~1 ^(not a folder or .xsi file^)
)
shift
goto next
:done
echo.
echo Finished.
pause
