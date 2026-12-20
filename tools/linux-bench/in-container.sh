#!/bin/bash
# Runs inside the container. /src is the project (read only), /out is where results go.
# Arguments are passed to "gradlew runClientGameTest". Set STRACE=1 to log the game's socket and eventfd writes,
# and TIME_LIMIT to change how many seconds the run may take (2400 unless told otherwise).
set -euo pipefail

mkdir -p /work/pulse-fabric /out
rsync -a --delete --exclude build --exclude .gradle --exclude run --exclude .git --exclude .idea /src/ /work/pulse-fabric/
cd /work/pulse-fabric
sed -i 's/\r$//' gradlew
chmod +x gradlew

mkdir -p "$XDG_RUNTIME_DIR" && chmod 700 "$XDG_RUNTIME_DIR"
# A client that cannot open its window waits for ever, so nothing here runs without a limit. TIME_LIMIT is in seconds
run=(timeout -k 15 "${TIME_LIMIT:-2400}" xvfb-run -a -s "-screen 0 854x480x24" ./gradlew --no-daemon --console=plain runClientGameTest "$@")
if [ "${STRACE:-0}" = "1" ]; then
    # Only writes to a TCP socket (strace labels them TCP or TCPv6) or an eventfd are kept: the first are the server's and client's sends,
    # the second are Netty waking an event loop. -yy names what each file descriptor is.
    strace -f -yy -ttt --seccomp-bpf -e trace=write,writev,sendto,sendmsg \
        -o "|grep -E 'TCP|eventfd' > /out/strace.txt" "${run[@]}" || status=$?
else
    "${run[@]}" || status=$?
fi

if [ -d build/bench ]; then cp -r build/bench/. /out/; fi
if [ -d build/jfr-check ]; then cp -r build/jfr-check/. /out/; fi
exit "${status:-0}"
