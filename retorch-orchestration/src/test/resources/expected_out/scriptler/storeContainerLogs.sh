#!/bin/bash
# Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
# All intellectual property rights on this file belong to GIIS.
# The storeContainerLogs.sh script executes a docker log command for each container that belongs to the current
# execution plan. The logs are stored into a separate files under artifacts/debug/containerlogs/<TJobName>/, to be archived as an artifact
# (collectdebug.sh adds the test logs to artifacts/debug).

if [ "$#" -ne 1 ]; then
    "$SCRIPTS_FOLDER/printLog.sh" "ERROR" "SaveContainerLogs" "Usage: $0 <TJobName>"
    exit 1
fi

"$SCRIPTS_FOLDER/printLog.sh" "DEBUG" "SaveContainerLogs" "Starting to store container logs!"
# Store docker logs
DIRECTORY_PATH="$WORKSPACE/artifacts/debug/containerlogs/$1"

if [ ! -d "$DIRECTORY_PATH" ]; then
    "$SCRIPTS_FOLDER/printLog.sh" "DEBUG" "SaveContainerLogs" "Directory for storing logs doesnt exist, creating..."
    mkdir -p "$DIRECTORY_PATH"
fi

for CONTAINER_NAME in $(docker ps -a --format "{{.Names}}" --filter "label=com.docker.compose.project=$1"); do
    "$SCRIPTS_FOLDER/printLog.sh" "DEBUG" "SaveContainerLogs" "Storing log container $CONTAINER_NAME in TJob $1"
    docker logs "$CONTAINER_NAME" &>"$DIRECTORY_PATH/$CONTAINER_NAME.log"
done
"$SCRIPTS_FOLDER/printLog.sh" "DEBUG" "SaveContainerLogs" "Storing of logs finished"
