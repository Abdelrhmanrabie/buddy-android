#!/usr/bin/env bash
# An agent's accounts, several to one CLI (Accounts in the app): the folder a run of one is given and the variable that
# moves that CLI's own files (buddy-run's acctenv, one table for a sign-in and a run), the name checked before it
# becomes a path, and a login an agent refreshed during a run going back to that account's own folder rather than into
# the agent's. Offline, in a folder that stands for Buddy's Linux. Run by run.sh.
set -u
cd "$(dirname "$0")" || exit 2
T=$(mktemp -d) || exit 2
trap 'rm -rf "${T:?}"' EXIT
n=0 failed=0
check() { # check <case> <got> <want>
  n=$((n + 1))
  if [ "$2" = "$3" ]; then echo "ok   account $1"
  else echo "FAIL account $1: got '$2', expected '$3'"; failed=$((failed + 1)); fi
}
# what a run of <agent> for account a1 is given: the variable line alone (its first line is the folder itself)
env_of() { HOME=$T bash ../buddy-run - acctenv "$1" a1 2>/dev/null | tail -n +2 | paste -sd' ' -; }
dir_of() { HOME=$T bash ../buddy-run - acctenv "$1" a1 2>/dev/null | head -n 1; }

check claude "$(env_of claude)" "CLAUDE_CONFIG_DIR=$T/.buddy/accounts/claude/a1"
check codex "$(env_of codex)" "CODEX_HOME=$T/.buddy/accounts/codex/a1"
check opencode "$(env_of opencode)" "XDG_CONFIG_HOME=$T/.buddy/accounts/opencode/a1/config XDG_DATA_HOME=$T/.buddy/accounts/opencode/a1/data"
check agy "$(env_of agy)" "HOME=$T/.buddy/accounts/agy/a1"
check grok "$(env_of grok)" "GROK_HOME=$T/.buddy/accounts/grok/a1"
check copilot "$(env_of copilot)" "COPILOT_HOME=$T/.buddy/accounts/copilot/a1"
check pi "$(env_of pi)" "PI_CODING_AGENT_DIR=$T/.buddy/accounts/pi/a1"
check vibe "$(env_of vibe)" "VIBE_HOME=$T/.buddy/accounts/vibe/a1"
check muse "$(env_of muse)" "XDG_CONFIG_HOME=$T/.buddy/accounts/muse/a1"
check hermes "$(env_of hermes)" "HERMES_HOME=$T/.buddy/accounts/hermes/a1"
check folder "$(dir_of claude)" "$T/.buddy/accounts/claude/a1"

# A name that would be a path somewhere else, or a command line's second word, is refused before anything is created
for bad in 'a1;rm' '../a1' 'a 1' 'A1' ''; do
  out=$(HOME=$T bash ../buddy-run - acctenv claude "$bad" 2>&1); code=$?
  check "bad-name-${bad:-empty}" "$code $out" "2 bad account"
done
[ -d "$T/.buddy/accounts/claude/../a1" ] && { echo "FAIL account bad-name made a folder"; failed=$((failed + 1)); }

# An agent Buddy doesn't know gets no variable, and that is what the app reads as "cannot say" (it then stops the sign-in
# rather than writing the new login into the agent's own folder)
check unknown "$(env_of nosuchagent)" ""

# keep_login: a login the agent refreshed during the run is a plain file where a link was; it goes back to the folder it
# belongs to, which for an account is that account's own (never the agent's), and only when it is newer
eval "$(sed -n '/^keep_login() {/,/^}/p' ../buddy-run)"
mkdir -p "$T/acct" "$T/run" "$T/agent"
printf 'refreshed' > "$T/run/auth.json"; printf 'old' > "$T/acct/auth.json"
touch -d '10 minutes ago' "$T/acct/auth.json"
keep_login "$T/run/auth.json" "$T/acct/auth.json"
check keep-login-account "$(cat "$T/acct/auth.json") $(ls "$T/run")" "refreshed "
check keep-login-agent-untouched "$(ls "$T/agent")" ""
printf 'newer' > "$T/acct/auth.json"; printf 'stale' > "$T/run/auth.json"
touch -d '10 minutes ago' "$T/run/auth.json"
keep_login "$T/run/auth.json" "$T/acct/auth.json"
check keep-login-newer-wins "$(cat "$T/acct/auth.json") $(ls "$T/run")" "newer "

# A chat's own account is remembered by the run: the same folder is asked for by the next message of the chat, and a
# chat that has none is given the agent's own (the first account), which is where every run went before accounts existed
mkdir -p "$T/.local/bin"
# a stand-in for each CLI that writes down the variable it was given, then ends
for a in claude codex opencode copilot; do
  printf '#!%s\necho "[%s][${CLAUDE_CONFIG_DIR:-}${CODEX_HOME:-}${XDG_CONFIG_HOME:-}${COPILOT_HOME:-}]" >> "%s/seen"\n' \
    "$(command -v bash)" "$a" "$T" > "$T/.local/bin/$a"
  chmod +x "$T/.local/bin/$a"
done
run_once() { # run_once <chat> <agent> [account]: what that agent was given, in one line
  : > "$T/seen"
  HOME=$T BUDDY_TEST_EVENTS="$T/events" bash ../buddy-run test ask "$1" "$2" 0 hi "" "" "" "" "" "" "" "${3:-}" >/dev/null 2>&1
  cat "$T/seen" 2>/dev/null
}
check run-claude "$(run_once acc1 claude a1)" "[claude][$T/.buddy/accounts/claude/a1]"
check run-codex "$(run_once acc2 codex a1)" "[codex][$T/.buddy/accounts/codex/a1]"
check run-opencode "$(run_once acc3 opencode a1)" "[opencode][$T/.buddy/accounts/opencode/a1/config]"
check run-copilot "$(run_once acc4 copilot a1)" "[copilot][$T/.buddy/accounts/copilot/a1]"
# a chat with no account is given none: the agent's own folder, which is where every run went before accounts existed
check run-no-account "$(run_once acc5 claude)" "[claude][]"

# An agent Buddy keeps in a folder per run links that folder from the account's, and a login it refreshed goes back
# there: the run's own folder is never the place a login is kept
mkdir -p "$T/.buddy/accounts/grok/a1" && printf 'token' > "$T/.buddy/accounts/grok/a1/auth.json"
cat > "$T/.local/bin/grok" <<EOF
#!$(command -v bash)
echo '{"type":"text","text":"ok"}'
EOF
chmod +x "$T/.local/bin/grok"
HOME=$T BUDDY_TEST_EVENTS="$T/events" bash ../buddy-run test ask acc6 grok 0 hi "" "" "" "" "" "" "" a1 >/dev/null 2>&1
link=$(readlink "$T/.buddy/sessions/acc6/grok-home/auth.json" 2>/dev/null)
check run-grok-links-account "$link" "$T/.buddy/accounts/grok/a1/auth.json"
printf 'refreshed' > "$T/.buddy/sessions/acc6/grok-home/auth.json.tmp" && mv -f "$T/.buddy/sessions/acc6/grok-home/auth.json.tmp" "$T/.buddy/sessions/acc6/grok-home/auth.json"
eval "$(sed -n '/^keep_login() {/,/^}/p' ../buddy-run)"
keep_login "$T/.buddy/sessions/acc6/grok-home/auth.json" "$T/.buddy/accounts/grok/a1/auth.json"
check run-grok-login-back "$(cat "$T/.buddy/accounts/grok/a1/auth.json")" "refreshed"

# Which of them the app is told are signed in: the helper reads each account's own folder, with the email that folder
# holds where the CLI keeps one, so the list can name an account without opening it. One that isn't signed in is absent.
# (a folder of its own, so the accounts the runs above made are not in it)
P=$T/pinghome
mkdir -p "$P/.buddy/accounts/claude/a1" "$P/.buddy/accounts/claude/a2" "$P/.buddy/accounts/codex/a1" "$P/.buddy/accounts/grok/a1"
printf '{}' > "$P/.buddy/accounts/claude/a1/.credentials.json"
printf '{"oauthAccount":{"emailAddress":"work@example.com"}}' > "$P/.buddy/accounts/claude/a1/.claude.json"
printf '{}' > "$P/.buddy/accounts/claude/a2/.credentials.json"
printf '{"oauthAccount":{"emailAddress":"home@example.com"}}' > "$P/.buddy/accounts/claude/a2/.claude.json"
printf '{}' > "$P/.buddy/accounts/codex/a1/auth.json"
timeout 60 env HOME=$P BUDDY_TEST_EVENTS="$P/ping" bash ../buddy-run - ping >/dev/null 2>&1
check ping-accounts "$(jq -c '.accounts | sort' "$P/ping" 2>/dev/null)" \
  '[["claude","a1","work@example.com"],["claude","a2","home@example.com"],["codex","a1",""]]'

echo "$n account checks, $failed failed"
[ "$failed" -eq 0 ]
