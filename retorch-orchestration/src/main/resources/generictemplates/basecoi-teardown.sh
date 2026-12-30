#!/bin/bash
# Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
# All intellectual property rights on this file belong to GIIS.
# The coi-teardown.sh script provides all the necessary commands to tear-down the infrastructure after executing
# the TJobs. It performs cleaning actions, like remove all the containers and docker volumes, but also ends, collects
# and creates file with the different TJob and COI lifecycles using the savetjoblifecycledata.sh script.

if [ "$#" -ne 0 ]; then
    "$SCRIPTS_FOLDER/printLog.sh" "ERROR" "COI-tear-down" "Usage: $0 - This script does not take any parameters"
    exit 1
fi

COITEARDOWNSTART="$(date +%s%3N)"
# Log the start of the container teardown process
"$SCRIPTS_FOLDER/printLog.sh" "DEBUG" "COI-tear-down" "Switching off all containers that start with *tjob*..."
# Get the list of container IDs to stop and remove
container_ids=$(docker ps -a -q --filter name=tjob)
if [ -n "$container_ids" ]; then
    # Stop the containers
    if docker stop $container_ids; then
        "$SCRIPTS_FOLDER/printLog.sh" "DEBUG" "COI-tear-down" "Successfully stopped containers: $container_ids"
    else
        "$SCRIPTS_FOLDER/printLog.sh" "ERROR" "COI-tear-down" "Failed to stop containers: $container_ids"
        exit 1
    fi
    # Collect the volumes used by the containers, one container at a time (a single filter cannot take several ids)
    volumes_to_prune=$(for container_id in $container_ids; do
        docker inspect --format '{{range .Mounts}}{{if eq .Type "volume"}}{{.Name}} {{end}}{{end}}' "$container_id"
    done)
    # Remove the containers
    if docker rm $container_ids; then
        "$SCRIPTS_FOLDER/printLog.sh" "DEBUG" "COI-tear-down" "Successfully removed containers: $container_ids"
    else
        "$SCRIPTS_FOLDER/printLog.sh" "ERROR" "COI-tear-down" "Failed to remove containers: $container_ids"
        exit 1
    fi
    # Prune the collected volumes
    if [ -n "$volumes_to_prune" ]; then
        for volume in $volumes_to_prune; do
            if docker volume rm "$volume"; then
                "$SCRIPTS_FOLDER/printLog.sh" "DEBUG" "COI-tear-down" "Successfully removed volume: $volume"
            else
                "$SCRIPTS_FOLDER/printLog.sh" "ERROR" "COI-tear-down" "Failed to remove volume: $volume"
            fi
        done
    else
        "$SCRIPTS_FOLDER/printLog.sh" "INFO" "COI-tear-down" "No volumes associated with containers to prune."
    fi
else
    "$SCRIPTS_FOLDER/printLog.sh" "INFO" "COI-tear-down" "No containers with names starting with 'tjob' found to stop and remove."
fi
# START Custom COI tear-down commands
"$SCRIPTS_FOLDER/printLog.sh" "DEBUG" "COI-tear-down" "Start executing custom commands"
${CUSTOM_TEARDOWN_COI_COMMANDS}
"$SCRIPTS_FOLDER/printLog.sh" "DEBUG" "COI-tear-down" "End executing custom commands"
# END Custom COI tear-down commands
${PROFILING_STOP_BROWSERS_COMMAND}

COITEARDOWNEND="$(date +%s%3N)"
OUTPUTDIRCOI="$WORKSPACE/retorchcostestimationdata/exec$BUILD_NUMBER/COI.data"
# The COI tear-down timestamps must be written BEFORE savetjoblifecycledata.sh, which reads them from this file
echo -n ";$COITEARDOWNSTART;$COITEARDOWNEND" >> "$OUTPUTDIRCOI"

# Run saveTJobLifecycledata.sh script
echo "Running saveTJobLifecycledata.sh script..."
if bash "$SCRIPTS_FOLDER/savetjoblifecycledata.sh"; then
    "$SCRIPTS_FOLDER/printLog.sh" "DEBUG" "COI-tear-down" "Teardown process completed successfully."
    "$SCRIPTS_FOLDER/printLog.sh" "DEBUG" "COI-tear-down" "Script completed successfully."
else
    status=$?
    "$SCRIPTS_FOLDER/printLog.sh" "ERROR" "COI-tear-down" "Lifecycle export failed."
    # Profiling is optional; the report stage will report the failed conversion.
    [ "$status" -eq 2 ] && exit 0
    exit "$status"
fi
