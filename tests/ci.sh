#!/usr/bin/env bash
# Builds the application image, then runs the smoke suite, then the regression suite. Stops at the first failure.
# Usage: tests/ci.sh
set -euo pipefail
cd "$(dirname "$0")"; app=$(realpath ..)
(cd "$app/web" && npm ci && npm run build)
(cd "$app/service" && mvn -B -q package -DskipTests)
docker build -q -t rules-engine:candidate "$app"
mvn -B test -Dsuite=smoke -Dapp.image=rules-engine:candidate
mvn -B test -Dsuite=regression -Dapp.image=rules-engine:candidate
