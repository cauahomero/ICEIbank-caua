@echo off
setlocal
for /f "usebackq tokens=1,* delims==" %%a in ("%~dp0.env") do if "%%a"=="TOKEN_INTERNO" set "TOKEN_INTERNO=%%b"
for /f "tokens=2 delims=:." %%c in ('chcp') do set "CP_ORIGINAL=%%c"
chcp 65001 > nul
node "%~dp0agencia\transacoes.js"
chcp %CP_ORIGINAL% > nul
