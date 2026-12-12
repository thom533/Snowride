@echo off
setlocal
cd /d "%~dp0"
if not exist out mkdir out
(for /r src %%f in (*.java) do @echo "%%f"
 for /r tests %%f in (*.java) do @echo "%%f") > out\sources.txt
javac -encoding UTF-8 -d out @out\sources.txt
exit /b %errorlevel%
