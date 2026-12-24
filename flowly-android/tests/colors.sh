#!/usr/bin/env bash
# Validate light and dark Material color pairs used for controls, indicators and text.
set -euo pipefail
cd "$(dirname "$0")/.."
B=${BUILD_DIR:-"$PWD/out"}
D=$(mktemp -d "$B/test.XXXXXX")
trap 'rm -rf "$D"' EXIT
unzip -p "$B/libs/material.aar" classes.jar > "$D/colors.jar"
java -m jdk.compiler/com.sun.tools.javac.Main -cp "$D/colors.jar" -d "$D" tests/PaletteCheck.java
java -cp "$D:$D/colors.jar" ru.merwleem.flowly.PaletteCheck
