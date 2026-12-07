import http from 'k6/http';
import { check, fail, sleep } from 'k6';
import { Rate } from 'k6/metrics';
import { profiles } from '../../tests/k6/config/profiles.js';
import { publicationWrites } from '../../tests/k6/scenarios/publication-write.js';
const profile = __ENV.BETHEL_PROFILE;
const clientErrors = new Rate('bethel_http_4xx');
const serverErrors = new Rate('bethel_http_5xx');

const baseUrl = (__ENV.BETHEL_BASE_URL || '').replace(/\/+$/, '');
const phase = __ENV.BETHEL_PHASE || 'public';
const paths = (__ENV.BETHEL_PATHS || '').split(',').map((path) => path.trim()).filter(Boolean);
const token = __ENV.BETHEL_JWT;
const mixed = phase === 'publication-mixed';
const vus = Number(__ENV.BETHEL_VUS || '2');
const duration = __ENV.BETHEL_DURATION || '15s';
if (profile && !Object.hasOwn(profiles, profile)) {
  throw new Error('BETHEL_PROFILE must be smoke, load, stress or spike.');
}

if (!/^https?:\/\/[^/?#\s]+(?:\/[^?#\s]*)?$/.test(baseUrl)) {
  throw new Error('Set BETHEL_BASE_URL to the authorized Bethel Report environment.');
}
if (!['public', 'authenticated', 'publication-mixed'].includes(phase) || paths.length === 0 ||
    paths.some((path) => !path.startsWith('/') || path.startsWith('//'))) {
  throw new Error('Set BETHEL_PHASE and BETHEL_PATHS explicitly for the intended routes.');
}
if (phase !== 'public' && !token) {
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

function request(method, path, body = null, route = path, operation = 'read') {
  const headers = phase === 'public' ? {} : { Authorization: 'Bearer ' + token };
  if (body !== null) headers['Content-Type'] = 'application/json';
  return http.request(method, baseUrl + path, body === null ? null : JSON.stringify(body), {
    headers, redirects: 0, tags: { name: route, route, phase, operation },
  });
}

function successful(response) {
  return response.status >= 200 && response.status < 300;
}

export function setup() {
  writes?.setup();
  for (const path of paths) {
    const response = request('GET', path);
    if (!successful(response)) {
      fail(phase + ' preflight failed for ' + path + ' with HTTP ' + response.status);
    }
  }
}

function verify(response, route, operation, label, expected) {
  const tags = { route, operation };
  clientErrors.add(response.status >= 400 && response.status < 500, tags);
  serverErrors.add(response.status >= 500, tags);
  return check(response, { [label]: () => expected }, tags);
}

const writes = mixed ? publicationWrites(baseUrl, token, request, verify) : null;

export function teardown() {
  writes?.teardown();
}

export default function () {
  const path = paths[(__VU + __ITER - 1) % paths.length];
  const response = request('GET', path);
  verify(response, path, 'read', 'response is 2xx', successful(response));
  if (mixed && (__VU + __ITER) % 5 === 0) writes.iterate();
  sleep(1);
}
