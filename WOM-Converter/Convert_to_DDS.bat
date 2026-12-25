@echo off
rem Drag .png / .jpg / .tga / .bmp pictures, or folders with them, onto this file to make .dds textures.
rem Each .dds is written next to its picture: DXT1, or DXT5 for see-through pictures and normal maps (_n),
rem with mipmaps. Like: wom_tool.py todds X
setlocal
set "PY=py"
where python >nul 2>nul && set "PY=python"
if "%~1"=="" (
  echo Drag pictures ^(.png .jpg .tga .bmp^) or a folder with pictures onto this file.
  echo Example: D:\MyPack\textures\ice_cube.png  -^>  D:\MyPack\textures\ice_cube.dds
  pause
  goto :eof
)
:next
if "%~1"=="" goto done
if exist "%~1\*" (
  echo.
  echo ===== %~1
  %PY% "%~dp0wom_tool.py" todds "%~1"
) else (
  for %%E in (.png .jpg .jpeg .tga .bmp) do if /i "%~x1"=="%%E" %PY% "%~dp0wom_tool.py" todds "%~1"
)
shift
goto next
:done
echo.
echo Finished.
pause
