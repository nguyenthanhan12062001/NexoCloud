#!/usr/bin/env bash
set -euo pipefail

# Independent GitHub Workflow Rollback Script
# Restores ONLY CI/CD workflow files to a target commit or workflow-v* tag
# without modifying application source code, losing Git history, or moving app release tags.

if [ $# -lt 1 ]; then
  echo "Usage: $0 <target-commit-or-workflow-tag>"
  exit 1
fi

TARGET_REF="$1"

if ! git rev-parse --verify "${TARGET_REF}^{commit}" >/dev/null 2>&1; then
  echo "ERROR: Reference '$TARGET_REF' does not resolve to a valid commit."
  exit 1
fi

BEFORE_SHA="$(git rev-parse HEAD)"
echo "Current HEAD: $BEFORE_SHA"
echo "Rolling back ONLY workflow infrastructure to: $TARGET_REF"

git checkout "$TARGET_REF" -- \
  .github/workflows/ \
  .github/actions/ \
  .github/scripts/ \
  workflow-version.json

echo "Restored workflow paths from $TARGET_REF. Inspecting diff:"
git status --short -- .github/ workflow-version.json

echo ""
echo "Next step to finalize without rewriting history or touching app tags:"
echo "  git commit -m \"ci: rollback workflow infrastructure to $TARGET_REF (from $BEFORE_SHA)\""
