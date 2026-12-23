#!/usr/bin/env bash
# 一次构建：Vue 3 前端 -> Spring Boot 静态资源 -> 后端 jar
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"

cd "$ROOT_DIR/frontend"
if [[ ! -d node_modules ]]; then
  npm install --no-audit --no-fund
fi
npm run build

rm -rf "$ROOT_DIR/backend/src/main/resources/static"
mkdir -p "$ROOT_DIR/backend/src/main/resources/static"
cp -R "$ROOT_DIR/frontend/dist/." "$ROOT_DIR/backend/src/main/resources/static/"

cd "$ROOT_DIR/backend"
mvn ${MAVEN_EXTRA_ARGS:-} -q test
mvn ${MAVEN_EXTRA_ARGS:-} -q -DskipTests package

echo "构建完成：backend/target/invigilation-system-1.0.0.jar"
echo "启动后可访问：http://127.0.0.1:8088/#/arrangements"
