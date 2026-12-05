# k6 API load test

- Date: 2026-12-05
- Tool: k6 2.4.0 (Grafana Docker image).
- Load: 20 virtual users for 1 minute per run; 5 independent runs.
- Mix: BFS, Dijkstra, A*, and route comparison, selected evenly per VU iteration, with a 0.1 s pause after each request.
- Dataset query: station 2000 to station 7000; transfer penalty 300 seconds.
- Thresholds: overall and per endpoint p95 <= 300 ms, failed requests < 1%, at least 99% of response checks pass.

| Run | Requests | Overall p95 (ms) | Route p95 (ms) | Compare p95 (ms) | Failed | Checks | Result |
|---:|---:|---:|---:|---:|---:|---:|:---|
| 1 | 11242 | 9.60 | 8.10 | 11.96 | 0.00% | 100.00% | PASS |
| 2 | 11298 | 8.83 | 7.25 | 11.60 | 0.00% | 100.00% | PASS |
| 3 | 11280 | 9.46 | 8.08 | 12.25 | 0.00% | 100.00% | PASS |
| 4 | 11326 | 8.03 | 6.79 | 9.86 | 0.00% | 100.00% | PASS |
| 5 | 11329 | 8.45 | 7.15 | 10.35 | 0.00% | 100.00% | PASS |

Mean per-run p95: 8.88 ms. Mean requests per run: 11,295.

Result: PASS. All five runs met the 300 ms p95 target and the configured request failure and response check thresholds.

Reproduce: powershell -ExecutionPolicy Bypass -File loadtest/run.ps1 (Docker Desktop must be running).
