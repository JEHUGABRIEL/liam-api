#!/usr/bin/env bash
set -euo pipefail

: "${DEPLOY_TOKEN:?Render API token required}"
: "${RENDER_SERVICE_ID:?Render service ID required}"
: "${BACKEND_URL:?Backend URL required}"
: "${IMAGE_URL:?Docker image digest required}"

deploys="https://api.render.com/v1/services/$RENDER_SERVICE_ID/deploys"
auth=(--header "Authorization: Bearer $DEPLOY_TOKEN")
payload=$(jq -cn --arg image "$IMAGE_URL" '{imageUrl: $image}')
deploy=$(curl --fail --silent --show-error --max-time 30 "${auth[@]}" \
  --header 'Content-Type: application/json' --data "$payload" "$deploys")
deploy_id=$(jq -er '.id | select(test("^dep-[a-z0-9]+$"))' <<<"$deploy")
echo "Render deploy $deploy_id · $IMAGE_URL"

for ((attempt=1; attempt<=60; attempt++)); do
  status=$(curl --fail --silent --show-error --max-time 10 "${auth[@]}" "$deploys/$deploy_id" | jq -er '.status')
  case "$status" in
    live)
      http_body=$(curl --fail --silent --show-error --max-time 20 --retry 3 --retry-all-errors "${BACKEND_URL%/}/api/health")
      jq -e '.status == "UP"' <<<"$http_body" >/dev/null
      plans=$(curl --fail --silent --show-error --max-time 20 "${BACKEND_URL%/}/api/fitness/plans")
      jq -e 'type == "array"' <<<"$plans" >/dev/null

      pageant_body=$(mktemp)
      trap 'rm -f "$pageant_body"' EXIT
      pageant_status=$(curl --silent --show-error --max-time 20 -o "$pageant_body" \
        --write-out '%{http_code}' "${BACKEND_URL%/}/api/pageant/editions/current")
      case "$pageant_status" in
        200) jq -e '.registrationOpen == true' "$pageant_body" >/dev/null ;;
        404) jq -e '.code == "NO_OPEN_EDITION"' "$pageant_body" >/dev/null ;;
        *) echo "::error::Unexpected current pageant HTTP status $pageant_status."; exit 1 ;;
      esac

      printf 'Image: `%s`\n\nRender deploy: `%s`\n\nHealth: UP\n\nFitness plans: OK\n\nCurrent pageant: HTTP %s\n' \
        "$IMAGE_URL" "$deploy_id" "$pageant_status" >> "$GITHUB_STEP_SUMMARY"
      exit 0
      ;;
    build_failed|update_failed|pre_deploy_failed|canceled|deactivated)
      echo "::error::Render deploy $deploy_id ended with status $status."
      exit 1
      ;;
    *) sleep 10 ;;
  esac
done

echo "::error::Timed out waiting for Render deploy $deploy_id."
exit 1
