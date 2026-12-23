#!/bin/bash
# run_screens.sh PART OF: this phone's share of the rendering tests, once the test app is built.
#
# screens.yml starts the build in the background before the phone boots. If that build failed, the gradle call
# below simply does it again and fails with the reason, in the step where people look for it.
set -euo pipefail
part=$1 of=$2

pid=$(cat "$RUNNER_TEMP/build.pid")
since=$(date +%s)
while kill -0 "$pid" 2>/dev/null; do sleep 1; done
echo "Waited $(( $(date +%s) - since )) s for the build that ran while the phone was starting. Its last lines:"
tail -n 6 "$RUNNER_TEMP/build.log"

# AndroidJUnitRunner splits by a hash of each test's name: every test lands on exactly one phone.
exec gradle -p . :app:connectedGithubDebugAndroidTest \
  "-Pandroid.testInstrumentationRunnerArguments.numShards=$of" \
  "-Pandroid.testInstrumentationRunnerArguments.shardIndex=$(( part - 1 ))"
