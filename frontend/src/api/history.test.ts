import { describe, expect, it, vi } from 'vitest';
import { deleteExecutionRecord, fetchExecutionHistory } from './history';

const response = (body: unknown, status = 200) => ({ ok: status >= 200 && status < 300, status, json: async () => body }) as Response;

describe('execution history API', () => {
  it('fetches persisted records with paging parameters', async () => {
    const page = { items: [{ executionId: 'abc', language: 'javascript', status: 'SUCCESS', executedAt: '2026-12-01T00:00:00Z', executionTimeMs: 8, output: '8', error: null, sourceCode: 'console.log(8)' }], page: 1, size: 10, totalElements: 11, totalPages: 2 };
    const fetcher = vi.spyOn(globalThis, 'fetch').mockResolvedValue(response(page));
    await expect(fetchExecutionHistory(1, 10)).resolves.toEqual(page);
    expect(fetcher).toHaveBeenCalledWith(expect.stringMatching(/\/api\/executions\?page=1&size=10$/), expect.objectContaining({ headers: { Accept: 'application/json' } }));
    fetcher.mockRestore();
  });

  it('deletes one record and surfaces API failures', async () => {
    const fetcher = vi.spyOn(globalThis, 'fetch').mockResolvedValue(response(undefined, 204));
    await expect(deleteExecutionRecord('abc')).resolves.toBeUndefined();
    expect(fetcher).toHaveBeenCalledWith(expect.stringMatching(/\/api\/executions\/abc$/), expect.objectContaining({ method: 'DELETE' }));
    fetcher.mockResolvedValue(response({ message: 'Execution history storage is unavailable.' }, 503));
    await expect(fetchExecutionHistory()).rejects.toThrow('Execution history storage is unavailable.');
    fetcher.mockRestore();
  });
});
