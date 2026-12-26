set -eu
app="$RUNNER_TEMP/Tyba.app"
hdiutil attach -quiet -nobrowse -readonly -mountpoint "$RUNNER_TEMP/mnt" "$1"
ditto "$RUNNER_TEMP/mnt/Tyba.app" "$app"
dir="$app/Contents/app"
"$JAVA_HOME/bin/javac" -d "$RUNNER_TEMP/c" .github/start-trial/NameProbe.java
"$JAVA_HOME/bin/jar" cf "$dir/probe.jar" -C "$RUNNER_TEMP/c" .
sed -i '' -e 's/^app.mainclass=.*/app.mainclass=NameProbe/' -e 's|^\[JavaOptions\]|app.classpath=$APPDIR/probe.jar\
[JavaOptions]|' "$dir/Tyba.cfg"
unset HOSTNAME
echo "NAME hostname says [$(/bin/hostname)]"
echo "== from the command line"; "$app/Contents/MacOS/Tyba" 2>&1 | tail -20
echo "== through open, as from the Finder"; open -W -n --stdout "$RUNNER_TEMP/o" --stderr "$RUNNER_TEMP/e" "$app"; tail -20 "$RUNNER_TEMP/o" "$RUNNER_TEMP/e"
