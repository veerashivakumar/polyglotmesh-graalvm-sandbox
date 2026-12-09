import { useCallback, useEffect, useState } from 'react';
import { fetchDatabaseStatus, type DatabaseStatus } from './api/database';

export function DatabaseIntegration({ onOpenIde }: { onOpenIde: () => void }) {
  const [status, setStatus] = useState<DatabaseStatus>();
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const refresh = useCallback(async () => {
    setLoading(true); setError('');
    try { setStatus(await fetchDatabaseStatus()); }
    catch (cause) { setStatus(undefined); setError(cause instanceof Error ? cause.message : 'Database status is unavailable.'); }
    finally { setLoading(false); }
  }, []);
  useEffect(() => { void refresh(); }, [refresh]);
  const connected = status?.status === 'CONNECTED';
  return <section className="pm-page-panel pm-tilt-card">
    <div className="pm-section-heading"><div><span className="pm-eyebrow">DATA BINDING</span><h2>MongoDB Integration</h2></div><span className={`pm-pill ${loading ? 'checking' : connected ? 'ready' : 'unavailable'}`}>{loading ? 'CHECKING' : connected ? 'CONNECTED' : 'DISCONNECTED'}</span></div>
    <p className="pm-copy">Execution history is stored by the Spring Boot backend in MongoDB. Connection state below comes from a live backend ping.</p>
    <div className="pm-db-flow"><div><span>01 | DATABASE</span><b>MongoDB</b><small>{loading ? 'Checking connection…' : connected ? `Connected · ${status?.database}` : 'Connection unavailable'}</small></div><i>{'>'}</i><div><span>02 | HOST</span><b>Java API</b><small>Spring Data MongoDB</small></div><i>{'>'}</i><div><span>03 | HISTORY</span><b>Executions</b><small>{status?.historyPersistenceEnabled === true ? 'Persistent source and results' : status?.historyPersistenceEnabled === null ? 'MongoDB reachable · history writes unverified' : 'Persistence unavailable'}</small></div></div>
    {!loading && !connected && <div className="pm-warning"><b>MongoDB is disconnected</b><p>{status?.error ?? error ?? 'The backend could not verify MongoDB.'} New executions will not be reported as saved until database storage is available.</p></div>}
    {error && <p role="alert">{error}</p>}
    {status?.checkedAt && <p className="pm-honest-note">Last checked {new Date(status.checkedAt).toLocaleString()} · database {status.database ?? 'unavailable'} · history persistence {status.historyPersistenceEnabled === null ? 'not verified by the connectivity check' : status.historyPersistenceEnabled ? 'enabled' : 'unavailable'}.</p>}
    <div className="pm-saved"><span className="pm-eyebrow">PERSISTED EXECUTION HISTORY</span><p>Submitted JavaScript source, bounded output, execution status, timestamp and duration are stored. Do not submit secrets or credentials in source code or output.</p><button className="pm-secondary" onClick={onOpenIde}>Open IDE</button> <button className="pm-secondary" onClick={() => void refresh()} disabled={loading}>Refresh status</button></div>
  </section>;
}
