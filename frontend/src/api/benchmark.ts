export interface BenchmarkMetrics {
  medianMs: number;
  p95Ms: number;
  minMs: number;
  maxMs: number;
  meanMs: number;
}

export interface BenchmarkSample {
  status: 'AVAILABLE' | 'UNAVAILABLE';
  diagnostic: string | null;
  totalRequest: BenchmarkMetrics | null;
  guestExecution: BenchmarkMetrics | null;
  coldStartMs: number | null;
  coldGuestExecutionMs: number | null;
}

export interface BenchmarkReport {
  warmupIterations: number;
  measuredIterations: number;
  operation: string;
  inProcess: BenchmarkSample;
  dockerWorker: BenchmarkSample;
  traditionalRest: BenchmarkSample;
  methodology: string;
}

const API_BASE_URL = (import.meta.env.VITE_API_BASE_URL ?? 'http://localhost:8080').replace(/\/$/, '');

export async function fetchBenchmarkComparison(): Promise<BenchmarkReport> {
  const response = await fetch(`${API_BASE_URL}/api/benchmarks/comparison`, {
    headers: { Accept: 'application/json' },
  });
  if (!response.ok) throw new Error(`Benchmark request failed (HTTP ${response.status}).`);
  return await response.json();
}
