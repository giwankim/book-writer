#!/usr/bin/env bash
# Count the direct buffers of container $NAME, after $1 more seconds.
# Meant for run-container.sh -m './direct-histogram.sh 22'.
sleep "$1"
docker run --rm --pid "container:$NAME" eclipse-temurin:25-jdk \
  jcmd 1 GC.class_histogram | awk 'NR <= 4 || /DirectByteBuffer / ||
    /DirectByteBuffer\$Deallocator/ || /lang.ref.SoftReference / || /^Total/'
