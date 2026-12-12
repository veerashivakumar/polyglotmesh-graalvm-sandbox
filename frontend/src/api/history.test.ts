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

  it('distinguishes an empty history from a storage outage', async () => {
    const empty = { items: [], page: 0, size: 20, totalElements: 0, totalPages: 0 };
    await expect(fetchExecutionHistory(0, 20, async () => response(empty))).resolves.toEqual(empty);
    await expect(fetchExecutionHistory(0, 20, async () => response({
      message: 'Execution history storage is unavailable; the execution result was not confirmed as saved.',
    }, 503))).rejects.toThrow('Execution history storage is unavailable');
  });

  it('stops waiting and reports a retryable error when the history request times out', async () => {
    vi.useFakeTimers();
    try {
      const request = fetchExecutionHistory(0, 20, (_input, init) => new Promise((_resolve, reject) => {
        init?.signal?.addEventListener('abort', () => reject(new DOMException('Aborted', 'AbortError')));
      }));
      const rejected = expect(request).rejects.toThrow('timed out');
      await vi.advanceTimersByTimeAsync(10_000);
      await rejected;
    } finally {
      vi.useRealTimers();
    }
  });
});
