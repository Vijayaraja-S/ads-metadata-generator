#!/bin/bash

set -e

# ── Colors ─────────────────────────────────────────
RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
NC='\033[0m'

echo "═══════════════════════════════════════════════"
echo "   ADS Metadata Extractor"
echo "═══════════════════════════════════════════════"

# ── Directories ───────────────────────────────────
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
BASE_DIR="$(cd "$SCRIPT_DIR/.." && pwd)"

PROPERTIES_FILE="$SCRIPT_DIR/run.properties"
LOGBACK_FILE="$BASE_DIR/config/logback.xml"

# ── Logs directory (FIX) ──────────────────────────
LOG_DIR="$BASE_DIR/logs"
mkdir -p "$LOG_DIR"

# ── Validate properties ───────────────────────────
if [ ! -f "$PROPERTIES_FILE" ]; then
    echo -e "${RED}[ERROR] run.properties not found${NC}"
    exit 1
fi

# ── Load properties ───────────────────────────────
JAVA_PATH=$(grep "^java.path=" "$PROPERTIES_FILE" | cut -d'=' -f2- | xargs)
INPUT_FILE=$(grep "^input.file=" "$PROPERTIES_FILE" | cut -d'=' -f2- | xargs)
JVM_XMS=$(grep "^jvm.xms=" "$PROPERTIES_FILE" | cut -d'=' -f2- | xargs)
JVM_XMX=$(grep "^jvm.xmx=" "$PROPERTIES_FILE" | cut -d'=' -f2- | xargs)

JVM_XMS=${JVM_XMS:-512m}
JVM_XMX=${JVM_XMX:-2g}

# ── Resolve Java ──────────────────────────────────
if [ -n "$JAVA_PATH" ] && [ -f "$JAVA_PATH" ]; then
    JAVA_CMD="$JAVA_PATH"
elif [ -n "$JAVA_HOME" ]; then
    JAVA_CMD="$JAVA_HOME/bin/java"
else
    JAVA_CMD="java"
fi

if ! command -v "$JAVA_CMD" &> /dev/null; then
    echo -e "${RED}[ERROR] Java not found (need Java 17+)${NC}"
    exit 1
fi

# ── Java version check ────────────────────────────
JAVA_VERSION=$("$JAVA_CMD" -version 2>&1 | awk -F '"' '/version/ {print $2}' | awk -F '.' '{print $1}')
if [ "$JAVA_VERSION" -lt 17 ]; then
    echo -e "${RED}[ERROR] Java 17+ required. Found: $JAVA_VERSION${NC}"
    exit 1
fi

echo -e "${GREEN}[OK] Java version: $JAVA_VERSION${NC}"

# ── Find JAR ──────────────────────────────────────
JAR_PATH=$(find "$BASE_DIR/libs" -name "ads-metadata-extractor*.jar" | head -n 1)

if [ -z "$JAR_PATH" ]; then
    echo -e "${RED}[ERROR] JAR not found in libs/${NC}"
    exit 1
fi

# ── Validate input file ───────────────────────────
if [ -z "$INPUT_FILE" ]; then
    echo -e "${RED}[ERROR] input.file missing in run.properties${NC}"
    exit 1
fi

# Convert relative → absolute
if [[ ! "$INPUT_FILE" = /* ]]; then
    INPUT_FILE="$BASE_DIR/$INPUT_FILE"
fi

if [ -d "$INPUT_FILE" ]; then
    echo -e "${RED}[ERROR] Input is a directory, expected file${NC}"
    exit 1
fi

if [ ! -f "$INPUT_FILE" ]; then
    echo -e "${RED}[ERROR] Input file not found: $INPUT_FILE${NC}"
    exit 1
fi

# ── Summary ───────────────────────────────────────
echo -e "${GREEN}[OK] JAR   : $JAR_PATH${NC}"
echo -e "${GREEN}[OK] Input : $INPUT_FILE${NC}"
echo -e "${GREEN}[OK] Logs  : $LOG_DIR${NC}"

# ── Run ───────────────────────────────────────────
echo "Starting application..."
echo "═══════════════════════════════════════════════"

"$JAVA_CMD" \
  -Xms"$JVM_XMS" \
  -Xmx"$JVM_XMX" \
  -DLOG_DIR="$LOG_DIR" \
  -Dlogback.configurationFile="$LOGBACK_FILE" \
  -jar "$JAR_PATH" \
  "$INPUT_FILE"

EXIT_CODE=$?

echo "═══════════════════════════════════════════════"

if [ $EXIT_CODE -eq 0 ]; then
    echo -e "${GREEN}[SUCCESS] Completed${NC}"
else
    echo -e "${RED}[FAILED] Exit code: $EXIT_CODE${NC}"
fi

exit $EXIT_CODE