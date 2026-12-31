#!/bin/bash
# tour.sh OUTDIR W H D "night|" GAP page...   photographs each page
O=$1; W=$2; H=$3; D=$4; N=$5; G=$6; shift 6; mkdir -p $O; A=(); t=${T0:-14}
for p in "$@"; do f=$(echo "$p" | tr ':+/ ' '____'); A+=("go:$p@$t"); t=$(python3 -c "print($t+$G)"); A+=("shot:$O/$f.png@$(python3 -c "print($t-0.7)")"); done
LIMIT=${LIMIT:-560} LINES_=60 bash /home/claude/iosb/shot.sh ${HOMEDIR:-/tmp/h2} $O/_last.png $W $H $D $(python3 -c "print($t+1)") $N "${A[@]}" $EXTRA
