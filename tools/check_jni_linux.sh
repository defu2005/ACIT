#!/bin/sh
set -eu
cd "$(dirname "$0")/.."
: "${JAVA_HOME:?Set JAVA_HOME to a Linux JDK}"
classes=android/app/build/tmp/kotlin-classes/debug
if [ ! -f "$classes/org/acit/NativeSession.class" ]; then
    printf '%s\n' 'Run ./gradlew :android:app:compileDebugKotlin first.' >&2
    exit 2
fi

output=build/linux-jni
mkdir -p "$output"
"${CXX:-c++}" -std=c++20 -shared -fPIC -Wall -Wextra \
    -Icore/include -I"$JAVA_HOME/include" -I"$JAVA_HOME/include/linux" \
    core/src/session.cpp android/app/src/main/cpp/bridge.cpp -o "$output/libacit_android.so"
"$JAVA_HOME/bin/javac" -cp "$classes" -d "$output" tests/NativeJniSmoke.java
"$JAVA_HOME/bin/java" -Xcheck:jni -Djava.library.path="$output" -cp "$output:$classes" org.acit.NativeJniSmoke
