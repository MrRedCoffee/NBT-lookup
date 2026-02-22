#!/usr/bin/env bash
set -euo pipefail

# Single-instance runner that builds a fat JAR and runs a specified main class.
# Usage: ./run_java_single.sh [alias|MainClass] [args...]
# Aliases: removeitems, logentities, adderentities

REPO_ROOT="$(cd "$(dirname "$0")/.." && pwd)"

# Map simple aliases to fully-qualified/main-class names in the project
declare -A MAP
MAP[removeitems]=RemoveItems
MAP[logentities]=LogEntities
MAP[adderentities]=RemoveItemsAdderEntities

if [ $# -lt 1 ]; then
  echo "Usage: $0 [alias|MainClass] [args...]"
  echo "Aliases: ${!MAP[*]}"
  exit 2
fi

KEY="$1"
shift || true

MAIN_CLASS="${MAP[$KEY]:-$KEY}"

LOCKFILE="$REPO_ROOT/.run_java_${MAIN_CLASS}.lock"

( 
  flock -n 9 || {
    echo "Another instance for main class '$MAIN_CLASS' is already running. Exiting."
    exit 1
  }

  cd "$REPO_ROOT"

  if [ ! -f "./gradlew" ]; then
    echo "gradlew not found in repo root. Ensure the Gradle wrapper is present."
    exit 1
  fi
  chmod +x ./gradlew

  echo "Building fat JAR (gradle jar)..."
  ./gradlew clean jar -x test

  # Find a JAR in build/libs (prefer the first matching jar)
  JAR_FILE=$(ls build/libs/*.jar 2>/dev/null | head -n 1 || true)
  if [ -z "$JAR_FILE" ]; then
    echo "No JAR found in build/libs. Check Gradle output." >&2
    exit 1
  fi

  echo "Running $MAIN_CLASS using $JAR_FILE"
  exec java -cp "build/libs/*" "$MAIN_CLASS" "$@"

) 9>"$LOCKFILE"
