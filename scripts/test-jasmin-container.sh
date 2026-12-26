#!/usr/bin/env bash
# Runs Sinyal's own connection test and Jasmin adapter against a real Jasmin 0.11.0 in throwaway Docker containers.
# No SMS can leave: this Jasmin has one connector, which points at a closed port of its own container and is never started,
# so a message ends in its queue and is deleted with the container. User, password and number are invented. The ports are
# open to this computer only. The images (about 600 MB) stay in Docker's cache.
#   ./scripts/test-jasmin-container.sh        after ./scripts/verify.sh, or any build with -Pmaintained; about a minute
set -euo pipefail
[ "$(uname -s)" = Linux ] || { echo "This test is written for Docker on Linux only." >&2; exit 2; }
here="$(cd "$(dirname "$0")" && pwd)"
# shellcheck source=lane.sh
. "$here/lane.sh"
lane_setup
lane_check_jar fresh
docker info >/dev/null 2>&1 || { echo "Docker is not available: BLOCKED" >&2; exit 3; }
jasmin='jookies/jasmin:0.11.0@sha256:3f049692d22fd66ab08a55073f79db96fe442473ede9615e8ac085ac505a1064'
rabbit='rabbitmq:3.13-alpine@sha256:d7af1c87c5f1eda13fcfca06db452bf3aeab6619fc3358b68535c0c02c4e52bc'
redis='redis:7@sha256:49061c0de5717822cf6702ef3197f6817f26b98d46765c308c1e23e6b261997b'
for image in "$jasmin" "$rabbit" "$redis"; do docker image inspect "$image" >/dev/null 2>&1 || docker pull -q "$image"; done
name="sinyal-jasmin-test-$$"
work="$(mktemp -d "${TMPDIR:-/tmp}/sinyal-jasmin.XXXXXX")"
trap 'docker rm -fv "$name" "$name-mq" "$name-redis" >/dev/null 2>&1 || true; docker network rm "$name" >/dev/null 2>&1 || true; rm -r -- "$work"' EXIT
give_up() { echo "FAIL: $1 did not start" >&2; docker logs --tail 20 "$2" >&2 || true; exit 1; }
wait_for() { # seconds, command...
  local end=$((SECONDS + $1)); shift
  until "$@" >/dev/null 2>&1; do [ "$SECONDS" -lt "$end" ] || return 1; sleep 0.5; done
}
docker network create "$name" >/dev/null
docker run -d --name "$name-redis" --network "$name" "$redis" >/dev/null
docker run -d --name "$name-mq" --network "$name" "$rabbit" >/dev/null
# From the log and not with a command inside: one that runs while RabbitMQ boots can spoil its cookie file.
mq_up() { docker logs "$name-mq" 2>&1 | grep -q 'Server startup complete'; }
wait_for 90 mq_up || give_up RabbitMQ "$name-mq"
docker run -d --name "$name" --network "$name" -e "REDIS_CLIENT_HOST=$name-redis" -e "AMQP_BROKER_HOST=$name-mq" \
  -p 127.0.0.1::1401 -p 127.0.0.1::8080 "$jasmin" >/dev/null
port() { docker port "$name" "$1" | sed -n 's/^127\.0\.0\.1://p' | head -1; }
http="$(port 1401)"; rest="$(port 8080)"
wait_for 60 curl -fsS -m 2 "http://127.0.0.1:$http/ping" || give_up Jasmin "$name"
docker exec -d "$name" sh -c 'cd /etc/jasmin && REST_API_CONFIG=/dev/null twistd -n --pidfile=/tmp/rest.pid web --listen=tcp:8080 --wsgi=jasmin.protocols.rest.api'
cat > "$work/jcli.py" <<'JCLI'
import socket, sys
s = socket.create_connection(('127.0.0.1', 8990), 10)
def say(line):  # the console shows no dependable prompt, so an answer ends when nothing more comes
    if line:
        s.sendall(line.encode() + b'\r\n')
    seen = b''
    s.settimeout(10)
    try:
        while True:
            more = s.recv(4096)
            if not more:
                sys.exit('jcli closed: %r' % seen[-200:])
            seen += more
            s.settimeout(0.4)
    except TimeoutError:
        return seen.decode(errors='replace')
say('')
say('jcliadmin')
if 'jcli : ' not in say('jclipwd'):
    sys.exit('jcli: not signed in')
for line in sys.argv[1].split(';'):
    out = say(line)
    if line == 'ok' and 'Successfully' not in out:
        sys.exit(out)
JCLI
jcli() { docker exec -i "$name" python - "$1" < "$work/jcli.py"; }
jcli 'group -a;gid test;ok;user -a;username invented;password notreal1;uid invented;gid test;ok'
wait_for 30 curl -fsS -m 2 "http://127.0.0.1:$rest/ping" || give_up "Jasmin's REST API" "$name"
libs="$jar:$repo/com/google/code/gson/gson/$jar_gson/gson-$jar_gson.jar"
javac -d "$work/classes" -cp "$libs" "$here/JasminProbe.java"
fail=0
java -cp "$work/classes:$libs" io.github.codeexplorer430.sinyal.provider.JasminProbe "$http" "$rest" no-route || fail=1
jcli 'smppccm -a;cid nowhere;host 127.0.0.1;port 1;ok;mtrouter -a;type DefaultRoute;connector smppc(nowhere);rate 0.0;ok'
java -cp "$work/classes:$libs" io.github.codeexplorer430.sinyal.provider.JasminProbe "$http" "$rest" queue-only || fail=1
[ "$fail" = 0 ] || { echo "FAIL: see above" >&2; exit 1; }
echo "PASS: connection test and sending against Jasmin 0.11.0; nothing could leave its queue"
