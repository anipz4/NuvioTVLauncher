#!/usr/bin/env bash
# The quick checks of .github/workflows/ui-checks.yml, before a push instead of after it. Writes the generated lists
# again first, and stops if they changed, so they get committed. Run it once in a clone and it runs before every push.
#   scripts/before_push.sh [commit to compare the lists of exceptions with; the pushed branch if left out]
cd "$(dirname "$0")/.." || exit 1
git config core.hooksPath .githooks
against=${1:-$(git rev-parse -q --verify '@{upstream}')}
lists="docs/MAP.md docs/HELPERS.md docs/THEME_SURFACES.md"
failed=0
jobs=()
check() { { out=$("$@" 2>&1) || { echo "$out"; exit 1; }; } & jobs+=($!); } # all at once, printing only what fails

check python3 scripts/gen_map.py
check python3 scripts/gen_theme_surfaces.py
for name in hardcoded clipping shared_parts synced_settings page_tests; do check python3 "scripts/check_$name.py"; done
check env PYTHONPATH=scripts python3 -m unittest scripts.tests.test_check_{hardcoded,clipping,shared_parts,synced_settings,page_tests,baselines}
if [ -n "${against//0/}" ] && git cat-file -e "$against^{commit}" 2>/dev/null; then check python3 scripts/check_baselines.py "$against"; fi
for job in "${jobs[@]}"; do wait "$job" || failed=1; done
check python3 scripts/gen_map.py --check # the lengths of files, which writing the map doesn't check
wait $! || failed=1

# shellcheck disable=SC2086
if [ -n "$(git status --porcelain -- $lists)" ]; then
  echo "The generated lists were out of date and are now rewritten. Commit them, then push again: git add $lists"
  failed=1
fi
[ $failed = 0 ] && echo "Ready to push."
exit $failed
