#!/bin/zsh
set -e

if [ "YES" = "$OVERRIDE_KOTLIN_BUILD_IDE_SUPPORTED" ]; then exit 0; fi

export JAVA_HOME="${JAVA_HOME:-$(/usr/libexec/java_home 2>/dev/null)}"
cd "$SRCROOT/.."
./gradlew "${1}:embedAndSignAppleFrameworkForXcode"
