import { useCallback, useEffect, useState } from 'react';
import { fetchDatabaseStatus, type DatabaseStatus } from './api/database';
import { deleteSavedScript, fetchSavedScripts, saveScript, updateScript, type SavedScript } from './api/scripts';
import { executeApprovedDataset, fetchApprovedDatasets, type DataBindingResult } from './api/dataBinding';

export function DatabaseIntegration({ onOpenIde, onLoadScript }: {
  onOpenIde: () => void;
  onLoadScript: (language: 'javascript' | 'python' | 'ruby', code: string) => void;
}) {
  const [status, setStatus] = useState<DatabaseStatus>();
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [scripts, setScripts] = useState<SavedScript[]>([]);
  const [scriptsLoading, setScriptsLoading] = useState(true);
  const [scriptError, setScriptError] = useState('');
  const [scriptMessage, setScriptMessage] = useState('');
  const [scriptName, setScriptName] = useState('');
  const [scriptLanguage, setScriptLanguage] = useState<SavedScript['language']>('javascript');
  const [scriptSource, setScriptSource] = useState('');
  const [editingId, setEditingId] = useState<string>();
  const [datasets, setDatasets] = useState<string[]>([]);
  const [selectedDataset, setSelectedDataset] = useState('standard-pricing');
  const [dataResult, setDataResult] = useState<DataBindingResult>();
  const [dataLoading, setDataLoading] = useState(false);
  const [dataError, setDataError] = useState('');
  const refreshScripts = useCallback(async () => {
    setScriptsLoading(true); setScriptError('');
    try { setScripts(await fetchSavedScripts()); }
    catch (cause) { setScriptError(cause instanceof Error ? cause.message : 'Saved scripts could not be loaded.'); }
    finally { setScriptsLoading(false); }
  }, []);
  const refresh = useCallback(async () => {
    setLoading(true); setError('');
    try { setStatus(await fetchDatabaseStatus()); }
    catch (cause) { setStatus(undefined); setError(cause instanceof Error ? cause.message : 'Database status is unavailable.'); }
    finally { setLoading(false); }
  }, []);
  useEffect(() => { void refresh(); void refreshScripts(); void fetchApprovedDatasets().then(setDatasets).catch((cause) => setDataError(cause instanceof Error ? cause.message : 'Dataset list unavailable.')); }, [refresh, refreshScripts]);
  const connected = status?.status === 'CONNECTED';
  return <section className="pm-page-panel pm-tilt-card">
    <div className="pm-section-heading"><div><span className="pm-eyebrow">DATA BINDING</span><h2>MongoDB Integration</h2></div><span className={`pm-pill ${loading ? 'checking' : connected ? 'ready' : 'unavailable'}`}>{loading ? 'CHECKING' : connected ? 'CONNECTED' : 'DISCONNECTED'}</span></div>
    <p className="pm-copy">Execution history is stored by the Spring Boot backend in MongoDB. Connection state below comes from a live backend ping.</p>
    <div className="pm-db-flow"><div><span>01 | DATABASE</span><b>MongoDB</b><small>{loading ? 'Checking connection…' : connected ? `Connected · ${status?.database}` : 'Connection unavailable'}</small></div><i>{'>'}</i><div><span>02 | HOST</span><b>Java API</b><small>Spring Data MongoDB</small></div><i>{'>'}</i><div><span>03 | HISTORY</span><b>Executions</b><small>{status?.historyPersistenceEnabled === true ? 'Persistent source and results' : status?.historyPersistenceEnabled === null ? 'MongoDB reachable · history writes unverified' : 'Persistence unavailable'}</small></div></div>
    {!loading && !connected && <div className="pm-warning"><b>MongoDB is disconnected</b><p>{status?.error ?? error ?? 'The backend could not verify MongoDB.'} New executions will not be reported as saved until database storage is available.</p></div>}
    {error && <p role="alert">{error}</p>}
    {status?.checkedAt && <p className="pm-honest-note">Last checked {new Date(status.checkedAt).toLocaleString()} · database {status.database ?? 'unavailable'} · history persistence {status.historyPersistenceEnabled === null ? 'not verified by the connectivity check' : status.historyPersistenceEnabled ? 'enabled' : 'unavailable'}.</p>}
    <div className="pm-saved"><span className="pm-eyebrow">PERSISTED EXECUTION HISTORY</span><p>Submitted JavaScript, Python, or Ruby source, bounded output, execution status, timestamp and duration are stored. Do not submit secrets or credentials in source code or output.</p><button className="pm-secondary" onClick={onOpenIde}>Open IDE</button> <button className="pm-secondary" onClick={() => void refresh()} disabled={loading}>Refresh status</button></div>
    <section className="pm-data-binding" aria-label="Approved MongoDB data binding">
      <div className="pm-section-heading"><div><span className="pm-eyebrow">APPROVED DATASET PROCESSING</span><h2>MongoDB to in-process Python</h2></div><span className="pm-pill ready">GRAALPY</span></div>
      <p className="pm-copy">Java retrieves only the approved <code>standard-pricing</code> dataset. The rows are passed to a fixed GraalPy transformation in the Java process; guest source is not exposed to arbitrary MongoDB queries.</p>
      <div className="pm-script-actions">
        <label>DATASET<select aria-label="Approved dataset" value={selectedDataset} onChange={(event) => setSelectedDataset(event.target.value)}>{(datasets.length ? datasets : ['standard-pricing']).map((dataset) => <option key={dataset} value={dataset}>{dataset}</option>)}</select></label>
        <button className="pm-primary" type="button" disabled={dataLoading} onClick={async () => {
          setDataLoading(true); setDataError(''); setDataResult(undefined);
          try { setDataResult(await executeApprovedDataset(selectedDataset)); }
          catch (cause) { setDataError(cause instanceof Error ? cause.message : 'Data transformation failed.'); }
          finally { setDataLoading(false); }
        }}>{dataLoading ? 'PROCESSING...' : 'RUN APPROVED TRANSFORMATION'}</button>
      </div>
      {dataError && <p role="alert">{dataError}</p>}
      {dataResult && <div className="pm-data-result"><p><b>{dataResult.sourceRows}</b> MongoDB rows · Provider <code>{dataResult.provider}</code></p><table><thead><tr><th>SKU</th><th>Adjusted price</th></tr></thead><tbody>{dataResult.transformedRows.map((row) => <tr key={row.sku}><td>{row.sku}</td><td>{row.adjustedPrice.toFixed(2)}</td></tr>)}</tbody></table></div>}
    </section>
    <section className="pm-script-manager" aria-label="Saved scripts">
      <div className="pm-section-heading"><div><span className="pm-eyebrow">NAMED SCRIPT STORE</span><h2>Save and load scripts</h2></div><button className="pm-secondary" type="button" onClick={() => void refreshScripts()} disabled={scriptsLoading}>Refresh</button></div>
      <div className="pm-script-form">
        <label>NAME<input value={scriptName} maxLength={80} onChange={(event) => setScriptName(event.target.value)} placeholder="Dynamic pricing algorithm"/></label>
        <label>LANGUAGE<select value={scriptLanguage} onChange={(event) => setScriptLanguage(event.target.value as SavedScript['language'])}><option value="javascript">JavaScript</option><option value="python">Python</option><option value="ruby">Ruby</option></select></label>
        <label>SOURCE<textarea value={scriptSource} maxLength={20000} onChange={(event) => setScriptSource(event.target.value)} placeholder="Enter source code to save"/></label>
        <div className="pm-script-actions">
          <button className="pm-primary" type="button" disabled={scriptsLoading || !scriptName.trim() || !scriptSource.trim()} onClick={async () => {
            setScriptError(''); setScriptMessage('');
            try {
              const request = { name: scriptName.trim(), language: scriptLanguage, sourceCode: scriptSource };
              if (editingId) await updateScript(editingId, request);
              else await saveScript(request);
              setEditingId(undefined); setScriptMessage(editingId ? 'Script updated.' : 'Script saved.');
              await refreshScripts();
            } catch (cause) { setScriptError(cause instanceof Error ? cause.message : 'Script could not be saved.'); }
          }}>{editingId ? 'UPDATE SCRIPT' : 'SAVE SCRIPT'}</button>
          {editingId && <button className="pm-secondary" type="button" onClick={() => { setEditingId(undefined); setScriptName(''); setScriptSource(''); setScriptLanguage('javascript'); }}>Cancel edit</button>}
        </div>
      </div>
      {scriptMessage && <p role="status">{scriptMessage}</p>}
      {scriptError && <p role="alert">{scriptError}</p>}
      {scriptsLoading && <p role="status">Loading saved scripts…</p>}
      {!scriptsLoading && scripts.length === 0 && <p>No named scripts saved yet.</p>}
      {!scriptsLoading && scripts.length > 0 && <ol className="pm-script-list">{scripts.map((script) => <li key={script.id}><div><b>{script.name}</b><small>{script.language} · {new Date(script.updatedAt).toLocaleString()}</small></div><div className="pm-script-item-actions"><button type="button" onClick={() => onLoadScript(script.language, script.sourceCode)}>LOAD</button><button type="button" onClick={() => { setEditingId(script.id); setScriptName(script.name); setScriptLanguage(script.language); setScriptSource(script.sourceCode); }}>EDIT</button><button type="button" onClick={async () => { setScriptError(''); setScriptMessage(''); try { await deleteSavedScript(script.id); if (editingId === script.id) { setEditingId(undefined); setScriptName(''); setScriptSource(''); } setScriptMessage('Script deleted.'); await refreshScripts(); } catch (cause) { setScriptError(cause instanceof Error ? cause.message : 'Script could not be deleted.'); } }}>DELETE</button></div></li>)}</ol>}
    </section>
  </section>;
}
