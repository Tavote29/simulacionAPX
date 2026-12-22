@echo off
rem Lanzador del simulador APX (Windows: cmd o PowerShell). Toda la logica esta en tools\Sim.java.
pushd "%~dp0"
java tools\Sim.java %*
set SIM_EXIT=%ERRORLEVEL%
popd
exit /b %SIM_EXIT%
