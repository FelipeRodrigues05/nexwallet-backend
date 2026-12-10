#!/bin/sh
# Dev entrypoint for the api container: hot reload without an IDE.
#
# DevTools restarts the app when target/classes changes, but nothing inside the
# container compiles src/ on its own. This script polls the mounted sources, runs
# `mvnw compile` when something changed, and only after a successful compile touches
# the DevTools trigger file, so the app never restarts on a half-written classpath.
# Polling (not inotify) works on every bind mount, Docker Desktop included.
set -eu

POLL_SECONDS="${DEV_POLL_SECONDS:-2}"
TRIGGER=target/classes/.reloadtrigger
STAMP=target/.dev-compile-stamp

./mvnw -q compile
touch "$STAMP"

(
  while sleep "$POLL_SECONDS"; do
    # Directories are matched too, so deleted and renamed files are caught.
    if [ -n "$(find src pom.xml -newer "$STAMP" -print -quit 2>/dev/null)" ]; then
      touch "$STAMP"
      echo "[dev-run] sources changed, compiling..."
      if ./mvnw -q compile; then
        touch "$TRIGGER"
        echo "[dev-run] compiled, DevTools restart triggered"
      else
        echo "[dev-run] compile failed, keeping the running app"
      fi
    fi
  done
) &

exec ./mvnw spring-boot:run \
  "-Dspring-boot.run.jvmArguments=$JAVA_DEV_OPTS -Dspring.devtools.restart.enabled=true -Dspring.devtools.restart.trigger-file=.reloadtrigger -Dspring.devtools.livereload.enabled=true"
