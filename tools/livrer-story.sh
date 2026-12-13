#!/usr/bin/env bash
# Clôt une story : ferme son ticket GitHub avec la preuve et coche la case dans le ticket de son epic.
# Usage : tools/livrer-story.sh <numéro de story, ex. 04> "<preuve>"
set -euo pipefail
R=vantaflow/titi
n="$1"; preuve="$2"
num=$(gh issue list -R "$R" --state all --search "S-$n in:title" --json number,title --jq ".[] | select(.title | startswith(\"S-$n \")) | .number")
epic_label=$(gh issue view "$num" -R "$R" --json labels --jq '.labels[].name | select(startswith("epic-"))')
epic=$(gh issue list -R "$R" --state all --label epic --label "$epic_label" --json number --jq '.[0].number')
commit=$(git rev-parse --short HEAD)
gh issue close "$num" -R "$R" -c "Livré en $commit — $preuve" >/dev/null
body=$(gh issue view "$epic" -R "$R" --json body --jq .body)
gh issue edit "$epic" -R "$R" --body "${body/- \[ \] #$num /- [x] #$num }" >/dev/null
echo "story S-$n (#$num) close, epic #$epic cochée"
