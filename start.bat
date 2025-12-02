@echo off
REM Quick start script for Event Ticketing System

echo =====================================
echo Event Ticketing System - Quick Start
echo =====================================
echo.

REM Check if Docker is available
docker --version >nul 2>&1
if %errorlevel% equ 0 (
    echo [1/4] Starting PostgreSQL with Docker...
    docker-compose up -d
    echo Waiting for PostgreSQL to be ready...
    timeout /t 10 /nobreak >nul
) else (
    echo [WARNING] Docker not found. Make sure PostgreSQL is running manually.
)

echo.
echo [2/4] Building the application...
call mvn clean install -DskipTests
if %errorlevel% neq 0 (
    echo Build failed!
    exit /b 1
)

echo.
echo [3/4] Running tests...
call mvn test
if %errorlevel% neq 0 (
    echo Tests failed!
    exit /b 1
)

echo.
echo [4/4] Starting the application...
echo.
echo =====================================
echo Application starting on http://localhost:8080
echo API Documentation: See README.md
echo =====================================
echo.

call mvn spring-boot:run
