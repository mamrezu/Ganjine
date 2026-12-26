@echo off
chcp 65001 >nul
setlocal
cd /d "%~dp0"

echo ==================================================
echo   Iran Antique Daily Coin & Banknote Price Sync
echo ==================================================

if not exist ".venv\Scripts\python.exe" (
    echo [1/3] Creating Python virtual environment...
    python -m venv .venv
    if errorlevel 1 (
        echo ERROR: Python not found. Install Python 3.10+ and check "Add Python to PATH".
        pause
        exit /b 1
    )
)

echo [2/3] Checking required packages...
".venv\Scripts\python.exe" -m pip install --upgrade pip --quiet
".venv\Scripts\python.exe" -m pip install -r requirements.txt --quiet

echo [3/3] Running daily price scraper...
".venv\Scripts\python.exe" scraper.py --output catalog.json --log scraper.log

if errorlevel 1 (
    echo.
    echo Finished with warnings/errors. Check scraper.log for details.
) else (
    echo.
    echo Done! Updated catalog.json is ready to import into the app.
)

timeout /t 5 >nul
