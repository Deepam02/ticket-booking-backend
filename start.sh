#!/bin/bash
# Quick start script for Event Ticketing System

echo "====================================="
echo "Event Ticketing System - Quick Start"
echo "====================================="
echo ""

# Check if Docker is available
if command -v docker &> /dev/null; then
    echo "[1/4] Starting PostgreSQL with Docker..."
    docker-compose up -d
    echo "Waiting for PostgreSQL to be ready..."
    sleep 10
else
    echo "[WARNING] Docker not found. Make sure PostgreSQL is running manually."
fi

echo ""
echo "[2/4] Building the application..."
./mvnw clean install -DskipTests
if [ $? -ne 0 ]; then
    echo "Build failed!"
    exit 1
fi

echo ""
echo "[3/4] Running tests..."
./mvnw test
if [ $? -ne 0 ]; then
    echo "Tests failed!"
    exit 1
fi

echo ""
echo "[4/4] Starting the application..."
echo ""
echo "====================================="
echo "Application starting on http://localhost:8080"
echo "API Documentation: See README.md"
echo "====================================="
echo ""

./mvnw spring-boot:run
