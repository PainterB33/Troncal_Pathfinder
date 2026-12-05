param(
    [string] $ApiBaseUrl = "http://host.docker.internal:8080",
    [string] $K6Image = "grafana/k6:2.4.0"
)

$ErrorActionPreference = "Stop"
if (Test-Path variable:PSNativeCommandUseErrorActionPreference) {
    $PSNativeCommandUseErrorActionPreference = $false
}
$repoRoot = (Resolve-Path (Join-Path $PSScriptRoot "..")).Path
$reportPath = Join-Path $repoRoot "docs/results/load.md"
$runToken = [Guid]::NewGuid().ToString("N")
$summaryDirectory = Join-Path ([IO.Path]::GetTempPath()) "pathfinder-k6-$runToken"
New-Item -ItemType Directory -Path $summaryDirectory | Out-Null

$runs = [System.Collections.Generic.List[object]]::new()
for ($runNumber = 1; $runNumber -le 5; $runNumber++) {
    Write-Host "k6 run $runNumber/5 (20 VUs, 1 minute)"
    $summaryFile = "run-$runNumber.json"
    $summaryPath = Join-Path $summaryDirectory $summaryFile
    $logPath = Join-Path $summaryDirectory "run-$runNumber.log"

    $previousErrorPreference = $ErrorActionPreference
    try {
        $ErrorActionPreference = "Continue"
        & docker run --rm `
            --mount "type=bind,source=$PSScriptRoot,target=/scripts" `
            --mount "type=bind,source=$summaryDirectory,target=/summaries" `
            $K6Image run `
            "--summary-export=/summaries/$summaryFile" `
            -e "API_BASE_URL=$ApiBaseUrl" `
            /scripts/routes.js *> $logPath
        $exitCode = $LASTEXITCODE
    } finally {
        $ErrorActionPreference = $previousErrorPreference
    }

    if (-not (Test-Path -LiteralPath $summaryPath)) {
        $runs.Add([pscustomobject]@{
            Number = $runNumber
            Requests = 0
            P95 = [double]::NaN
            RouteP95 = [double]::NaN
            CompareP95 = [double]::NaN
            FailedRate = [double]::NaN
            ChecksRate = [double]::NaN
            Status = "FAILED (no k6 summary; exit $exitCode)"
        })
        Get-Content -LiteralPath $logPath -Tail 30 | Write-Host
        continue
    }

    $summary = Get-Content -LiteralPath $summaryPath -Raw | ConvertFrom-Json
    $metric = $summary.metrics
    $routeDuration = $metric.PSObject.Properties["http_req_duration{endpoint:route}"].Value
    $compareDuration = $metric.PSObject.Properties["http_req_duration{endpoint:compare}"].Value
    $requests = [int] $metric.http_reqs.count
    $p95 = [double] $metric.http_req_duration.'p(95)'
    $routeP95 = [double] $routeDuration.'p(95)'
    $compareP95 = [double] $compareDuration.'p(95)'
    $failedRate = [double] $metric.http_req_failed.value
    $checksRate = [double] $metric.checks.value
    $passed = $exitCode -eq 0 -and $p95 -le 300 -and $routeP95 -le 300 `
        -and $compareP95 -le 300 -and $failedRate -lt 0.01 -and $checksRate -gt 0.99

    $runs.Add([pscustomobject]@{
        Number = $runNumber
        Requests = $requests
        P95 = $p95
        RouteP95 = $routeP95
        CompareP95 = $compareP95
        FailedRate = $failedRate
        ChecksRate = $checksRate
        Status = if ($passed) { "PASS" } else { "FAIL (k6 exit $exitCode)" }
    })
    Write-Host ("Run {0}: {1}, p95={2:N2} ms, requests={3:N0}" -f `
        $runNumber, $runs[$runs.Count - 1].Status, $p95, $requests)
}

$validRuns = @($runs | Where-Object { -not [double]::IsNaN($_.P95) })
$allPassed = $runs.Count -eq 5 -and $validRuns.Count -eq 5 `
    -and @($runs | Where-Object Status -ne "PASS").Count -eq 0
$meanP95 = if ($validRuns.Count -gt 0) {
    ($validRuns | Measure-Object -Property P95 -Average).Average
} else { [double]::NaN }
$meanRequests = if ($validRuns.Count -gt 0) {
    ($validRuns | Measure-Object -Property Requests -Average).Average
} else { [double]::NaN }

$lines = @(
    "# k6 API load test",
    "",
    "- Date: $(Get-Date -Format 'yyyy-MM-dd')",
    "- Tool: k6 2.4.0 (Grafana Docker image).",
    "- Load: 20 virtual users for 1 minute per run; 5 independent runs.",
    "- Mix: BFS, Dijkstra, A*, and route comparison, selected evenly per VU iteration, with a 0.1 s pause after each request.",
    "- Dataset query: station 2000 to station 7000; transfer penalty 300 seconds.",
    "- Thresholds: overall and per endpoint p95 <= 300 ms, failed requests < 1%, at least 99% of response checks pass.",
    "",
    "| Run | Requests | Overall p95 (ms) | Route p95 (ms) | Compare p95 (ms) | Failed | Checks | Result |",
    "|---:|---:|---:|---:|---:|---:|---:|:---|"
)
foreach ($run in $runs) {
    $lines += "| $($run.Number) | $($run.Requests) | $($run.P95.ToString('N2')) | " +
        "$($run.RouteP95.ToString('N2')) | $($run.CompareP95.ToString('N2')) | " +
        "$($run.FailedRate.ToString('P2')) | $($run.ChecksRate.ToString('P2')) | $($run.Status) |"
}
$lines += ""
$lines += "Mean per-run p95: $($meanP95.ToString('N2')) ms. Mean requests per run: $($meanRequests.ToString('N0'))."
$lines += ""
$lines += if ($allPassed) {
    "Result: PASS. All five runs met the 300 ms p95 target and the configured request failure and response check thresholds."
} else {
    "Result: FAIL. At least one run did not meet a configured threshold; see the per-run results above."
}
$lines += ""
$lines += "Reproduce: powershell -ExecutionPolicy Bypass -File loadtest/run.ps1 (Docker Desktop must be running)."
Set-Content -LiteralPath $reportPath -Value $lines -Encoding utf8
Write-Host "Wrote $reportPath"

if (-not $allPassed) { exit 1 }
