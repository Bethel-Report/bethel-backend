import http from 'k6/http';
import { check, fail, sleep } from 'k6';
import { Rate } from 'k6/metrics';
import { profiles } from '../../tests/k6/config/profiles.js';
const profile = __ENV.BETHEL_PROFILE;
const clientErrors = new Rate('bethel_http_4xx');
const serverErrors = new Rate('bethel_http_5xx');

const baseUrl = (__ENV.BETHEL_BASE_URL || '').replace(/\/+$/, '');
const phase = __ENV.BETHEL_PHASE || 'public';
const paths = (__ENV.BETHEL_PATHS || '').split(',').map((path) => path.trim()).filter(Boolean);
const token = __ENV.BETHEL_JWT;
const vus = Number(__ENV.BETHEL_VUS || '2');
const duration = __ENV.BETHEL_DURATION || '15s';
if (profile && !Object.hasOwn(profiles, profile)) {
  throw new Error('BETHEL_PROFILE must be smoke, load, stress or spike.');
}

if (!/^https?:\/\/[^/?#\s]+(?:\/[^?#\s]*)?$/.test(baseUrl)) {
  throw new Error('Set BETHEL_BASE_URL to the authorized Bethel Report environment.');
}
if (!['public', 'authenticated'].includes(phase) || paths.length === 0 ||
    paths.some((path) => !path.startsWith('/') || path.startsWith('//'))) {
  throw new Error('Set BETHEL_PHASE and BETHEL_PATHS explicitly for the intended routes.');
}
if (phase === 'authenticated' && !token) {
  throw new Error('Set BETHEL_JWT to a valid Keycloak token for the intended user.');
}

export const options = {
  ...(profile ? profiles[profile] : { vus, duration }),
  summaryTrendStats: ['avg', 'p(90)', 'p(95)', 'p(99)', 'max'],
  thresholds: {
    checks: ['rate==1'],
    http_req_failed: ['rate==0'],
  },
};

function request(path) {
  const headers = phase === 'authenticated' ? { Authorization: 'Bearer ' + token } : {};
  return http.get(baseUrl + path, { headers, redirects: 0, tags: { route: path, phase } });
}

function successful(response) {
  return response.status >= 200 && response.status < 300;
}

export function setup() {
  for (const path of paths) {
    const response = request(path);
    if (!successful(response)) {
      fail(phase + ' preflight failed for ' + path + ' with HTTP ' + response.status);
    }
  }
}

export default function () {
  const path = paths[(__VU + __ITER - 1) % paths.length];
  const response = request(path);
  clientErrors.add(response.status >= 400 && response.status < 500, { route: path });
  serverErrors.add(response.status >= 500, { route: path });
  check(response, { 'response is 2xx': successful }, { route: path });
  sleep(1);
}
