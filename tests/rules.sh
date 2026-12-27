#!/usr/bin/env bash
set -euo pipefail
mkdir -p build/policy
java -m jdk.compiler/com.sun.tools.javac.Main -d build/policy android/src/app/reelpause/{Plan,Forecast,Personal}.java tests/RulesTest.java
java -cp build/policy app.reelpause.RulesTest
