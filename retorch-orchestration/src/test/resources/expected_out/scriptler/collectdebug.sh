#!/bin/bash
# Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
# All intellectual property rights on this file belong to GIIS.
# The collectdebug.sh script gathers the debugging material of the execution under artifacts/debug, the only
# sub-folder of artifacts/ (the usage profile and the CSV files stay in the root of artifacts/):
#   artifacts/debug/containerlogs/<tjob>/<container>.log   written by storeContainerLogs.sh
#   artifacts/debug/testlogs/                              copy of target/testlogs
# Each TJob writes its own test log file in target/testlogs, so the folder is copied as is (files and sub-folders, such
# as screenshots or videos, keep their structure). Files are copied, never moved: target/ stays intact. Nothing is done
# when there are no test logs. The script never fails the build.

SOURCE_DIR="$WORKSPACE/target/testlogs"
TARGET_DIR="$WORKSPACE/artifacts/debug/testlogs"

log() {
    if [ -x "$SCRIPTS_FOLDER/printLog.sh" ]; then
        "$SCRIPTS_FOLDER/printLog.sh" "$1" "CollectDebug" "$2"
    else
        echo "[$1] CollectDebug: $2"
    fi
}

if [ ! -d "$SOURCE_DIR" ]; then
    log "DEBUG" "There are no test logs ($SOURCE_DIR), nothing to collect"
    exit 0
fi

log "DEBUG" "Collecting the test logs into $TARGET_DIR"
mkdir -p "$TARGET_DIR" && cp -pR "$SOURCE_DIR/." "$TARGET_DIR/" || log "ERROR" "Could not copy the test logs"
log "DEBUG" "Test logs collected"
exit 0
