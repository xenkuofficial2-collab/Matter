@echo off
setlocal EnableExtensions
cd /d "%~dp0"
set "REPO_URL=https://github.com/xenkuofficial2-collab/Matter.git"
set "REPO_DIR=%~dp0Matter-repo"
where git >nul 2>nul
if errorlevel 1 (echo ERROR: Install Git for Windows first.& pause& exit /b 1)
if not exist "%REPO_DIR%\.git" (
  if exist "%REPO_DIR%" rmdir /s /q "%REPO_DIR%"
  git clone "%REPO_URL%" "%REPO_DIR%"
  if errorlevel 1 goto fail
) else (
  git -C "%REPO_DIR%" pull --rebase
  if errorlevel 1 goto fail
)
if not exist "%~dp0recovered-apk\AndroidManifest.xml" (echo Missing recovered-apk folder.& goto fail)
robocopy "%~dp0recovered-apk" "%REPO_DIR%\recovered-apk" /E /COPY:DAT /R:2 /W:2
if errorlevel 8 goto fail
robocopy "%~dp0reconstructed-project" "%REPO_DIR%\reconstructed-project" /E /COPY:DAT /R:2 /W:2
if errorlevel 8 goto fail
copy /Y "%~dp0README-FIRST.txt" "%REPO_DIR%\README-FIRST.txt" >nul
git -C "%REPO_DIR%" add README-FIRST.txt recovered-apk reconstructed-project
git -C "%REPO_DIR%" diff --cached --quiet
if not errorlevel 1 (echo No new changes to upload.& pause& exit /b 0)
git -C "%REPO_DIR%" commit -m "Add Keyflaw APK recovery snapshot"
if errorlevel 1 goto fail
git -C "%REPO_DIR%" push
if errorlevel 1 goto fail
echo Upload complete: https://github.com/xenkuofficial2-collab/Matter
pause
exit /b 0
:fail
echo Upload failed. Review the Git error above.
pause
exit /b 1
