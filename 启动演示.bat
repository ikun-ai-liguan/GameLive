@echo off
chcp 65001 >nul
title GameLive 演示模式启动器
echo ============================================
echo   GameLive 游戏直播平台 - 演示模式
echo   免安装 MySQL，使用内置 H2 数据库
echo ============================================
echo.

set ROOT=%~dp0
set MVN=%ROOT%..\tools\apache-maven-3.9.6\bin\mvn

echo [1/3] 启动后端服务（端口 8080）...
cd /d "%ROOT%backend"
start "GameLive-Backend" cmd /k "java -jar target\gamelive-backend-1.0.0.jar --spring.profiles.active=demo"

echo [2/3] 启动前端页面（端口 5173）...
cd /d "%ROOT%frontend"
start "GameLive-Frontend" cmd /k "npm run dev"

echo [3/3] 等待服务启动...
timeout /t 12 /nobreak >nul

echo.
echo ============================================
echo   启动完成！请在浏览器打开：
echo   http://localhost:5173/
echo.
echo   演示账号（密码都是 123456）：
echo   admin / anchor1 / viewer1
echo ============================================
echo.
start http://localhost:5173/
pause
