#!/usr/bin/env bash
# Запуск ProDom Assistant локально.
# Требует: собранный jar (mvn -DskipTests package), заполненный .env, поднятый PostgreSQL.
set -euo pipefail
cd "$(dirname "$0")"

# JDK 17 — целевая версия у заказчика. Если не найдена, берём java из PATH.
if [ -z "${JAVA_HOME:-}" ] && command -v /usr/libexec/java_home >/dev/null 2>&1; then
  JAVA17="$(/usr/libexec/java_home -v 17 2>/dev/null || true)"
  if [ -n "$JAVA17" ]; then
    export JAVA_HOME="$JAVA17"
  fi
fi
[ -n "${JAVA_HOME:-}" ] && export PATH="$JAVA_HOME/bin:$PATH"

# Секреты и ключи — из .env (в git не коммитится).
if [ -f .env ]; then
  set -a
  # shellcheck disable=SC1091
  source .env
  set +a
fi

JAR=target/prodom-assistant-0.1.0-SNAPSHOT.jar
if [ ! -f "$JAR" ]; then
  echo "Не найден $JAR — сначала соберите: mvn -DskipTests package" >&2
  exit 1
fi

exec java -jar "$JAR"
