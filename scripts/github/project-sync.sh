#!/usr/bin/env bash
# Sync one issue or pull request onto the organization's Projects v2 board.
#
# Uses the Projects v2 REST API, which has write routes for ORGANIZATION-owned projects:
#   POST  /orgs/{org}/projectsV2/{n}/items             add an item
#   PATCH /orgs/{org}/projectsV2/{n}/items/{item_id}   set field values
#   GET   /orgs/{org}/projectsV2/{n}/fields            discover field and option ids
#
# User-owned projects have the same routes, but GitHub states they do "not work with GitHub App
# user access tokens, GitHub App installation access tokens, or fine-grained personal access
# tokens" -- only a classic PAT. Moving the project under an organization is what lets this run
# on a short-lived App installation token instead of a long-lived classic PAT.
#
# Env:
#   GH_TOKEN         App installation token (or classic PAT with `project`)
#   ORG              organization login
#   PROJECT_NUMBER   project number from its URL
#   REPO             owner/repo
#   NUMBER           issue or PR number
#   ITEM_TYPE        Issue | PullRequest
#   TARGET_STAGE     e.g. "in-review"; empty to add the item without setting Stage
#   FIELD_NAME       single-select field to set (default: Stage)
#
#   --resolve-only   read a fields payload on stdin and print "<field_id> <option_id>";
#                    used by the offline tests, makes no network call.
set -uo pipefail

FIELD_NAME="${FIELD_NAME:-Stage}"

# Map a label to a project option name.
#   stage:in-dev      -> "In dev"    (stage labels are prose in the board: transform them)
#   priority:p1-high  -> "p1-high"   (other axes mirror the label verbatim)
# Anything without a known prefix is passed through untouched, so the script works for any
# single-select field without needing a new rule here.
stage_to_option() {
  case "$1" in
    stage:*) printf '%s' "${1#stage:}" | tr '-' ' ' | sed -E 's/^(.)/\u\1/' ;;
    *:*)     printf '%s' "${1#*:}" ;;
    *)       printf '%s' "$1" ;;
  esac
}

resolve() { # stdin: fields payload. prints "<field_id> <option_id>"
  local want="$1" field="$2"
  # A field's own `name` is a string, but an OPTION's `name` is an object {html, raw}
  # and an option's `id` is a STRING ("option_1"), while a field's `id` is an integer.
  jq -r --arg f "$field" --arg o "$want" '
    (if type == "array" then . else (.fields // []) end) as $fs
    | ($fs[] | select(.name == $f)) as $field
    | ($field.options // [])[]
    | ((.name.raw // .name) | tostring) as $n
    | select(($n | ascii_downcase) == ($o | ascii_downcase))
    | "\($field.id)\t\(.id)"
  ' | head -1
}

if [ "${1:-}" = "--resolve-only" ]; then
  want=$(stage_to_option "${TARGET_STAGE:-}")
  out=$(resolve "$want" "$FIELD_NAME" | tr '\t' ' ')
  [ -n "$out" ] || { echo "no option matching '$want' in field '$FIELD_NAME'" >&2; exit 1; }
  echo "$out"
  exit 0
fi

for v in GH_TOKEN ORG PROJECT_NUMBER REPO NUMBER ITEM_TYPE; do
  [ -n "${!v:-}" ] || { echo "missing required env: $v" >&2; exit 2; }
done
OWNER="${REPO%%/*}" NAME="${REPO##*/}"
BASE="orgs/$ORG/projectsV2/$PROJECT_NUMBER"

# 1. Add the item. Already present is not an error -- capture the id either way.
item_id=$(gh api "$BASE/items" -X POST \
            -f "type=$ITEM_TYPE" -f "owner=$OWNER" -f "repo=$NAME" -F "number=$NUMBER" \
            --jq '.id' 2>/dev/null) || true

if [ -z "${item_id:-}" ]; then
  echo "add returned no id; searching existing items for $REPO#$NUMBER" >&2
  item_id=$(gh api --paginate "$BASE/items" \
            --jq ".[] | select(.content.number == $NUMBER
                               and (.content.repository.name // \"$NAME\") == \"$NAME\") | .id" \
            2>/dev/null | head -1)
fi
[ -n "${item_id:-}" ] || { echo "could not add or find the board item for $REPO#$NUMBER" >&2; exit 1; }
echo "item id: $item_id"

# 2. Set the Stage field, if one was asked for.
[ -n "${TARGET_STAGE:-}" ] || { echo "no TARGET_STAGE -- item added, field left alone"; exit 0; }

want=$(stage_to_option "$TARGET_STAGE")
IFS=$'\t' read -r field_id option_id < <(gh api "$BASE/fields" --paginate | resolve "$want" "$FIELD_NAME")
if [ -z "${field_id:-}" ] || [ -z "${option_id:-}" ]; then
  echo "no option '$want' on field '$FIELD_NAME' in project $ORG/#$PROJECT_NUMBER" >&2
  echo "add it to the project, or fix the stage: label" >&2
  exit 1
fi

jq -n --argjson f "$field_id" --arg v "$option_id" '{fields:[{id:$f, value:$v}]}' \
  | gh api "$BASE/items/$item_id" -X PATCH --input - --silent
echo "set $FIELD_NAME = $want (field $field_id, option $option_id)"
