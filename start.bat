@echo off

:: Run from the folder this file is in, since config/, logs/ and public/ are resolved relative to the working directory
cd /d "%~dp0"

echo [COMPILING]

:: Start from an empty output folder, so classes of deleted source files are not left behind
if exist out rmdir /s /q out
mkdir out

:: Clear CP first, so a CP from the calling shell is not mixed in
set CP=
:: Now append every folder of jars in libs/
set CP=%CP%;libs/apache_commons_io/*
set CP=%CP%;libs/apache_commons_lang3/*
set CP=%CP%;libs/gson/*
set CP=%CP%;libs/snakeyaml/*
set CP=%CP%;libs/undertow/*

:: -encoding utf8 is required: the sources are UTF-8, and javac on Windows otherwise reads files as windows-1252
:: -sourcepath compiles Main and every class it uses
javac -encoding utf8 -d out -cp "%CP%" -sourcepath src src/bertil/orchestrator/Main.java

:: Do not start an old build when the compile failed
if errorlevel 1 (
    echo [COMPILE FAILED]
    exit /b 1
)

:: Turned off, so claude uses the default data folder (~/.claude) and the user's own login there.
:: When turned on, Claude Code keeps its files here instead of ~/.claude: sessions, settings and the login (.credentials.json)
:: That means claude needs to log in again for this folder: once, run "claude" with this same CLAUDE_CONFIG_DIR set and use /login
:: Relative to the working directory, which is this file's folder (see cd above); claude runs in the same folder as the server, so it finds the same folder
:: set CLAUDE_CONFIG_DIR=claude_sessions

echo [STARTING WEB SERVER]

java -cp "out;%CP%" bertil.orchestrator.Main

echo [WEB SERVER CRASHED OR EXITED]
