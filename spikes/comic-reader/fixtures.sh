#!/bin/sh
# Writes the spike's page images to build/fixtures: portrait pages, a double-page scan, a tall webtoon strip, and one page per format.
set -eu
cd "$(dirname "$0")"
out=build/fixtures; rm -rf "$out"; mkdir -p "$out"
page() { magick -size "$2" "gradient:$3" -gravity center -pointsize 120 -fill black -annotate 0 "$1" -stroke black -strokewidth 8 -fill none -draw "rectangle 4,4 %[fx:w-5],%[fx:h-5]" "$out/$4"; }
for i in 1 2 3 4 5 6; do page "P$i" 1000x1500 "hsl($((i*50)),80%,80%)-hsl($((i*50)),80%,40%)" "p$i.png"; done
page "SPREAD" 2000x1500 "khaki-teal" spread.png
magick -size 800x30000 gradient:white-navy -fill black -pointsize 90 \
  $(seq 0 1000 29000 | sed 's/.*/-annotate +60+& Y=&/' | tr '\n' ' ' | sed 's/+\([0-9]*\) Y/+\1 Y/g; s/-annotate +60+0/-annotate +60+90/') "$out/strip.png"
for f in jpg webp gif jxl; do magick "$out/p1.png" "$out/fmt.$f"; done
ffmpeg -loglevel error -y -i "$out/p1.png" -frames:v 1 -c:v libaom-av1 -still-picture 1 "$out/fmt.avif" 2>/dev/null \
  || ffmpeg -loglevel error -y -i "$out/p1.png" -frames:v 1 -c:v libsvtav1 "$out/fmt.avif" 2>/dev/null || echo "no AVIF encoder"
magick "$out/p1.png" "$out/p2.png" -set delay 50 -loop 0 "$out/anim.gif"
ls -la "$out"
