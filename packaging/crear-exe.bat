@echo off
setlocal
cd /d "%~dp0.."

set JAR=target\facturas-excel-1.0.0.jar
if not exist "%JAR%" goto sinjar

set JPACKAGE=jpackage
where jpackage >nul 2>nul
if errorlevel 1 set JPACKAGE=%USERPROFILE%\.jdks\openjdk-27\bin\jpackage.exe
if not exist "%JPACKAGE%" if /i not "%JPACKAGE%"=="jpackage" goto sinjpackage

if exist dist rmdir /s /q dist
mkdir dist\input
copy /y "%JAR%" dist\input\ >nul

"%JPACKAGE%" --type app-image --name FacturasExcel --app-version 1.0.0 --vendor "Horneando Deseos" ^
  --input dist\input --main-jar facturas-excel-1.0.0.jar --main-class com.horneando.facturas.App ^
  --icon packaging\icono.ico ^
  --add-modules java.desktop,java.logging,java.xml,java.naming,java.sql,java.prefs,java.management ^
  --dest dist
if errorlevel 1 goto fallo

echo.
echo Listo: dist\FacturasExcel\FacturasExcel.exe
echo Para repartirlo, comprime la carpeta dist\FacturasExcel en un zip.
exit /b 0

:sinjar
echo No encuentro %JAR%
echo Genera primero el jar en IntelliJ: Maven, Lifecycle, clean y package.
exit /b 1

:sinjpackage
echo No encuentro jpackage. Instala un JDK 17 o superior o revisa la ruta dentro de este archivo.
exit /b 1

:fallo
echo jpackage ha fallado. Copia el mensaje de arriba y pegamelo.
exit /b 1
