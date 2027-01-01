@echo off

setlocal

pushd "%~dp0..\..\..\project\mvp-v1.0\backend" || exit /b 1

if "%~1"=="" (

 call mvn -Psingle-api-tests -Dsingle.api.results=target/retirement-single-api-results test

) else (

 call mvn -Psingle-api-tests -Dsingle.api.results=target/retirement-single-api-results "-Dtest=%~1" test

)

set "test_exit_code=%ERRORLEVEL%"

popd

exit /b %test_exit_code%
