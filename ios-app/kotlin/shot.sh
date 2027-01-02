#!/bin/bash
# shot.sh HOME OUT W H D SECS [args]
export EGL_PLATFORM=surfaceless LC_ALL=C.UTF-8
H=$1; shift; C=/home/claude/iosb/app/build/classes/kotlin/desktop/main:$(cat /tmp/cp.txt)
timeout ${LIMIT:-240} java -Xmx${MX:-2500m} -Duser.language=zh -Duser.country=TW -Duser.timezone=Asia/Taipei -Djava.awt.headless=true -Dthinn.home=$H -Dskiko.renderApi=SOFTWARE -cp "$C" android.compat.ShotKt "$@" > /tmp/shot.log 2>&1; grep -vE "^I/|^W/.*(Unable|timed)" /tmp/shot.log | grep -E "UNCAUGHT|Exception|Error|frames|shot |^\s+at (io|android|com.kyant)" | head -${LINES_:-25}
