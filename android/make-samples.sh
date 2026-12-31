#!/bin/bash
# Speaks the test phrases into recordings: make-samples.sh <folder>. Needs espeak-ng and sox.
set -e
mkdir -p "$1"
say() { # what should come out, what is said
  espeak-ng -v en-us -s 145 --stdout "$2" | sox -t wav - -r 16000 -c 1 -b 16 "$1" pad 0.3 1.2
}
while IFS='|' read -r wanted words; do say "$1/$wanted~$words.wav" "$words"; done <<'LIST'
Caldera|caldera
Caldera|go to caldera
Caldera|open the caldera project
GameNight|game night
GameNight|switch to game night
Cinestorm|cinestorm
Studio 2048|studio twenty forty eight
SpoKreate|spoke create
SpoKreate|go to spoke create
I, Commander|i commander
2008 Montana Maintenance Log|montana
Computer Maintenance|computer maintenance
Several|maintenance
Cancel|never mind
NewChat|new chat
LIST
