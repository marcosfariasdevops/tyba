#!/bin/sh
# Starts the installed Flatpak's app under Xvfb with the agent, and waits for its answer
set -eu
here=$(pwd)/build/translation
app=io.gitlab.marcosfariasdev.tyba
mkdir -p "$here/agent"
javac -d "$here/agent" scripts/probe/Agent.java
printf 'Premain-Class: Agent\n' > "$here/agent/manifest"
jar cfm "$here/agent.jar" "$here/agent/manifest" -C "$here/agent" .
flatpak run --user --filesystem="$here:ro" --env=JAVA_TOOL_OPTIONS="-javaagent:$here/agent.jar=$here/models" --command=/app/tyba/bin/tyba "$app" > app.log 2>&1 &
pid=$!
for _ in $(seq 1 120); do
    grep -qE 'PROBE (translated|failed)' app.log && break
    kill -0 "$pid" 2>/dev/null || break
    sleep 1
done
sleep 3
echo "--- windows"
xwininfo -root -tree | grep -i tyba || true
echo "--- alive: $(kill -0 "$pid" 2>/dev/null && echo yes || echo no)"
flatpak ps || true
echo "--- app.log"
head -n 120 app.log
flatpak kill "$app" || true
grep -q 'PROBE translated Bom dia!' app.log
