#!/bin/bash
# soak.sh HOME SECONDS MS pages [widgets]   what holds the main thread, and how much memory goes by
export EGL_PLATFORM=surfaceless LC_ALL=C.UTF-8; H=$1; shift
timeout $(($1 + 90)) java ${JO:-} -Xmx3g -Duser.language=zh -Duser.country=TW -Duser.timezone=Asia/Taipei -Djava.awt.headless=true -Dthinn.home=$H -Dskiko.renderApi=SOFTWARE -cp "/home/claude/iosb/app/build/classes/kotlin/desktop/main:$(cat /tmp/cp.txt)" android.compat.Soak "$@" > /tmp/soak.log 2>&1
