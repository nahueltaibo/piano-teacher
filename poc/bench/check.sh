#!/bin/bash
# Tests the detector and player on synthetic piano audio, and draws the screens into shots/.
# Needs: apt install openjdk-21-jdk fluidsynth fluid-soundfont-gm musescore-general-soundfont timgm6mb-soundfont; pip install mido numpy scipy
set -e
cd "$(dirname "$0")"
P=../app/src/main/java/com/nahueltaibo/pianoteacher/poc
SEED=${SEED:-99} python3 make.py && python3 songs.py
javac -d out $(ls $P/*.java | grep -vE 'MainActivity|PocView|MicInput|MidiInput|UsbPiano') Check.java Bench.java
java -Djava.awt.headless=true -cp out com.nahueltaibo.pianoteacher.poc.Check
java -cp out com.nahueltaibo.pianoteacher.poc.Bench
