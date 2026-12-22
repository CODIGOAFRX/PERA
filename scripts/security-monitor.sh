#!/usr/bin/env bash
# Run from a privileged timer on the Docker host. Never transmit logs or credentials.
set -euo pipefail
cd "$(dirname "$0")/../infra"
compose=(docker compose -f docker-compose.yml -f compose.client.yml)
issues=()
if ! logs=$("${compose[@]}" logs --no-color --since 6m identity-service postgres backups frontend); then
  issues+=("LOG_UNAVAILABLE")
else
  for event in LOGIN_BLOCKED MFA_FAILED PASSWORD_CHANGE_FAILED MFA_DISABLE MFA_RENEW RECOVERY_USED PASSWORD_CHANGED ADMIN_CHANGE BACKUP_FAILED; do
    count=$(grep -ic "PERA_SECURITY $event" <<< "$logs" || true)
    if ((count>0)); then issues+=("$event=$count"); fi
  done
  count=$(grep -c ' 429 ' <<< "$logs" || true)
  if ((count>=10)); then issues+=("RATE_LIMIT=$count"); fi
fi
if ! running=$("${compose[@]}" ps --services --status running); then
  issues+=("DOCKER_UNAVAILABLE")
else
  for service in postgres identity-service frontend api-gateway sales-service finance-service activity-service operations-service master-data-service licensing-service backups; do
    if ! grep -Fxq "$service" <<< "$running"; then issues+=("DOWN=$service"); fi
  done
  if "${compose[@]}" ps --format json | grep -Eq '"Health":[ ]*"unhealthy"'; then issues+=("UNHEALTHY"); fi
fi
if ((${#issues[@]})); then
  message="PERA_SECURITY ${issues[*]}"
  echo "$message" >&2
  if [[ -n "${PERA_ALERT_CURL_CONFIG:-}" ]]; then
    curl -q --config "$PERA_ALERT_CURL_CONFIG" --proto '=https' --fail --silent --show-error --max-time 10 \
      -H 'Content-Type: application/json' --data "{\"text\":\"$message\"}" -o /dev/null
  fi
  exit 1
fi
