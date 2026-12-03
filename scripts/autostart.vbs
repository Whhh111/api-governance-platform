' Auto-start API Governance admin-api (8080) and test-api (8081) on login
' Runs hidden; MySQL is an Automatic service and is up before login
Option Explicit
Dim WshShell, baseDir, adminBat, testBat

Set WshShell = CreateObject("WScript.Shell")
baseDir = "C:\Users\gengc\WorkBuddy\2026-12-02-20-56-38\api-governance-platform"
adminBat = baseDir & "\scripts\start-admin.bat"
testBat  = baseDir & "\scripts\start-test.bat"

WshShell.Run """" & adminBat & """", 0, False
WshShell.Run """" & testBat & """", 0, False

Set WshShell = Nothing
