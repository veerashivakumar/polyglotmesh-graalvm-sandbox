const API_BASE_URL = (import.meta.env.VITE_API_BASE_URL ?? 'http://localhost:8080').replace(/\/$/, '');
export interface DatabaseStatus { status: 'CONNECTED' | 'DISCONNECTED'; database: string | null; historyPersistenceEnabled: boolean | null; checkedAt: string; error: string | null }
export async function fetchDatabaseStatus(): Promise<DatabaseStatus> {
  const controller = new AbortController();
  const timeout = setTimeout(() => controller.abort(), 5000);
  try {
    const response = await fetch(`${API_BASE_URL}/api/database/status`, { headers: { Accept: 'application/json' }, signal: controller.signal });
    if (!response.ok) throw new Error(`Database status request failed (HTTP ${response.status}).`);
    return await response.json() as DatabaseStatus;
  } finally { clearTimeout(timeout); }
}
