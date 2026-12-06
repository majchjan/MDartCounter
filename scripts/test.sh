#!/usr/bin/env bash
# Game logic tests on a PC - only a JDK is needed, no Android SDK.
set -euo pipefail
cd "$(dirname "$0")/.."   # run from the project root

OUT=build/test
rm -rf "$OUT"
mkdir -p "$OUT"
javac -encoding UTF-8 -d "$OUT" src/pl/mdart/Game.java src/pl/mdart/Checkout.java test/pl/mdart/GameTest.java
java -cp "$OUT" pl.mdart.GameTest
