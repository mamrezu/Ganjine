# Windows PowerShell Daily Runner for Iran Antique Scraper
# Run manually or schedule via Windows Task Scheduler.

$ErrorActionPreference = "Stop"
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8
Set-Location -Path $PSScriptRoot

$VenvPython = Join-Path $PSScriptRoot ".venv\Scripts\python.exe"

if (-not (Test-Path $VenvPython)) {
    Write-Host "[1/3] Creating virtual environment (.venv)..." -ForegroundColor Cyan
    python -m venv .venv
}

Write-Host "[2/3] Installing/updating dependencies..." -ForegroundColor Cyan
& $VenvPython -m pip install --upgrade pip --quiet
& $VenvPython -m pip install -r requirements.txt --quiet

Write-Host "[3/3] Running Iran Antique scraper..." -ForegroundColor Cyan
& $VenvPython scraper.py --output catalog.json --log scraper.log

Write-Host "Complete! Check catalog.json and scraper.log in $PSScriptRoot" -ForegroundColor Green
