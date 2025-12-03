@echo off
:loop
echo (Re)starting Tunnel...
ssh -R 80:localhost:8080 localhost.run
timeout /t 5
goto loop