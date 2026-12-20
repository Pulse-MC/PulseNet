# Runs the bench game test on Linux, in a Docker container, and puts the results in build\linux-out\<Name>.
#
#   tools\linux-bench\run.ps1 -Gradle "-Pbench -PbenchRuns=1 -PbenchProfile"
#   tools\linux-bench\run.ps1 -Gradle "-Pbench=particles,chunks -PbenchRuns=1" -Strace -Name strace
#
# The first run downloads Minecraft and builds the mod inside the container, which takes a few minutes. Later runs
# reuse two Docker volumes (pulsenet-gradle and pulsenet-work). -Strace also logs the game's socket and eventfd
# writes to strace.txt. Nothing here runs without a time limit: a client that cannot open its window never exits.
param(
    [string]$Gradle = "-Pbench -PbenchRuns=1",
    [string]$Name = "run",
    [switch]$Strace,
    [int]$TimeLimitSeconds = 2400
)

$ErrorActionPreference = "Stop"
$project = (Resolve-Path (Join-Path $PSScriptRoot "..\..")).Path
$out = Join-Path $project "build\linux-out\$Name"
New-Item -ItemType Directory -Force $out | Out-Null

docker build -q -t pulsenet-bench $PSScriptRoot | Out-Null
if ($LASTEXITCODE -ne 0) { throw "could not build the pulsenet-bench image" }

$dockerArgs = @("run", "--rm", "--name", "pulsenet-bench-run",
    "-e", "TIME_LIMIT=$TimeLimitSeconds",
    "-v", "${project}:/src:ro",
    "-v", "${out}:/out",
    "-v", "pulsenet-gradle:/root/.gradle",
    "-v", "pulsenet-work:/work")
if ($Strace) {
    # strace needs to attach to the game's threads, which Docker does not allow by default
    $dockerArgs += @("--cap-add=SYS_PTRACE", "--security-opt", "seccomp=unconfined", "-e", "STRACE=1")
}
$dockerArgs += "pulsenet-bench"
$dockerArgs += ($Gradle -split "\s+" | Where-Object { $_ })

& docker @dockerArgs
Write-Host "Results are in $out (exit code $LASTEXITCODE)"
exit $LASTEXITCODE
