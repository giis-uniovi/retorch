#!/bin/bash
# Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
# All intellectual property rights on this file belong to GIIS.
# The usagefile.sh script prints the path of the usage file of the execution:
#   $WORKSPACE/artifacts/usageprofile-<sutname>-<branchname>-<exec>.csv
# It is the only place where that name is computed: resourcemonitor.sh (export, which writes the file) and
# generateusageprofile.sh (which reads it) both call it, so they cannot disagree.
#   <sutname>    the name of the tested repository, as the usage profile page shows it as SUT: the last segment of
#                GIT_URL without .git (https://host/org/repo.git, git@host:org/repo.git and a trailing slash are
#                accepted); when GIT_URL is empty, the system name given to the orchestrator at generation time
#   <branchname> BRANCH_NAME without the slashes
#   <exec>       BUILD_NUMBER (a dash separates it from the branch, so a branch ending in a digit is not ambiguous)
# Every character that is not a letter, a digit, '.', '_' or '-' becomes '_' in the three parts.

SUT_NAME_DEFAULT='${SUT_NAME_PLACEHOLDER}'

sut="${GIT_URL%/}"
sut="${sut%.git}"
sut="${sut%/}"
sut="${sut##*/}"
sut="${sut##*:}"
[ -z "$sut" ] && sut="$SUT_NAME_DEFAULT"

clean() {
    printf '%s' "$1" | tr -c 'A-Za-z0-9._-' '_'
}

echo "$WORKSPACE/artifacts/usageprofile-$(clean "$sut")-$(clean "${BRANCH_NAME///}")-$(clean "$BUILD_NUMBER").csv"
