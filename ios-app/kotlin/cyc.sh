#!/bin/bash
cd /home/claude/iosb; python3 port.py >/tmp/port.log || { cat /tmp/port.log; exit 1; }; timeout 590 ./g.sh desktop; grep "^e:" /tmp/g.desktop.log | cut -c1-260 | head -${1:-30}
