export interface DataBindingResult {
  dataset: string;
  provider: string;
  sourceRows: number;
  transformedRows: Array<{ sku: string; adjustedPrice: number }>;
}

const API_BASE_URL = (import.meta.env.VITE_API_BASE_URL ?? 'http://localhost:8080').replace(/\/$/, '');

export async function fetchApprovedDatasets(): Promise<string[]> {
  const response = await fetch(`${API_BASE_URL}/api/data-binding/datasets`, { headers: { Accept: 'application/json' } });
  if (!response.ok) throw new Error(`Dataset request failed (HTTP ${response.status}).`);
  const body = await response.json();
  return Array.isArray(body.datasets) ? body.datasets : [];
}

export async function executeApprovedDataset(dataset: string): Promise<DataBindingResult> {
  const response = await fetch(`${API_BASE_URL}/api/data-binding/execute?dataset=${encodeURIComponent(dataset)}`, {
    headers: { Accept: 'application/json' },
  });
  if (!response.ok) throw new Error(`Data transformation failed (HTTP ${response.status}).`);
  return await response.json();
}
