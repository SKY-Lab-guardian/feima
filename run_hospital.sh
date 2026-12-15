#!/bin/sh
set -eu
cd "$(dirname "$0")"
exec java -Dfile.encoding=UTF-8 -Duser.timezone=Asia/Shanghai -cp 'out:lib/*' fh.client.HospitalClientMain "$@"
