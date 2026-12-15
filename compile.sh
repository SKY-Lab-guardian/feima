#!/bin/sh
set -eu
cd "$(dirname "$0")"
mkdir -p out
find src -name '*.java' -print | sed 's/^/"/;s/$/"/' > out/sources.txt
javac --release 8 -encoding UTF-8 -cp 'lib/*' -d out @out/sources.txt
