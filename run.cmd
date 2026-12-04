@echo off
setlocal
cd /d "%~dp0"
if not exist "target\dorm-repair-system.jar" (
    echo Please build first: mvnw.cmd verify
    pause
    exit /b 1
)
if defined JAVA_HOME (
    "%JAVA_HOME%\bin\java.exe" -jar "target\dorm-repair-system.jar"
) else (
    java -jar "target\dorm-repair-system.jar"
)
if errorlevel 1 pause
