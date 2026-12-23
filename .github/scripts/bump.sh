#!/bin/bash
# The next version number, written into app/build.gradle.kts of this checkout and nowhere else. The same commit
# always gives the same version, so the job that builds the app and the job that releases it agree on it.
set -euo pipefail
old_code=$(grep -oP 'versionCode\s*=\s*\K\d+' app/build.gradle.kts)
old_name=$(grep -oP 'versionName\s*=\s*"\K[^"]+' app/build.gradle.kts)
new_code=$((old_code + 1))
new_name="${old_name%.*}.$(( ${old_name##*.} + 1 ))"
sed -i "s/versionCode = $old_code/versionCode = $new_code/" app/build.gradle.kts
sed -i "s/versionName = \"$old_name\"/versionName = \"$new_name\"/" app/build.gradle.kts
echo "tag=v$new_name" >> "$GITHUB_OUTPUT"
echo "name=$new_name" >> "$GITHUB_OUTPUT"
echo "Bumped $old_name (code $old_code) -> $new_name (code $new_code)"

# The likeliest thing to be missing. ChangelogTest stops the release for it too, but only once the app has
# been compiled, minutes later.
if ! grep -qF "VersionLog(\"$new_name\"" app/src/main/java/com/appblocker/data/Changelog.kt; then
  echo "::error::No 'What's new' entry for $new_name. Add one at the top of data/Changelog.kt, then publish."
  exit 1
fi
