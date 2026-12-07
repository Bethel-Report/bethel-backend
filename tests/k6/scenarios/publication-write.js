import { fail } from 'k6';

const collection = '/api/publications';
const itemRoute = collection + '/{id}';

function json(response) {
  try {
    return response.json();
  } catch {
    return null;
  }
}

export function publicationWrites(baseUrl, token, request, verify) {
  const runId = __ENV.BETHEL_FIXTURE_RUN;
  const bethelId = Number(__ENV.BETHEL_FIXTURE_BETHEL);
  if (!/^https?:\/\/(?:localhost|127\.0\.0\.1|\[::1\])(?::\d+)?$/.test(baseUrl) ||
      !token || !/^[a-f0-9]{32}$/.test(runId || '') ||
      !Number.isSafeInteger(bethelId) || bethelId <= 0) {
    throw new Error('A escrita exige URL local, JWT, identificador da execução e Bethel sintético.');
  }
  const prefix = 'K6 write ' + runId + ' ';
  const search = collection + '?management=true&size=50&title=' + encodeURIComponent(prefix.trim());
  return {
    setup() {
      const members = request('GET', '/api/users?bethelId=' + bethelId + '&size=1');
      if (members.status !== 200 || json(members)?.totalElements !== 0) {
        fail('O Bethel sintético precisa estar acessível e sem membros para evitar notificações.');
      }
      const existing = request('GET', search);
      if (existing.status !== 200 || json(existing)?.totalElements !== 0) {
        fail('A busca gerencial do prefixo da execução precisa retornar zero publicações.');
      }
    },
    iterate() {
      const title = prefix + __VU + '-' + __ITER;
      const body = {
        title, content: 'Conteúdo inicial sintético.', type: 'GUIDANCE', audience: 'BETHELS',
        bethelId, targetBethelIds: [bethelId],
      };
      const created = request('POST', collection, body, collection, 'create');
      const saved = json(created);
      const owned = Number.isSafeInteger(saved?.id) && saved.id > 0 && saved.title === title;
      if (!verify(created, collection, 'create', 'publication created with expected title',
        created.status === 201 && owned)) return;

      const path = collection + '/' + saved.id;
      try {
        const content = 'Conteúdo revisado sintético.';
        const updated = request('PUT', path, { ...body, content }, itemRoute, 'update');
        const revision = json(updated);
        verify(updated, itemRoute, 'update', 'publication content updated',
          updated.status === 200 && revision?.id === saved.id && revision.content === content);
      } finally {
        const deleted = request('DELETE', path, null, itemRoute, 'delete');
        verify(deleted, itemRoute, 'delete', 'publication deleted', deleted.status === 204);
      }
    },
    teardown() {
      let previous = Infinity;
      while (true) {
        const response = request('GET', search, null, collection, 'cleanup');
        const page = json(response);
        if (response.status !== 200 || !Number.isSafeInteger(page?.totalElements)) {
          fail('Não foi possível verificar resíduos de publicações da execução.');
        }
        if (page.totalElements === 0) {
          console.log('Limpeza verificada: zero publicações com o prefixo ' + prefix.trim());
          return;
        }
        if (page.totalElements >= previous || !page.content?.length ||
            page.content.some(row => !row.title?.startsWith(prefix) || !Number.isSafeInteger(row.id))) {
          fail('A busca de limpeza retornou itens fora do prefixo ou deixou de progredir.');
        }
        previous = page.totalElements;
        for (const row of page.content) {
          request('DELETE', collection + '/' + row.id, null, itemRoute, 'cleanup');
        }
      }
    },
  };
}
