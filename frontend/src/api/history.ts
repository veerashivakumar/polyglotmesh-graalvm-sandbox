const API_BASE_URL = (import.meta.env.VITE_API_BASE_URL ?? 'http://localhost:8080').replace(/\/$/, '');
export interface ExecutionRecord { executionId: string; language: string; status: 'SUCCESS' | 'ERROR'; executedAt: string; executionTimeMs: number; output: string; error: string | null; sourceCode: string }
export interface ExecutionHistoryPage { items: ExecutionRecord[]; page: number; size: number; totalElements: number; totalPages: number }
async function request<T>(path: string, init?: RequestInit): Promise<T> {
  let response: Response;
  try { response = await fetch(`${API_BASE_URL}${path}`, { ...init, headers: { Accept: 'application/json', ...init?.headers } }); }
  catch { throw new Error('The backend could not be reached.'); }
  if (!response.ok) { let message = `History request failed (HTTP ${response.status}).`; try { const body = await response.json(); if (typeof body.message === 'string') message = body.message; } catch { /* retain generic message */ } throw new Error(message); }
  if (response.status === 204) return undefined as T;
  return response.json() as Promise<T>;
}
export const fetchExecutionHistory = (page = 0, size = 20) => request<ExecutionHistoryPage>(`/api/executions?page=${page}&size=${size}`);
export const deleteExecutionRecord = (id: string) => request<void>(`/api/executions/${encodeURIComponent(id)}`, { method: 'DELETE' });
