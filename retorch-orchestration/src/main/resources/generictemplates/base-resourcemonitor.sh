#!/bin/bash
# Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
# All intellectual property rights on this file belong to GIIS.
# The resourcemonitor.sh script measures the CPU, memory and storage used by the containers of a TJob.
#   start <TJobName> : launches a background sampler (every RETORCH_MONITOR_INTERVAL seconds, default 5)
#   stop  <TJobName> : stops the sampler of the TJob
#   startbrowsers    : launches the background sampler of the containerized browsers (see below)
#   stopbrowsers     : stops it
#   export           : writes the usage file, $WORKSPACE/artifacts/usageprofile-<sutname>-<branch>-<exec>.csv (the name comes from usagefile.sh), with the
#                      lifecycle phases of the TJobs (taken from the lifecycle file written by
#                      savetjoblifecycledata.sh, which is removed) and all the resource measurements
# Columns: kind;tjobname;stage;item;start;end;cpu_percent;mem_bytes;disk_bytes;image;image_bytes;volume_bytes
#   kind=phase     : item is the lifecycle phase of the TJob (the COI phases belong to the TJob named COI), from start to end
#   kind=sample    : item is the container, start is the instant of the sample (same clock as the phases), disk_bytes is
#                    the size of the writable layer of the container
#   kind=container : one row per container, the first time it is seen: image, size of the image and size of the volumes
#                    it mounts
# Memory and storage are expressed in bytes, CPU in percentage of one core.

DATA_DIR="$WORKSPACE/retorchcostestimationdata/exec$BUILD_NUMBER"
INTERVAL="${RETORCH_MONITOR_INTERVAL:-5}"
# Image regex of the browser containers (extended regex over the image name). Precedence: the environment variable
# RETORCH_BROWSER_IMAGES, then the property browser-container-images of retorchCI.properties (the optional line below),
# then the default (RETORCH_BROWSER_NAMES, an optional regex over the container NAME, adds containers). The long-lived selenium/hub and selenium/node-docker are shared infrastructure: they are always excluded.
${OPTIONAL_BROWSER_IMAGES_CONFIGURED}
BROWSER_IMAGES_DEFAULT='selenium/(standalone-|node-(chrome|firefox|edge|opera)|video)'
BROWSER_IMAGES="${RETORCH_BROWSER_IMAGES:-${BROWSER_IMAGES_CONFIGURED:-$BROWSER_IMAGES_DEFAULT}}"
BROWSERS_FILE="$DATA_DIR/resources-browsers.csv"
# TJobs (lower case ids, space separated) that declare a browser resource: only they receive the rows of the browsers.
# Empty (no TJob declares one): every TJob is a candidate.
BROWSER_TJOBS='${BROWSER_TJOBS_PLACEHOLDER}'
HEADER="kind;tjobname;stage;item;start;end;cpu_percent;mem_bytes;disk_bytes;image;image_bytes;volume_bytes"

# Converts "1.5GiB" / "12kB" / "0B" into bytes
to_bytes='function b(s,  n,u){n=s+0;u=s;gsub(/[0-9.]/,"",u);
  if(u~/^[Kk]i?B$/)n*=(u~/i/?1024:1000);else if(u~/^Mi?B$/)n*=(u~/i/?1048576:1000000);
  else if(u~/^Gi?B$/)n*=(u~/i/?1073741824:1000000000);else if(u~/^Ti?B$/)n*=(u~/i/?1099511627776:1000000000000);
  return int(n)}'

image_bytes() {
  docker image inspect -f '{{.Size}}' "$1" 2>/dev/null || echo 0
}

# Sum of the sizes of the volumes (named or anonymous) mounted by the container $1
volume_bytes() {
  local mounted
  mounted=$(docker inspect -f '{{range .Mounts}}{{if eq .Type "volume"}}{{.Name}} {{end}}{{end}}' "$1" 2>/dev/null)
  if [ -z "$mounted" ]; then echo 0; return; fi
  docker system df -v 2>/dev/null | awk -v want="$mounted" "$to_bytes"'
    BEGIN{n=split(want,w," ");for(i=1;i<=n;i++)m[w[i]]=1}
    /^Local Volumes space usage/{on=1;next}
    on&&/^VOLUME NAME/{next}
    on&&NF==0{if(seen)on=0;next}
    on&&NF>=2{seen=1;if($1 in m)t+=b($NF)}
    END{print int(t)}'
}

# One "container" row for every container of the TJob that has not been seen before
new_containers() {
  local tjob="$1" ts="$2" seen="$DATA_DIR/seen-$1.txt" name image
  docker ps --filter "label=com.docker.compose.project=$tjob" --format '{{.Names}};{{.Image}}' |
    while IFS=';' read -r name image; do
      grep -qxF "$name" "$seen" 2>/dev/null && continue
      echo "$name" >>"$seen"
      printf 'container;%s;;%s;%s;;;;;%s;%s;%s\n' "$tjob" "$name" "$ts" "$image" "$(image_bytes "$image")" "$(volume_bytes "$name")"
    done
}

sample() {
  local tjob="$1" ts ids disk
  ts=$(date +%s%3N)
  ids=$(docker ps -q --filter "label=com.docker.compose.project=$tjob")
  [ -z "$ids" ] && return
  new_containers "$tjob" "$ts"
  disk=$(docker ps -s --filter "label=com.docker.compose.project=$tjob" --format '{{.Names}};{{.Size}}')
  # shellcheck disable=SC2086
  docker stats --no-stream --format '{{.Name}};{{.CPUPerc}};{{.MemUsage}}' $ids |
    awk -F';' -v ts="$ts" -v tjob="$tjob" -v disk="$disk" "$to_bytes"'
      BEGIN{n=split(disk,rows,"\n");for(i=1;i<=n;i++){split(rows[i],p,";");split(p[2],q," ");d[p[1]]=b(q[1])}}
      {split($3,m," / ");sub(/%/,"",$2);printf "sample;%s;;%s;%s;;%s;%d;%d;;;\n",tjob,$1,ts,$2,b(m[1]),d[$1]}'
}

# Running containers (Name;Image) whose image is a browser container, whatever the compose project they belong to
browser_containers() {
  docker ps --format '{{.Names}};{{.Image}}' |
    awk -F';' -v re="$BROWSER_IMAGES" -v names="$RETORCH_BROWSER_NAMES" '($2 ~ re || (names != "" && $1 ~ names)) && $2 !~ /selenium\/(hub|node-docker)(:|$)/'
}

# Raw rows (pseudo TJob BROWSERS) of the browser containers: a "container" row the first time one is seen, and a "sample"
sample_browsers() {
  local ts found names disk name image
  ts=$(date +%s%3N)
  found=$(browser_containers)
  [ -z "$found" ] && return
  echo "$found" | while IFS=';' read -r name image; do
    grep -qxF "$name" "$DATA_DIR/seen-BROWSERS.txt" 2>/dev/null && continue
    echo "$name" >>"$DATA_DIR/seen-BROWSERS.txt"
    printf 'container;BROWSERS;;%s;%s;;;;;%s;%s;%s\n' "$name" "$ts" "$image" "$(image_bytes "$image")" "$(volume_bytes "$name")"
  done
  names=$(echo "$found" | cut -d';' -f1 | tr '\n' ' ')
  disk=$(docker ps -s --format '{{.Names}};{{.Size}}')
  # shellcheck disable=SC2086
  docker stats --no-stream --format '{{.Name}};{{.CPUPerc}};{{.MemUsage}}' $names |
    awk -F';' -v ts="$ts" -v disk="$disk" "$to_bytes"'
      BEGIN{n=split(disk,rows,"\n");for(i=1;i<=n;i++){split(rows[i],p,";");split(p[2],q," ");d[p[1]]=b(q[1])}}
      {split($3,m," / ");sub(/%/,"",$2);printf "sample;BROWSERS;;%s;%s;;%s;%d;%d;;;\n",$1,ts,$2,b(m[1]),d[$1]}'
}

# Assigns the rows of the browsers file ($2) to the TJobs of the lifecycle file ($1) by time window (see the header).
# Only the TJobs of BROWSER_TJOBS are candidates (every TJob when it is empty).
# The browser containers are shared and long-lived (they exist before the execution and serve every TJob), so:
#  - disk_bytes is the growth of the writable layer since the first sample of this execution (never negative), because the
#    absolute size holds the history of previous builds; it is split, like CPU and memory, among the matching TJobs
#  - volume_bytes of the container row is split equally among the TJobs that used the container; image_bytes is NOT split: like
#    every other image, each TJob keeps its full size (its own footprint) and the usage profile counts a shared image once
#    when it adds up the disk of the whole execution
assign_browsers() {
  awk -F';' -v bt="$BROWSER_TJOBS" '
    FNR==NR{gsub(/\r/,"");if(FNR>1&&$1!=""){t++;name[t]=$1;stage[t]=$2;ss[t]=$5+0;te[t]=$10+0;xs[t]=$7+0;xe[t]=$8+0;cand[t]=(bt==""||index(" "bt" "," "$1" ")>0)};next}
    $1=="container"{info[$4]=$10";"$11";"$12;next}
    $1!="sample"{next}
    {ts=$5+0;n=0
     if(!($4 in base))base[$4]=$9+0
     for(i=1;i<=t;i++)if(cand[i]&&xs[i]>0&&xe[i]>0&&ts>=xs[i]&&ts<=xe[i])m[++n]=i
     if(n==0)for(i=1;i<=t;i++)if(cand[i]&&ss[i]>0&&te[i]>0&&ts>=ss[i]&&ts<=te[i])m[++n]=i
     if(n==0)next
     cpu=(n==1)?$7:sprintf("%.2f",$7/n)
     grow=$9-base[$4];if(grow<0)grow=0
     for(k=1;k<=n;k++){i=m[k]
       if(!((i,$4) in got)){got[i,$4]=1;users[$4]++;o++;kind[o]="c";who[o]=i;item[o]=$4;when[o]=$5}
       o++;kind[o]="s";line[o]=sprintf("sample;%s;%s;%s;%s;;%s;%d;%d;;;",name[i],stage[i],$4,$5,cpu,int($8/n),int(grow/n))}}
    END{for(j=1;j<=o;j++){
      if(kind[j]=="s"){print line[j];continue}
      split(info[item[j]],c,";");u=users[item[j]]
      printf "container;%s;%s;%s;%s;;;;;%s;%d;%d\n",name[who[j]],stage[who[j]],item[j],when[j],c[1],c[2],int(c[3]/u)}}' "$1" "$2"
}

# Lifecycle file (one row per TJob, one column per phase boundary) -> one "phase" row per TJob phase
phases() {
  awk -F';' 'NR>1{gsub(/\r/,"");
    printf "phase;%s;%s;tjob-setup;%s;%s;;;;;;\n",$1,$2,$5,$6;
    printf "phase;%s;%s;tjob-testexec;%s;%s;;;;;;\n",$1,$2,$7,$8;
    printf "phase;%s;%s;tjob-teardown;%s;%s;;;;;;\n",$1,$2,$9,$10;
    if(!coi){coi=1;
      printf "phase;COI;;COI-setup;%s;%s;;;;;;\n",$3,$4;
      printf "phase;COI;;coi-teardown;%s;%s;;;;;;\n",$11,$12}}' "$1"
}

case "$1" in
  start)
    mkdir -p "$DATA_DIR"
    out="$DATA_DIR/resources-$2.csv"
    : >"$out"
    : >"$DATA_DIR/seen-$2.txt"
    ( while true; do sample "$2" >>"$out"; sleep "$INTERVAL"; done ) >/dev/null 2>&1 &
    echo $! >"$DATA_DIR/resources-$2.pid"
    ;;
  startbrowsers)
    mkdir -p "$DATA_DIR"
    : >"$BROWSERS_FILE"
    : >"$DATA_DIR/seen-BROWSERS.txt"
    ( while true; do sample_browsers >>"$BROWSERS_FILE"; sleep "$INTERVAL"; done ) >/dev/null 2>&1 &
    echo $! >"$DATA_DIR/resources-browsers.pid"
    ;;
  stopbrowsers)
    pidfile="$DATA_DIR/resources-browsers.pid"
    if [ -f "$pidfile" ]; then
      kill "$(cat "$pidfile")" 2>/dev/null
      rm -f "$pidfile"
    fi
    ;;
  stop)
    pidfile="$DATA_DIR/resources-$2.pid"
    if [ -f "$pidfile" ]; then
      kill "$(cat "$pidfile")" 2>/dev/null
      rm -f "$pidfile"
    fi
    ;;
  export)
    out=$("$SCRIPTS_FOLDER/usagefile.sh") || exit 1
    lifecycle="$WORKSPACE/artifacts/lifecycletimingsexec${BRANCH_NAME///}-${BUILD_NUMBER}.csv"
    mkdir -p "$WORKSPACE/artifacts" || exit 1
    tmp="${out}.tmp"
    rm -f "$out" "$tmp" || exit 1
    if ! (
      echo "$HEADER" || exit 1
      if [ -f "$lifecycle" ]; then
        phases "$lifecycle" || exit 1
        if [ -f "$BROWSERS_FILE" ]; then
          assign_browsers "$lifecycle" "$BROWSERS_FILE" || exit 1
        fi
      fi
      for f in "$DATA_DIR"/resources-*.csv; do
        if [ -e "$f" ] && [ "$f" != "$BROWSERS_FILE" ]; then
          cat "$f" || exit 1
        fi
      done
    ) >"$tmp"; then
      rm -f "$tmp"
      exit 1
    fi
    mv "$tmp" "$out" || exit 1
    if [ -f "$lifecycle" ]; then
      rm -f "$lifecycle" || exit 1
    fi
    ;;
  *)
    "$SCRIPTS_FOLDER/printLog.sh" "ERROR" "resourcemonitor" "Usage: $0 start|stop <TJobName> | startbrowsers | stopbrowsers | export"
    exit 1
    ;;
esac
exit 0
