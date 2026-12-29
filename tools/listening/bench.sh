#!/bin/bash
# Measures how well the app tells piano keys from each other and from voices. Usage: bench.sh RECORDINGS (made by make.py)
set -e
here=$(cd "$(dirname "$0")" && pwd)
cd "$here/../../app/src/main/java/com/nahueltaibo/pianoteacher/listen"
out=$(mktemp -d)
javac -d "$out" NoteDetector.java Fft.java "$here/Bench.java" 2>&1 | grep -v "^Picked" || true
java -cp "$out" com.nahueltaibo.pianoteacher.listen.Bench "$1" 2>&1 | grep -v "^Picked"
rm -r "$out"
