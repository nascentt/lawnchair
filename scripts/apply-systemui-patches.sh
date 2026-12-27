#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
SUBMODULE="$ROOT/platform_frameworks_libs_systemui"
PATCH="$ROOT/patches/systemui/notification-count-pill.patch"
EXPECTED_BASE="3a7369cfb450dae8f7a8e9b5c594a43cc29db4d0"

if [[ ! -d "$SUBMODULE" ]] || ! git -C "$SUBMODULE" rev-parse --is-inside-work-tree >/dev/null 2>&1; then
    echo "SystemUI submodule is missing. Run: git submodule update --init platform_frameworks_libs_systemui" >&2
    exit 1
fi
if [[ ! -f "$PATCH" ]]; then
    echo "Patch file not found: $PATCH" >&2
    exit 1
fi

actual_base="$(git -C "$SUBMODULE" rev-parse HEAD)"
if [[ "$actual_base" != "$EXPECTED_BASE" ]]; then
    echo "SystemUI submodule is at $actual_base; this patch expects $EXPECTED_BASE." >&2
    echo "Review/rebase the patch before applying it to a different upstream revision." >&2
    exit 1
fi

if git -C "$SUBMODULE" apply --check "$PATCH" 2>/dev/null; then
    git -C "$SUBMODULE" apply "$PATCH"
    echo "Applied the Nightly notification-count pill patch to SystemUI."
elif git -C "$SUBMODULE" apply --reverse --check "$PATCH" 2>/dev/null; then
    echo "The Nightly notification-count pill patch is already applied."
else
    echo "SystemUI has conflicting local changes; patch was not applied." >&2
    exit 1
fi
