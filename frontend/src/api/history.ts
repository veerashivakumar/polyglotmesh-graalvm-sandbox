const API_BASE_URL = (import.meta.env.VITE_API_BASE_URL ?? 'http://localhost:8080').replace(/\/$/, '');
const REQUEST_TIMEOUT_MS = 10_000;
export interface ExecutionRecord { executionId: string; language: string; status: 'SUCCESS' | 'ERROR'; executedAt: string; executionTimeMs: number; output: string; error: string | null; stderr?: string | null; sourceCode: string }
export interface ExecutionHistoryPage { items: ExecutionRecord[]; page: number; size: number; totalElements: number; totalPages: number }
async function request<T>(path: string, init?: RequestInit, fetcher: typeof fetch = fetch): Promise<T> {
  const controller = new AbortController();
  const timeout = setTimeout(() => controller.abort(), REQUEST_TIMEOUT_MS);
  try {
    let response: Response;
    try {
      response = await fetcher(`${API_BASE_URL}${path}`, {
        ...init,
        headers: { Accept: 'application/json', ...init?.headers },
        signal: controller.signal,
      });
    } catch {
      if (controller.signal.aborted) {
        throw new Error('Execution history request timed out. Check MongoDB and retry.');
      }
      throw new Error('The backend could not be reached. Check the backend and MongoDB, then retry.');
    }
    if (!response.ok) {
      let message = `History request failed (HTTP ${response.status}).`;
      try {
        const body: unknown = await response.json();
        if (body && typeof body === 'object' && 'message' in body && typeof body.message === 'string') {
          message = body.message;
        }
      } catch {
        // Keep the HTTP status message when the server does not return JSON.
      }
      throw new Error(message);
    }
    if (response.status === 204) return undefined as T;
    try {
      return await response.json() as T;
    } catch {
      throw new Error('The execution history response was invalid. Retry the request.');
    }
  } finally {
    clearTimeout(timeout);
  }
}
export const fetchExecutionHistory = (page = 0, size = 20, fetcher: typeof fetch = fetch) =>
  request<ExecutionHistoryPage>(`/api/executions?page=${page}&size=${size}`, undefined, fetcher);
export const deleteExecutionRecord = (id: string, fetcher: typeof fetch = fetch) =>
  request<void>(`/api/executions/${encodeURIComponent(id)}`, { method: 'DELETE' }, fetcher);
