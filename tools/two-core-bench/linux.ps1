<#
The two-core bench on Linux, in Docker. Uses the image and the two volumes of tools\linux-bench, so run that
once first. Results go to build\two-core-linux\<Name>.

    tools\two-core-bench\linux.ps1 -Name off  -Scenario idle:400:21:4 -Set networkThreadPerPlayer=off
    tools\two-core-bench\linux.ps1 -Name auto -Scenario idle:400:21:4

-Limit is the seconds before the container is stopped, finished or not.
#>
param(
   [string]$Name = "run",
   [string]$Scenario = "chunks:6:21:2",
   [string]$Set = "",
   [int]$Limit = 540
)

$ErrorActionPreference = "Stop"
$project = (Resolve-Path (Join-Path $PSScriptRoot "..\..")).Path
$out = Join-Path $project "build\two-core-linux"
New-Item -ItemType Directory -Force $out | Out-Null

$container = "pulsenet-two-core"
$dockerArgs = @("run", "--rm", "--name", $container, "--stop-timeout", "5",
   "-v", "${project}:/src:ro", "-v", "${out}:/out",
   "-v", "pulsenet-gradle:/root/.gradle", "-v", "pulsenet-work:/work",
   "--entrypoint", "timeout", "pulsenet-bench",
   "-k", "10", "$Limit", "bash", "/src/tools/two-core-bench/linux.sh", $Name, $Scenario)
if ($Set) { $dockerArgs += $Set }
& docker @dockerArgs
exit $LASTEXITCODE
