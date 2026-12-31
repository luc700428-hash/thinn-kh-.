#!/bin/bash
cd /home/claude/iosb; case $1 in desktop) T=:app:compileKotlinDesktop;; ios) T=:app:compileKotlinIosArm64;; j) T=:libj:compileKotlinIosArm64;; *) T=$1;; esac
L=/tmp/g.${1//[^a-zA-Z0-9]/_}.log; [ -n "$2" ] && L=/tmp/g.$2.log
/home/claude/gradle/gradle-9.1.0/bin/gradle --console=plain -q $T > $L 2>&1
sed -i 's#file:///home/claude/iosb/app/##; s#file:///home/claude/iosb/libj/src/##' $L; grep -c "^e:" $L
