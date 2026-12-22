#!/bin/sh
set -eu
cd "$(dirname "$0")"
sh compile.sh
exec java -Dfile.encoding=UTF-8 -Duser.timezone=Asia/Shanghai -cp 'out:lib/*' fh.server.LocalDemo
