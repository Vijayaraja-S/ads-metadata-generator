#!/bin/bash

# ═══════════════════════════════════════════════════════════════════
#  ADS Metadata Extractor — Linux/Mac launcher
# ═══════════════════════════════════════════════════════════════════

set -e

# ── colors ─────────────────────────────────────────────────────────
RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
NC='\033[0m'

echo "═══════════════════════════════════════════════════════════"
echo "   ADS Metadata Extractor"
echo "═══════════════════════════════════════════════════════════"

# ── resolve directories ────────────────────────────────────────────
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
BASE_DIR="$(cd "$SCRIPT_DIR/.." && pwd)"

JAR_NAME="ads-metadata-extractor-1.0.0.jar"
JAR_PATH="$BASE_DIR/lib/$JAR_NAME"
PROPERTIES_FILE="$SCRIPT_DIR/run.properties"
LOGBACK_FILE="$BASE_DIR/config/logback.xml"

# ── check properties ───────────────────────────────────────────────
if [ ! -f "$PROPERTIES_FILE" ]; then
    echo -e "${RED}[ERROR] run.properties not found${NC}"
    exit 1
fi

# ── load properties ────────────────────────────────────────────────
JAVA_PATH=$(grep "^java.path=" "$PROPERTIES_FILE" | cut -d'=' -f2- | xargs)
INPUT_FILE=$(grep "^input.file=" "$PROPERTIES_FILE" | cut -d'=' -f2- | xargs)
JVM_XMS=$(grep "^jvm.xms=" "$PROPERTIES_FILE" | cut -d'=' -f2- | xargs)
JVM_XMX=$(grep "^jvm.xmx=" "$PROPERTIES_FILE" | cut -d'=' -f2- | xargs)

JVM_XMS=${JVM_XMS:-512m}
JVM_XMX=${JVM_XMX:-2g}

# ── resolve java ───────────────────────────────────────────────────
if [ -n "$JAVA_PATH" ] && [ -f "$JAVA_PATH" ]; then
    JAVA_CMD="$JAVA_PATH"
elif [ -n "$JAVA_HOME" ]; then
    JAVA_CMD="$JAVA_HOME/bin/java"
else
    JAVA_CMD="java"
fi

if ! command -v "$JAVA_CMD" &> /dev/null; then
    echo -e "${RED}[ERROR] Java not found${NC}"
    exit 1
fi

# ── validate java version ──────────────────────────────────────────
JAVA_VERSION=$("$JAVA_CMD" -version 2>&1 | awk -F '"' '/version/ {print $2}' | awk -F '.' '{print $1}')

if [ "$JAVA_VERSION" -lt 17 ]; then
    echo -e "${RED}[ERROR] Java 17+ required${NC}"
    exit 1
fi

echo -e "${GREEN}[OK] Java version: $JAVA_VERSION${NC}"

# ── validate jar ───────────────────────────────────────────────────
if [ ! -f "$JAR_PATH" ]; then
    echo -e "${RED}[ERROR] JAR not found: $JAR_PATH${NC}"
    exit 1
fi

# ── validate input ─────────────────────────────────────────────────
if [ -z "$INPUT_FILE" ]; then
    echo -e "${RED}[ERROR] input.file missing in run.properties${NC}"
    exit 1
fi

if [[ ! "$INPUT_FILE" = /* ]]; then
    INPUT_FILE="$BASE_DIR/$INPUT_FILE"
fi

if [ ! -f "$INPUT_FILE" ]; then
    echo -e "${RED}[ERROR] Input file not found: $INPUT_FILE${NC}"
    exit 1
fi

echo -e "${GREEN}[OK] JAR   : $JAR_PATH${NC}"
echo -e "${GREEN}[OK] Input : $INPUT_FILE${NC}"
echo -e "${GREEN}[OK] JVM   : -Xms$JVM_XMS -Xmx$JVM_XMX${NC}"

# ── run ───────────────────────────────────────────────────────────
"$JAVA_CMD" \
  -Xms"$JVM_XMS" \
  -Xmx"$JVM_XMX" \
  -XX:+UseG1GC \
  -Dfile.encoding=UTF-8 \
  -Dlogback.configurationFile="$LOGBACK_FILE" \
  -jar "$JAR_PATH" \
  "$INPUT_FILE"

EXIT_CODE=$?

echo "═══════════════════════════════════════════════════════════"

if [ $EXIT_CODE -eq 0 ]; then
    echo -e "${GREEN}[SUCCESS] Completed successfully${NC}"
elif [ $EXIT_CODE -eq 1 ]; then
    echo -e "${YELLOW}[PARTIAL] Completed with warnings${NC}"
else
    echo -e "${RED}[FAILED] Execution failed${NC}"
fi

exit $EXIT_CODE