#!/bin/bash
# The Linux half of the two-core bench. Runs inside the pulsenet-bench container (see linux.ps1): /src is the
# project, read only, and /out is where the results go.
#
#   linux.sh <name> <scenario:amount:players:runs> [name=value,name=value]
#
# The server is started with "taskset -c 0,2", so it and everything it starts have two processors and Java counts
# two. The bots run in a process of their own with the rest of the machine. Every step has a time limit.
set -uo pipefail

name="$1"
scenario="$2"
settings="${3:-}"
players="$(echo "$scenario" | cut -d: -f3)"

mkdir -p /work/pulse-fabric "/out/$name"
rsync -a --delete --exclude build --exclude .gradle --exclude run --exclude .git --exclude .idea /src/ /work/pulse-fabric/
cd /work/pulse-fabric || exit 1
sed -i 's/\r$//' gradlew
chmod +x gradlew

timeout -k 15 400 ./gradlew --no-daemon --console=plain writeBotArgs > "/out/$name/build.log" 2>&1 || { echo "the build failed"; tail -20 "/out/$name/build.log"; exit 1; }

rm -rf build/run/benchServer/pulsenet-probe
arguments=(runBenchServer "-PbenchServer=$scenario")
if [ -n "$settings" ]; then arguments+=("-PbenchServerSet=$settings"); fi
taskset -c 0,2 timeout -k 15 420 ./gradlew --no-daemon --console=plain "${arguments[@]}" > "/out/$name/server.log" 2>&1 &
server=$!

waited=0
until grep -q "PULSENET-BENCH-SERVER ready" "/out/$name/server.log" 2>/dev/null; do
    if ! kill -0 "$server" 2>/dev/null; then echo "the server stopped before it was ready"; tail -20 "/out/$name/server.log"; exit 1; fi
    if [ "$waited" -ge 300 ]; then echo "the server was not ready in time"; kill "$server"; exit 1; fi
    sleep 1
    waited=$((waited + 1))
done

(cd build && timeout -k 10 330 java @bots.args 127.0.0.1 25565 "$players" 320 > "/out/$name/bots.log" 2>&1)
grep "PULSENET-BOTS" "/out/$name/bots.log"
wait "$server"
grep -h "network threads for\|Netty .* IO" "/out/$name/server.log" | head -3
cp build/run/benchServer/pulsenet-probe/bench-*.csv "/out/$name/" 2>/dev/null
ls "/out/$name" | grep -c "bench-.*csv"
