import http from "k6/http";
import { check, sleep } from "k6";

const baseUrl = (__ENV.API_BASE_URL || "http://localhost:8080").replace(/\/$/, "");
const originId = Number(__ENV.ORIGIN_ID || 2000);
const destinationId = Number(__ENV.DESTINATION_ID || 7000);
const penaltySeconds = Number(__ENV.TRANSFER_PENALTY_SECONDS || 300);
const cases = ["BFS", "DIJKSTRA", "ASTAR", "COMPARE"];

export const options = {
  scenarios: {
    routes: {
      executor: "constant-vus",
      vus: 20,
      duration: "1m",
    },
  },
  thresholds: {
    http_req_duration: ["p(95)<=300"],
    http_req_failed: ["rate<0.01"],
    checks: ["rate>0.99"],
    "http_req_duration{endpoint:route}": ["p(95)<=300"],
    "http_req_duration{endpoint:compare}": ["p(95)<=300"],
  },
};

export default function () {
  const selected = cases[(__VU + __ITER - 1) % cases.length];
  const compare = selected === "COMPARE";
  const endpoint = compare ? "/api/routes/compare" : "/api/routes";
  const algorithm = compare ? null : selected;
  const payload = {
    originId,
    destinationId,
    ...(algorithm ? { algorithm } : {}),
    transferPenaltySeconds: penaltySeconds,
  };

  const response = http.post(`${baseUrl}${endpoint}`, JSON.stringify(payload), {
    headers: { "Content-Type": "application/json" },
    tags: { endpoint: compare ? "compare" : "route", algorithm: algorithm || "ALL" },
    timeout: "10s",
  });

  let body;
  try {
    body = response.json();
  } catch (_) {
    body = null;
  }

  const checks = compare
    ? {
        "HTTP 200": (res) => res.status === 200,
        "compare returns all algorithms": () => body?.results?.length === 3,
        "Dijkstra and A* costs match": () =>
          body?.results?.[1]?.totalSeconds === body?.results?.[2]?.totalSeconds,
      }
    : {
        "HTTP 200": (res) => res.status === 200,
        "route status is OK": () => body?.status === "OK",
        "algorithm matches request": () => body?.algorithm === algorithm,
      };

  check(response, checks);
  sleep(0.1);
}
