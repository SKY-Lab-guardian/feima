#!/bin/sh
set -eu
cd "$(dirname "$0")"
mkdir -p out
if [ ! -f lib/jxl-2.6.10.jar ]; then
  java --source 11 -Dfile.encoding=UTF-8 tools/PrepareJxl.java
fi
if [ ! -f lib/openpdf-1.3.45.jar ]; then
  java --source 11 -Dfile.encoding=UTF-8 tools/PrepareOpenPdf.java
fi
find src -name '*.java' -print | sed 's/^/"/;s/$/"/' > out/sources.txt
javac --release 8 -encoding UTF-8 -cp 'lib/*' -d out @out/sources.txt
