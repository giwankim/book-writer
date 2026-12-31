#!/usr/bin/env bash
source runs/lib.sh
source runs/jvm.sh

echo "=== 1. data class with a private constructor, nothing else"
try_kotlin core-kotlin "$BROKEN/E08b/Plain.kt"
echo
echo "--- and when it runs"
run_tried core-kotlin PlainKt
echo
echo "=== 2. with @ConsistentCopyVisibility"
try_kotlin core-kotlin "$BROKEN/E08b/Consistent.kt"
echo
echo "=== 3. the book's Memo: an ordinary class"
try_kotlin core-kotlin "$BROKEN/E08b/BookMemo.kt"
