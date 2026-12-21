#!/bin/sh

# Run from the folder this file is in, since config/, logs/ and public/ are resolved relative to the working directory
cd "$(dirname "$0")" || exit 1

echo "[COMPILING]"

# Start from an empty output folder, so classes of deleted source files are not left behind
rm -rf out
mkdir out

# Clear CP first, so a CP from the calling shell is not mixed in
CP=""
# Now append every folder of jars in libs/ (the classpath separator is : on macOS)
CP="$CP:libs/apache_commons_io/*"
CP="$CP:libs/apache_commons_lang3/*"
CP="$CP:libs/gson/*"
CP="$CP:libs/snakeyaml/*"
CP="$CP:libs/undertow/*"

# -encoding utf8 keeps the sources read as UTF-8 whatever the default encoding is
# -sourcepath compiles Main and every class it uses
# Do not start an old build when the compile failed
if ! javac -encoding utf8 -d out -cp "$CP" -sourcepath src src/bertil/orchestrator/Main.java; then
    echo "[COMPILE FAILED]"
    exit 1
fi

# Turned off, so claude uses the default data folder (~/.claude) and the user's own login there.
# When turned on, Claude Code keeps its files here instead of ~/.claude: sessions, settings and the login
# That means claude needs to log in again for this folder: once, run "claude" with this same CLAUDE_CONFIG_DIR set and use /login
# Relative to the working directory, which is this file's folder (see cd above); claude runs in the same folder as the server, so it finds the same folder
# export CLAUDE_CONFIG_DIR=claude_sessions

echo "[STARTING WEB SERVER]"

java -cp "out:$CP" bertil.orchestrator.Main

echo "[WEB SERVER CRASHED OR EXITED]"
