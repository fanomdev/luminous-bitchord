@echo off
REM Bind to all interfaces so an emulator (10.0.2.2) or a physical device on the LAN can reach it.
cd /d "%~dp0"
python -m uvicorn app.main:app --host 0.0.0.0 --port 8000
