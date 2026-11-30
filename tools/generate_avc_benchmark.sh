#!/bin/sh
set -eu

destination=${1:-android/app/build/generated/benchmark-assets}
encoder=${ACIT_FFMPEG:-ffmpeg}
mkdir -p "$destination"

encode() {
    size=$1
    rate=$2
    "$encoder" -hide_banner -loglevel error -y \
        -f lavfi -i "color=red:s=$size:r=$rate:d=0.5" \
        -f lavfi -i "color=blue:s=$size:r=$rate:d=2.5" \
        -filter_complex_threads 1 -filter_complex '[0:v][1:v]concat=n=2:v=1:a=0[out]' \
        -map '[out]' -r "$rate" -c:v libx264 -threads 2 -preset veryfast -profile:v baseline \
        -g "$rate" -sc_threshold 0 -pix_fmt yuv420p -movflags +faststart \
        "$destination/avc-$size-$rate.mp4"
}

encode 1280x720 30
encode 1920x1080 30
encode 1920x1080 60
