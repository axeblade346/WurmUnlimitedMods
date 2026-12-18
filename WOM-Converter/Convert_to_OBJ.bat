@echo off
rem Drag one or more folders (or .wom files) onto this file to convert them to .obj.
rem A folder X is converted into X_obj next to it (e.g. D:\WurmJars\pmk -> D:\WurmJars\pmk_obj),
rem with textures and mappings.txt (the one next to wom_tool.py), like: wom_tool.py batch X
rem A .wom file is converted next to itself (name.obj, name.mtl, name.womdata.json); an old .xsi file too.
rem (For folders of .xsi files use Convert_XSI_to_OBJ.bat.)
setlocal
set "PY=py"
where python >nul 2>nul && set "PY=python"
if "%~1"=="" (
  echo Drag a folder of .wom files ^(or .wom files^) onto this file.
  echo Example: D:\WORKSPACE\WurmJars\pmk  -^>  D:\WORKSPACE\WurmJars\pmk_obj
  pause
  goto :eof
)
:next
if "%~1"=="" goto done
if exist "%~1\*" (
  echo.
  echo ===== %~1  -^>  %~1_obj
  %PY% "%~dp0wom_tool.py" batch "%~1"
) else if /i "%~x1"==".wom" (
  echo.
  echo ===== %~1
  %PY% "%~dp0wom_tool.py" wom2obj "%~1"
) else if /i "%~x1"==".xsi" (
  echo.
  echo ===== %~1
  %PY% "%~dp0wom_tool.py" xsi2obj "%~1"
) else (
  echo Skipped %~1 ^(not a folder or .wom or .xsi file^)
)
shift
goto next
:done
echo.
echo Finished.
pause
