#!/usr/bin/env bash
# Fetch the pinned whisper.cpp source tree that the app's native speech library
# compiles against (app-src/app/src/main/cpp/CMakeLists.txt references it via a
# relative path). whisper.cpp is a third-party MIT dependency: it is gitignored
# and fetched on demand, never committed — same pattern as android-sdk/.
#
# Usage:  ml/setup_whisper_cpp.sh
set -euo pipefail

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
DEST="$REPO_ROOT/app-src/app/src/main/cpp/whisper.cpp"
UPSTREAM="https://github.com/ggml-org/whisper.cpp"
PINNED_COMMIT="c331e9ca30b539cb5104150cabd654b6d6cd011c"

if [ -d "$DEST/.git" ]; then
    echo "whisper.cpp already present at:"
    echo "  $DEST"
    echo "  HEAD: $(git -C "$DEST" rev-parse HEAD)"
    echo "Nothing to do. (To re-pin: rm -rf '$DEST' and re-run this script.)"
    exit 0
fi

echo "Fetching whisper.cpp @ ${PINNED_COMMIT:0:12} into:"
echo "  $DEST"
mkdir -p "$(dirname "$DEST")"

# Shallow clone first (fast); fetch the exact pinned commit only if needed.
git clone --depth 1 "$UPSTREAM" "$DEST"
if ! git -C "$DEST" cat-file -e "${PINNED_COMMIT}^{commit}" 2>/dev/null; then
    echo "Pinned commit not in the shallow clone — fetching it explicitly..."
    git -C "$DEST" fetch --depth 1 origin "$PINNED_COMMIT"
fi
git -C "$DEST" checkout --force "$PINNED_COMMIT"
# ggml is vendored in-tree in current whisper.cpp; submodules are a no-op but
# kept for safety in case a future pin reverts to submodule layout.
git -C "$DEST" submodule update --init --recursive >/dev/null 2>&1 || true

echo
echo "whisper.cpp ready:"
git -C "$DEST" rev-parse HEAD
echo "Expected: $PINNED_COMMIT"