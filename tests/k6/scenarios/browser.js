import { check } from 'k6';
import { browser } from 'k6/browser';
import { Trend } from 'k6/metrics';

const origin = (__ENV.BETHEL_BASE_URL || '').replace(/\/+$/, '');
const username = __ENV.BETHEL_BROWSER_USER;
const password = __ENV.BETHEL_BROWSER_PASSWORD;
const readyTime = new Trend('bethel_notifications_ready', true);

if (!/^https?:\/\/(localhost|127\.0\.0\.1|\[::1\])(?::\d+)?$/.test(origin) ||
    !username || !password) {
  throw new Error('Configure a URL local e as credenciais descartáveis do navegador.');
}

export const options = {
  scenarios: {
    browser: {
      executor: 'shared-iterations',
      vus: 1,
      iterations: 1,
      maxDuration: '60s',
      options: { browser: { type: 'chromium' } },
    },
  },
  thresholds: { checks: ['rate==1'] },
  summaryTrendStats: ['avg', 'p(90)', 'p(95)', 'p(99)', 'max'],
  systemTags: ['status', 'method', 'scenario', 'check'],
};

export default async function () {
  const page = await browser.newPage();
  let ready = false;
  try {
    await page.goto(origin + '/login');
    await page.locator('xpath=//button[normalize-space(.)="Entrar"]').click();
    await page.locator('#username').fill(username);
    await page.locator('#password').fill(password);
    await page.locator('#kc-login').click();
    await page.waitForSelector('a[href="/notificacoes"]', { state: 'visible', timeout: 25000 });

    const start = Date.now();
    await page.click('a[href="/notificacoes"]');
    const panel = 'section[aria-labelledby="notifications-title"]';
    await page.waitForSelector(panel, { state: 'visible' });
    await page.waitForSelector(panel + ' [role="status"]', { state: 'hidden' });
    ready = !(await page.isVisible(panel + ' [role="alert"]'));
    if (ready) readyTime.add(Date.now() - start);
  } finally {
    check(ready, { 'notificações carregadas no navegador': (value) => value });
    await page.close();
  }
}
