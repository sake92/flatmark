#!/bin/bash
# Builds the fat JAR and puts a sh/cmd launcher in front of it, so it runs directly: ./flatmark build
# Usage: scripts/build-executable-jar.sh <output file>
set -euo pipefail

output="${1:?Usage: $0 <output file>}"
root="$(cd "$(dirname "$0")/.." && pwd)"

(cd "$root" && deder exec -t assembly -m cli)
cat "$root/scripts/launcher-prelude" "$root/.deder/out/cli/assembly/out.jar" > "$output"
chmod +x "$output"
