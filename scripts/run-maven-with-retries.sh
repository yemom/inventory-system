#!/usr/bin/env sh

set -u

max_attempts="${MAVEN_RETRY_MAX_ATTEMPTS:-4}"
attempt=1
log_file="${RUNNER_TEMP:-/tmp}/stockflow-maven-${$}.log"

while [ "$attempt" -le "$max_attempts" ]; do
  echo "Maven attempt $attempt of $max_attempts"
  if "$@" >"$log_file" 2>&1; then
    cat "$log_file"
    rm -f "$log_file"
    exit 0
  fi
  cat "$log_file"

  if grep -Eqi '(^|[^0-9])(429|502|503|504)([^0-9]|$)|too many requests|rate limit|temporarily unavailable' "$log_file"; then
    if [ "$attempt" -lt "$max_attempts" ]; then
      delay=$((attempt * 15))
      echo "Transient Maven repository failure detected; retrying in ${delay}s"
      sleep "$delay"
      attempt=$((attempt + 1))
      continue
    fi
  fi

  rm -f "$log_file"
  exit 1
done
