#!/bin/bash
# perf.sh HOME W H D pages [drag]   JFR=file to profile
export EGL_PLATFORM=surfaceless LC_ALL=C.UTF-8; H=$1; shift
timeout ${LIMIT:-280} java ${JFR:+-XX:StartFlightRecording=filename=$JFR,settings=profile} ${JO:-} -Xmx3g -Duser.language=zh -Duser.country=TW -Duser.timezone=Asia/Taipei -Djava.awt.headless=true -Dthinn.home=$H -Dskiko.renderApi=SOFTWARE -cp "/home/claude/iosb/app/build/classes/kotlin/desktop/main:$(cat /tmp/cp.txt)" android.compat.Perf "$@" > /tmp/perf.log 2>&1; grep -E "frames|Exception|UNCAUGHT" /tmp/perf.log | head -40
