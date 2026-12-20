<#
Measures a server that has two processors, on a machine that has more.

Starts a dedicated server by itself (gradlew runBenchServer), limits that one process to two cores,
joins bots to it from a process of their own, and waits while the server plays a bench scenario
around the first bot with the others gathered round. The server stops itself when it is done, and
the probe files it wrote are copied to -Out.

    tools\two-core-bench\run.ps1 -Out build\two-core\default
    tools\two-core-bench\run.ps1 -Threads 16 -Out build\two-core\threads-16

-Scenario  scenario:amount:players:runs, as runBenchServer takes it
-Threads   network threads for Netty; 0 leaves it to Netty, which makes two per processor it is told of
-Cores     the processors the server may use, as a bit mask. 5 is the first and third, which on a
           machine with hyper-threading are two different cores; 3 would be two halves of one
-Set       PulseNet settings for this run, as name=value pairs separated by commas
-With      krypton or vmp, to have that mod on the server as well
-Limit     seconds before everything started here is stopped, finished or not
#>
param(
   [string]$Scenario = "chunks:6:21:2",
   [int]$Threads = 0,
   [int]$Cores = 5,
   [string]$Set = "",
   [string]$With = "",
   [string]$Out = "build/two-core/run",
   [int]$Limit = 420
)

$ErrorActionPreference = "Stop"
$root = (Resolve-Path (Join-Path $PSScriptRoot "..\..")).Path
Set-Location $root
$players = [int]($Scenario.Split(":")[2])
$deadline = (Get-Date).AddSeconds($Limit)
New-Item -ItemType Directory -Force $Out | Out-Null
$probe = Join-Path $root "build\run\benchServer\pulsenet-probe"
$before = @()
if (Test-Path $probe) { $before = @(Get-ChildItem $probe -Filter "bench-*.csv" | ForEach-Object { $_.Name }) }

& .\gradlew.bat writeBotArgs --console=plain | Out-Null
if ($LASTEXITCODE -ne 0) { throw "could not prepare the bots" }

$arguments = @("runBenchServer", "-PbenchServer=$Scenario", "-PbenchProcessors=2", "--console=plain")
if ($Threads -gt 0) { $arguments += "-PbenchNettyThreads=$Threads" }
if ($Set) { $arguments += "-PbenchServerSet=$Set" }
if ($With) { $arguments += "-Pwith=$With" }
$log = Join-Path $Out "server.log"
$gradle = Start-Process -FilePath (Join-Path $root "gradlew.bat") -ArgumentList $arguments -WorkingDirectory $root `
   -RedirectStandardOutput $log -RedirectStandardError (Join-Path $Out "server-errors.log") -PassThru -WindowStyle Hidden

function Get-ServerProcess {
   Get-CimInstance Win32_Process -Filter "Name='java.exe'" | Where-Object { $_.CommandLine -match "pulsenet\.bench\.server" }
}

$serverIds = @()
try {
   while (-not (Select-String -Path $log -Pattern "PULSENET-BENCH-SERVER ready" -Quiet -ErrorAction SilentlyContinue)) {
      if ($gradle.HasExited) { throw "the server stopped before it was ready; see $log" }
      if ((Get-Date) -gt $deadline) { throw "the server was not ready in time; see $log" }
      Start-Sleep -Milliseconds 500
   }
   $serverIds = @(Get-ServerProcess | ForEach-Object { $_.ProcessId })
   if ($serverIds.Count -ne 1) { throw "expected one server process, found $($serverIds.Count)" }
   (Get-Process -Id $serverIds[0]).ProcessorAffinity = $Cores
   "Server process $($serverIds[0]) limited to cores with mask $Cores"

   $remaining = [int][Math]::Max(30, ($deadline - (Get-Date)).TotalSeconds - 20)
   # Started inside build, because the bots' own log files go wherever they are started
   $bots = Start-Process -FilePath "java" -ArgumentList @("@bots.args", "127.0.0.1", "25565", "$players", "$remaining") -WorkingDirectory (Join-Path $root "build") `
      -RedirectStandardOutput (Join-Path $Out "bots.log") -RedirectStandardError (Join-Path $Out "bots-errors.log") -PassThru -WindowStyle Hidden
   while (-not $bots.HasExited) {
      if ((Get-Date) -gt $deadline) { Stop-Process -Id $bots.Id -Force; throw "the run was not over in time" }
      Start-Sleep -Milliseconds 500
   }
   Get-Content (Join-Path $Out "bots.log") | Select-String "PULSENET-BOTS"
   while (-not $gradle.HasExited -and (Get-Date) -lt $deadline) { Start-Sleep -Milliseconds 500 }
}
finally {
   # Only what was started here: the server by the id found above, and Gradle's own launcher
   foreach ($id in $serverIds) {
      if (Get-Process -Id $id -ErrorAction SilentlyContinue) { Stop-Process -Id $id -Force }
   }
   if (-not $gradle.HasExited) { Stop-Process -Id $gradle.Id -Force }
}

$written = @()
if (Test-Path $probe) { $written = @(Get-ChildItem $probe -Filter "bench-*.csv" | Where-Object { $before -notcontains $_.Name }) }
foreach ($file in $written) { Copy-Item $file.FullName $Out }
"$($written.Count) result files copied to $Out"
