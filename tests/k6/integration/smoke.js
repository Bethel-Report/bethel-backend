import http from 'k6/http';
import encoding from 'k6/encoding';
import { check, fail, sleep } from 'k6';
import { Trend } from 'k6/metrics';

const origin = (__ENV.BETHEL_BASE_URL || '').replace(/\/+$/, '');
const token = __ENV.BETHEL_JWT;
const bethel = Number(__ENV.BETHEL_FIXTURE_BETHEL);
const run = __ENV.BETHEL_FIXTURE_RUN;
const flow = __ENV.BETHEL_INTEGRATION_FLOW || 'full';
const completeTime = new Trend('bethel_report_completion', true);
const png = encoding.b64decode(
  'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+aOioAAAAASUVORK5CYII='
);
const publications = '/api/publications';
const reports = '/api/bethels/' + bethel + '/report-generations';
const reportRoute = '/api/bethels/{bethelId}/report-generations';

if (!/^https?:\/\/(localhost|127\.0\.0\.1|\[::1\])(?::\d+)?$/.test(origin) ||
    !token || !Number.isSafeInteger(bethel) || bethel < 1 || !/^[a-f0-9]{32}$/.test(run || '') ||
    !['full', 'attachments', 'report'].includes(flow)) {
  throw new Error('Use URL local, JWT e o ID de um Bethel sintético isolado.');
}

export const options = {
  scenarios: {
    integration: { executor: 'shared-iterations', vus: 1, iterations: 1, maxDuration: '150s' },
  },
  summaryTrendStats: ['avg', 'p(90)', 'p(95)', 'p(99)', 'max'],
  thresholds: { checks: ['rate==1'], http_req_failed: ['rate==0'] },
};

function call(method, path, name, body = null, responseType = 'text') {
  const headers = { Authorization: 'Bearer ' + token };
  if (typeof body === 'string') headers['Content-Type'] = 'application/json';
  return http.request(method, origin + path, body, {
    headers, responseType, redirects: 0, timeout: '45s', tags: { name, route: name },
  });
}

function requireCheck(response, label, condition) {
  if (!check(response, { [label]: () => condition })) {
    fail(label + ' failed (HTTP ' + response.status + ')');
  }
}

function idFrom(response, label) {
  const id = response.status === 201 ? response.json('id') : null;
  requireCheck(response, label, Number.isSafeInteger(id) && id > 0);
  return id;
}

function attachments() {
  const members = call('GET', '/api/users?bethelId=' + bethel + '&size=1', '/api/users');
  requireCheck(members, 'fixture Bethel has no members',
    members.status === 200 && members.json('totalElements') === 0);
  const pub = call('POST', publications, publications, JSON.stringify({
    title: 'K6 integration ' + run,
    content: 'Anexo sintético para a validação local.',
    type: 'GUIDANCE', audience: 'BETHELS', bethelId: bethel, targetBethelIds: [bethel],
  }));
  const pubId = idFrom(pub, 'publication created');
  const collection = publications + '/' + pubId + '/attachments';
  const attachmentRoute = publications + '/{id}/attachments';
  try {
    const upload = call('POST', collection, attachmentRoute, {
      file: http.file(png, 'k6-fixture.png', 'image/png'),
    });
    const id = idFrom(upload, 'attachment uploaded');
    const file = call('GET', collection + '/' + id + '?management=true', attachmentRoute + '/{attachmentId}', null, 'binary');
    const actual = new Uint8Array(file.body);
    const expected = new Uint8Array(png);
    requireCheck(file, 'attachment downloaded with identical bytes',
      file.status === 200 && actual.length === expected.length &&
      expected.every((byte, index) => byte === actual[index]));
  } finally {
    const deleted = call('DELETE', publications + '/' + pubId, publications + '/{id}');
    requireCheck(deleted, 'fixture publication deleted', deleted.status === 204);
  }
}

function generation() {
  const started = Date.now();
  const created = call('POST', reports, reportRoute, JSON.stringify({
    type: 'FINANCEIRO', format: 'PDF', periodStart: '2026-01-01', periodEnd: '2026-01-31',
  }));
  const id = idFrom(created, 'report request accepted');
  const item = reports + '/' + id;
  while (Date.now() - started < 90000) {
    const status = call('GET', item, reportRoute + '/{id}');
    requireCheck(status, 'report status available', status.status === 200);
    const state = status.json('status');
    if (state === 'COMPLETED') {
      completeTime.add(Date.now() - started);
      const file = call('GET', item + '/download', reportRoute + '/{id}/download', null, 'binary');
      const header = Array.from(new Uint8Array(file.body).subarray(0, 5));
      requireCheck(file, 'generated PDF downloaded',
        file.status === 200 && String.fromCharCode(...header) === '%PDF-');
      return;
    }
    requireCheck(status, 'report still progressing', state === 'PENDING' || state === 'PROCESSING');
    sleep(1);
  }
  requireCheck(created, 'report completed in 90 seconds', false);
}

export default function () {
  if (flow !== 'report') attachments();
  if (flow !== 'attachments') generation();
}
