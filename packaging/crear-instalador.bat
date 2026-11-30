@echo off
setlocal
cd /d "%~dp0.."

rem ---- Ajustes ----
set NOMBRE=FacturasExcel
set VERSION=1.0.0
set JAR=target\facturas-excel-%VERSION%.jar
set CARPETA_MENU=Horneando Deseos
rem Identificador fijo: asi las versiones futuras ACTUALIZAN la instalada en lugar de duplicarla
set UUID_APP=d453e069-1411-48d7-ad97-391ce5aff16a

if not exist "%JAR%" goto sinjar

rem ---- WiX Toolset (jpackage lo necesita para crear el instalador) ----
set HAYWIX=0
where candle >nul 2>nul
if not errorlevel 1 set HAYWIX=1
where wix >nul 2>nul
if not errorlevel 1 set HAYWIX=1
if "%HAYWIX%"=="0" goto sinwix

set JPACKAGE=jpackage
where jpackage >nul 2>nul
if errorlevel 1 set JPACKAGE=%USERPROFILE%\.jdks\openjdk-27\bin\jpackage.exe
if not exist "%JPACKAGE%" if /i not "%JPACKAGE%"=="jpackage" goto sinjpackage

if exist dist\input rmdir /s /q dist\input
mkdir dist\input
copy /y "%JAR%" dist\input\ >nul

"%JPACKAGE%" --type exe --name %NOMBRE% --app-version %VERSION% --vendor "Horneando Deseos" ^
  --input dist\input --main-jar facturas-excel-%VERSION%.jar --main-class com.horneando.facturas.App ^
  --icon packaging\icono.ico ^
  --add-modules java.desktop,java.logging,java.xml,java.naming,java.sql,java.prefs,java.management ^
  --win-menu --win-menu-group "%CARPETA_MENU%" --win-shortcut --win-dir-chooser --win-per-user-install ^
  --win-upgrade-uuid %UUID_APP% ^
  --dest dist
if errorlevel 1 goto fallo

echo.
echo Listo: dist\%NOMBRE%-%VERSION%.exe
echo Ese archivo es el instalador: copialo donde quieras y ejecutalo.
exit /b 0

:sinjar
echo No encuentro %JAR%
echo Genera primero el jar en IntelliJ: Maven, Lifecycle, clean y package.
exit /b 1

:sinwix
echo Falta WiX Toolset, que jpackage necesita para crear instaladores.
echo Instala WiX 3.14 desde https://github.com/wixtoolset/wix3/releases  ^(archivo wix314.exe^)
echo y vuelve a abrir la terminal de IntelliJ antes de repetir.
exit /b 1

:sinjpackage
echo No encuentro jpackage. Instala un JDK 17 o superior o revisa la ruta dentro de este archivo.
exit /b 1

:fallo
echo jpackage ha fallado. Copia el mensaje de arriba y pegamelo.
exit /b 1
