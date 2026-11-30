#!/usr/bin/env bash
# 编译 core 模块并运行 JUnit 单元测试（无 Gradle 环境下的轻量替代，Windows）。
# 用法：./run_tests.sh  [某个测试类名]
set -uo pipefail

ROOT="D:/AccessiblePhone"
TOOL="$ROOT/.toolchain"
# Windows Java 用分号作为 classpath 分隔符
CP="$TOOL/kotlin-stdlib.jar;$TOOL/kotlin-stdlib-common.jar;$TOOL/kotlin-annotations-jvm.jar"
TESTCP="$TOOL/junit-4.13.2.jar;$TOOL/hamcrest-core-1.3.jar"

MAIN_SRC="$ROOT/core/src/main/java"
TEST_SRC="$ROOT/core/src/test/java"
OUT="$ROOT/.build/classes"
TESTOUT="$ROOT/.build/test-classes"
BUILD="$ROOT/.build"

mkdir -p "$OUT" "$TESTOUT" "$BUILD"

# 编译器运行时需要的额外依赖
COMPILER_CP="$TOOL/kotlin-compiler-embeddable.jar;$TOOL/trove4j.jar;$CP"

echo "==> 编译 main 源码"
find "$MAIN_SRC" -name '*.kt' > "$BUILD/main-sources.txt"
java -cp "$COMPILER_CP" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler \
  -no-stdlib -no-reflect -classpath "$CP" -d "$OUT" @"$BUILD/main-sources.txt" 2>&1 | grep -v "sun.misc.Unsafe\|WARNING" || true

echo "==> 编译 test 源码"
find "$TEST_SRC" -name '*.kt' > "$BUILD/test-sources.txt"
java -cp "$COMPILER_CP" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler \
  -no-stdlib -no-reflect -classpath "$CP;$TESTCP;$OUT" -d "$TESTOUT" @"$BUILD/test-sources.txt" 2>&1 | grep -v "sun.misc.Unsafe\|WARNING" || true

echo "==> 运行 JUnit 测试"
RUNCP="$TESTOUT;$OUT;$CP;$TESTCP"
if [ "${1:-}" != "" ]; then
  java -cp "$RUNCP" org.junit.runner.JUnitCore "$1"
else
  java -cp "$RUNCP" org.junit.runner.JUnitCore \
    com.eldershell.core.domain.DomainModelTest
fi
