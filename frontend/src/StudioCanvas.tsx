import { useCallback, useEffect, useState } from 'react';
import { executeCode, ExecutionApiError, type ExecutionApiErrorKind, type ExecutionResponse } from './api/execution';
import { deleteExecutionRecord, fetchExecutionHistory, type ExecutionRecord } from './api/history';
import { copyOutputToClipboard, ExecutionConsole, executionStatusLabels, type ExecutionDisplayStatus } from './ExecutionConsole';

const examples = [
  { name: 'Hello PolyglotMesh', code: 'console.log("Hello PolyglotMesh");' },
  { name: 'Simple calculation', code: 'const price = 100;\nconst total = price * 2;\nconsole.log(total);' },
  { name: 'Array processing', code: 'const scores = [82, 91, 76, 95];\nconst average = scores.reduce((sum, score) => sum + score, 0) / scores.length;\nconsole.log({ count: scores.length, average });' },
  { name: 'JSON transformation', code: 'const user = { name: "Ada", roles: ["reviewer", "developer"] };\nconst summary = { ...user, roleCount: user.roles.length };\nconsole.log(JSON.stringify(summary, null, 2));' },
  { name: 'Execution error', code: 'throw new Error("Demo error: inspect the execution status and error details.");' },
];

type StudioStatus = ExecutionDisplayStatus;
const statusByApiErrorKind: Record<ExecutionApiErrorKind, StudioStatus> = {
  timeout: 'timeout',
  unavailable: 'network-error',
  'unexpected-response': 'unexpected-response',
  'runtime-unavailable': 'runtime-unavailable',
  'worker-unavailable': 'docker-unavailable',
  'worker-failure': 'docker-start-failure',
  'backend-error': 'backend-error',
  'request-rejected': 'execution-error',
};

export function StudioCanvas({ initialCode, availableLanguages = [] }: { initialCode?: string; availableLanguages?: string[] }) {
  const [language, setLanguage] = useState('javascript');
  const [selectedExample, setSelectedExample] = useState(initialCode ? 'Quick dispatch' : examples[1].name);
  const [code, setCode] = useState(initialCode ?? examples[1].code);
  const [result, setResult] = useState<ExecutionResponse>();
  const [error, setError] = useState('');
  const [running, setRunning] = useState(false);
  const [status, setStatus] = useState<StudioStatus>('idle');
  const [copyMessage, setCopyMessage] = useState('');
  const [history, setHistory] = useState<ExecutionRecord[]>([]);
  const [historyState, setHistoryState] = useState<'loading' | 'ready' | 'error'>('loading');
  const [historyError, setHistoryError] = useState('');
  const [historyMessage, setHistoryMessage] = useState('');
  const refreshHistory = useCallback(async () => {
    setHistoryState('loading'); setHistoryError('');
    try { const page = await fetchExecutionHistory(); setHistory(page.items); setHistoryState('ready'); }
    catch (cause) { setHistoryError(cause instanceof Error ? cause.message : 'History could not be loaded.'); setHistoryState('error'); }
  }, []);
  useEffect(() => { void refreshHistory(); }, [refreshHistory]);

  async function run() {
    if (running) return;
    const capabilityId = language === 'javascript' ? 'js' : language;
    if (!availableLanguages.includes(capabilityId)) {
      setError(`${language === 'python' ? 'Python' : 'JavaScript'} execution worker is not available; check runtime capabilities.`);
      setResult(undefined);
      setStatus('runtime-unavailable');
      return;
    }
    setRunning(true); setStatus('running'); setError(''); setResult(undefined); setCopyMessage('');
    try {
      const response = await executeCode({ language, code });
      setResult(response);
      const nextStatus = response.status === 'SUCCESS' ? 'success' : 'execution-error';
      setStatus(nextStatus);
    } catch (cause) {
      const message = cause instanceof ExecutionApiError ? cause.message : 'The execution API returned an unexpected error.';
      setError(message);
      const nextStatus = cause instanceof ExecutionApiError ? statusByApiErrorKind[cause.kind ?? 'backend-error'] : 'unexpected-response';
      setStatus(nextStatus);
    } finally { setRunning(false); }
    await refreshHistory();
  }

  async function removeHistory(id: string) {
    setHistoryMessage('');
    try { await deleteExecutionRecord(id); setHistoryMessage('Execution record deleted.'); await refreshHistory(); }
    catch (cause) { setHistoryError(cause instanceof Error ? cause.message : 'Could not delete this record.'); setHistoryState('error'); }
  }

  const loadExample = (name: string) => {
    const example = examples.find((item) => item.name === name);
    if (!example) return;
    setSelectedExample(name); setCode(example.code); setError(''); setResult(undefined); setStatus('idle'); setCopyMessage('');
  };

  async function copyResult() {
    if (!result?.output) return;
    const copied = await copyOutputToClipboard(result.output);
    setCopyMessage(copied ? 'Output copied to clipboard.' : 'Clipboard access failed. Check browser permissions and try again.');
  }

  function clearResult() {
    setResult(undefined);
    setError('');
    setStatus('idle');
    setCopyMessage('');
  }

  return <section className="studio" aria-label="Studio Canvas">
    <div className="studio-heading"><div><span className="eyebrow">02 / STUDIO CANVAS</span><h2>Run a {language === 'python' ? 'Python' : 'JavaScript'} snippet</h2></div>
      <div className="studio-selectors"><label className="language-select">EXAMPLE <select aria-label="Code example" value={selectedExample} onChange={(event) => loadExample(event.target.value)}>
        {initialCode && <option value="Quick dispatch">Quick dispatch</option>}
        {selectedExample === 'Previous execution' && <option value="Previous execution">Previous execution</option>}
        {examples.map((example) => <option key={example.name} value={example.name}>{example.name}</option>)}
      </select></label><label className="language-select">LANGUAGE <select value={language} onChange={(event) => { setLanguage(event.target.value); setError(''); setResult(undefined); setStatus('idle'); }}>
        <option value="javascript" disabled={!availableLanguages.includes('js')}>JavaScript{availableLanguages.includes('js') ? '' : ' (unavailable)'}</option>
        <option value="python" disabled={!availableLanguages.includes('python')}>Python{availableLanguages.includes('python') ? '' : ' (unavailable)'}</option>
      </select></label></div></div>
    <textarea aria-label="Code editor" spellCheck={false} value={code} onChange={(event) => setCode(event.target.value)} />
    <div className="studio-actions"><span><b className={`studio-state studio-state-${status}`}>{executionStatusLabels[status]}</b> · Java host with isolated guest execution · results come from the execution API</span>
      <button onClick={() => void run()} disabled={running}>{running ? 'RUNNING...' : 'RUN CODE'}</button></div>
    <ExecutionConsole running={running} error={error} result={result} status={status} onCopy={() => void copyResult()} onClear={clearResult} copyMessage={copyMessage} />
    <aside className="execution-history" aria-label="Persistent execution history"><h3>EXECUTION HISTORY <small>Persisted in MongoDB · source code and outputs are saved</small><button type="button" onClick={() => void refreshHistory()}>REFRESH</button></h3>
      {historyState === 'loading' && <p role="status">Loading persisted history…</p>}
      {historyState === 'error' && <p role="alert">{historyError} <button type="button" onClick={() => void refreshHistory()}>Retry</button></p>}
      {historyMessage && <p role="status">{historyMessage}</p>}
      {historyState === 'ready' && history.length === 0 && <p>No saved executions yet.</p>}
      {historyState === 'ready' && history.length > 0 && <ol>{history.map((item) => <li key={item.executionId}><span><strong>{item.language} · {item.executionId.slice(0, 8)}</strong><small>{new Date(item.executedAt).toLocaleString()} · {item.status} · {item.executionTimeMs} ms</small></span><code>{item.error || item.output || 'No output'}</code><button type="button" onClick={() => { setCode(item.sourceCode); setSelectedExample('Previous execution'); }}>REOPEN</button><button type="button" onClick={() => void removeHistory(item.executionId)}>DELETE</button></li>)}</ol>}
    </aside>
  </section>;
}
