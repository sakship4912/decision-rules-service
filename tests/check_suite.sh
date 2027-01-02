#!/usr/bin/env bash
# Checks the tests themselves: puts one defect at a time into a copy of the application and expects the suite to fail.
# Usage: tests/check_suite.sh, after tests/ci.sh has built the application
set -euo pipefail
cd "$(dirname "$0")"; app=$(realpath ..)
src=service/src/main/java/com/rulesengine
defects=(
  "gt-includes-limit|$src/Operator.java|case GT -> compare(field, actual, expected) > 0|case GT -> compare(field, actual, expected) >= 0"
  "retry-ignores-data|$src/DecisionService.java|AND facts = ?::jsonb|AND (facts = ?::jsonb OR TRUE)"
  "missing-field-is-no-match|$src/Condition.java|if (actual == null) throw new InvalidFactsException(\"Missing field: \" + field);|if (actual == null) return false;"
  "duplicate-rule-names|$src/RuleCompiler.java|if (!ids.add(id)) throw new InvalidRuleException(\"Duplicate rule id: \" + id);|ids.add(id);"
  "draft-goes-live|$src/ApiController.java|return Map.of(\"version\", repository.save(name, definition));|int v = repository.save(name, definition); repository.activate(name, v); cache.refresh(); return Map.of(\"version\", v);"
  "page-hides-json-error|web/src/App.tsx|catch { throw new Error(\`The condition of \"\${rule.id}\" is not valid JSON\`) }|catch { return { ...rule, when: { field: 'amount', op: 'GT', value: 0 } } }"
)
check() {
  IFS='|' read -r name file old new <<<"$1"
  local work; work=$(mktemp -d)
  cp -r "$app" "$work/app"; cp -r ./*.xml src "$work/"
  OLD="$old" NEW="$new" perl -0pi -e 's/\Q$ENV{OLD}\E/$ENV{NEW}/ or die "text not found\n"' "$work/app/$file"
  if [[ $file == web/* ]]; then (cd "$work/app/web" && npm run build >/dev/null); fi
  (cd "$work/app/service" && mvn -B -q package -DskipTests >/dev/null 2>&1)
  docker build -q -t "rules-engine:$name" "$work/app" >/dev/null
  local result=MISSED failed
  (cd "$work" && mvn -B test -Dapp.image="rules-engine:$name" >test.log 2>&1) || true
  failed=$(grep -oE '^\[ERROR\] +(qa\.)?[a-zA-Z]+Test\.[a-zA-Z]+' "$work/test.log" | sed 's/.* //; s/^qa\.//' | sort -u | tr '\n' ' ') || true
  if [[ -n $failed ]]; then result=CAUGHT; fi
  echo "$result $name: $failed"
  docker rmi -f "rules-engine:$name" >/dev/null; rm -rf "$work"
  [[ $result == CAUGHT ]]
}
export -f check; export app src
printf '%s\0' "${defects[@]}" | xargs -0 -P "${PARALLEL:-2}" -I{} bash -c 'set -euo pipefail; check "$1"' _ {}
