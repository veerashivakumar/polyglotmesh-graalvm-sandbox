export type SavedScript = {
  id: string;
  name: string;
  language: 'javascript' | 'python' | 'ruby';
  sourceCode: string;
  createdAt: string;
  updatedAt: string;
};

type ScriptRequest = {
  name: string;
  language: SavedScript['language'];
  sourceCode: string;
};

const API_BASE_URL = (import.meta.env.VITE_API_BASE_URL ?? 'http://localhost:8080').replace(/\/$/, '');

export async function fetchSavedScripts(): Promise<SavedScript[]> {
  const response = await fetch(`${API_BASE_URL}/api/scripts`);
  if (!response.ok) throw new Error(await readError(response));
  return response.json();
}

export async function saveScript(request: ScriptRequest): Promise<SavedScript> {
  const response = await fetch(`${API_BASE_URL}/api/scripts`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(request),
  });
  if (!response.ok) throw new Error(await readError(response));
  return response.json();
}

export async function updateScript(id: string, request: ScriptRequest): Promise<SavedScript> {
  const response = await fetch(`${API_BASE_URL}/api/scripts/${encodeURIComponent(id)}`, {
    method: 'PUT',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(request),
  });
  if (!response.ok) throw new Error(await readError(response));
  return response.json();
}

export async function deleteSavedScript(id: string): Promise<void> {
  const response = await fetch(`${API_BASE_URL}/api/scripts/${encodeURIComponent(id)}`, { method: 'DELETE' });
  if (!response.ok) throw new Error(await readError(response));
}

async function readError(response: Response): Promise<string> {
  try {
    const body = await response.json();
    return typeof body.detail === 'string' ? body.detail : `Request failed (${response.status}).`;
  } catch {
    return `Request failed (${response.status}).`;
  }
}
