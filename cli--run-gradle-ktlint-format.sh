#!/usr/bin/env bash

set -e

./gradlew --rerun-tasks --continue --show-version ktlintFormat
