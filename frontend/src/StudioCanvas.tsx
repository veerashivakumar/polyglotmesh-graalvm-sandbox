import MonacoEditor from '@monaco-editor/react';
import { useCallback, useEffect, useState } from 'react';
import { executeCode, ExecutionApiError, type ExecutionApiErrorKind, type ExecutionResponse } from './api/execution';
import { deleteExecutionRecord, fetchExecutionHistory, type ExecutionRecord } from './api/history';
import { copyOutputToClipboard, ExecutionConsole, executionStatusLabels, type ExecutionDisplayStatus } from './ExecutionConsole';

export const examples: Record<string, Record<StudioLanguage, string>> = {
  'Hello PolyglotMesh': {
    javascript: 'console.log("Hello PolyglotMesh");',
    python: 'print("Hello PolyglotMesh")',
    java: 'System.out.println("Hello PolyglotMesh");',
    ruby: 'puts "Hello PolyglotMesh"',
  },
  'Simple calculation': {
    javascript: 'const price = 100;\nconst total = price * 2;\nconsole.log(total);',
    python: 'price = 100\ntotal = price * 2\nprint(total)',
    java: 'int price = 100;\nint total = price * 2;\nSystem.out.println(total);',
    ruby: 'price = 100\ntotal = price * 2\nputs total',
  },
  'Array processing': {
    javascript: 'const scores = [82, 91, 76, 95];\nconst average = scores.reduce((sum, score) => sum + score, 0) / scores.length;\nconsole.log({ count: scores.length, average });',
    python: 'scores = [82, 91, 76, 95]\naverage = sum(scores) / len(scores)\nprint({"count": len(scores), "average": average})',
    java: 'int[] scores = {82, 91, 76, 95};\ndouble average = 88.5;\nSystem.out.println(average);',
    ruby: 'scores = [82, 91, 76, 95]\naverage = scores.sum.to_f / scores.length\nputs({count: scores.length, average: average})',
  },
  'String handling': {
    javascript: 'const name = "Ada";\nconsole.log(`Hello, ${name}!`);',
    python: 'name = "Ada"\nprint(f"Hello, {name}!")',
    java: 'String name = "Ada";\nSystem.out.println("Hello, " + name + "!");',
    ruby: 'name = "Ada"\nputs "Hello, #{name}!"',
  },
  'Loop': {
    javascript: 'for (let number = 1; number <= 5; number++) {\n  console.log(number);\n}',
    python: 'for number in range(1, 6):\n    print(number)',
    java: 'for (int number = 1; number <= 5; number++) {\n  System.out.println(number);\n}',
    ruby: '(1..5).each { |number| puts number }',
  },
  'Function': {
    javascript: 'function double(value) {\n  return value * 2;\n}\nconsole.log(double(21));',
    python: 'def double(value):\n    return value * 2\n\nprint(double(21))',
    java: 'int doubleValue(int value) { return value * 2; }\nSystem.out.println(doubleValue(21));',
    ruby: 'def double(value)\n  value * 2\nend\nputs double(21)',
  },
  'Intentional syntax error': {
    javascript: 'const value = ;',
    python: 'def broken(:\n    print("This should report a syntax error")',
    java: 'public static void broken() {',
    ruby: 'def broken(\n  puts "This should report a syntax error"',
  },
};
const exampleNames = Object.keys(examples);
const initialExample = exampleNames[1];

export type StudioLanguage = 'javascript' | 'python' | 'java' | 'ruby';

export const monacoLanguage: Record<StudioLanguage, string> = {
  javascript: 'javascript',
  python: 'python',
  java: 'java',
  ruby: 'ruby',
};

export function rememberDraft(
  drafts: Record<StudioLanguage, string>,
  language: StudioLanguage,
  code: string,
): Record<StudioLanguage, string> {
  return { ...drafts, [language]: code };
}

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

export function StudioCanvas({ initialCode, initialLanguage = 'javascript', availableLanguages = [] }: { initialCode?: string; initialLanguage?: StudioLanguage; availableLanguages?: string[] }) {
  const [language, setLanguage] = useState<StudioLanguage>(initialLanguage);
  const [selectedExample, setSelectedExample] = useState(initialCode ? 'Quick dispatch' : initialExample);
  const [code, setCode] = useState(initialCode ?? examples[initialExample].javascript);
  const [drafts, setDrafts] = useState<Record<StudioLanguage, string>>({
    javascript: initialCode ?? examples[initialExample].javascript,
    python: examples[initialExample].python,
    java: examples[initialExample].java,
    ruby: examples[initialExample].ruby,
  });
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
    if (language === 'java') {
      setError('Java is the host application language and is not supported as guest source execution.');
      setResult(undefined);
      setStatus('runtime-unavailable');
      return;
    }
    const capabilityId = language === 'javascript' ? 'js' : language;
    if (!availableLanguages.includes(capabilityId)) {
      setError(`${language === 'python' ? 'Python' : language === 'ruby' ? 'Ruby' : 'JavaScript'} execution worker is not available; check runtime capabilities.`);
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
    if (name === 'Quick dispatch') { setSelectedExample(name); setCode(initialCode ?? ''); setDrafts((current) => ({ ...current, javascript: initialCode ?? '' })); }
    else {
      const example = examples[name];
      if (!example) return;
      setSelectedExample(name); setCode(example[language]); setDrafts((current) => ({ ...current, [language]: example[language] }));
    }
    setError(''); setResult(undefined); setStatus('idle'); setCopyMessage('');
  };

  const changeLanguage = (nextLanguage: StudioLanguage) => {
    setDrafts((current) => ({ ...current, [language]: code }));
    setLanguage(nextLanguage);
    const nextCode = selectedExample in examples ? examples[selectedExample][nextLanguage] : drafts[nextLanguage] ?? '';
    setCode(nextCode);
    setDrafts((current) => ({ ...current, [nextLanguage]: nextCode }));
    setError(''); setResult(undefined); setStatus('idle'); setCopyMessage('');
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
    <div className="studio-heading"><div><span className="eyebrow">02 / STUDIO CANVAS</span><h2>Run a {language === 'python' ? 'Python' : language === 'java' ? 'Java' : language === 'ruby' ? 'Ruby' : 'JavaScript'} snippet</h2></div>
      <div className="studio-selectors"><label className="language-select">EXAMPLE <select aria-label="Code example" value={selectedExample} onChange={(event) => loadExample(event.target.value)}>
        {initialCode && <option value="Quick dispatch">Quick dispatch</option>}
        {selectedExample === 'Previous execution' && <option value="Previous execution">Previous execution</option>}
        {selectedExample === 'Custom code' && <option value="Custom code">Custom code</option>}
        {exampleNames.map((name) => <option key={name} value={name}>{name}</option>)}
      </select></label><label className="language-select">LANGUAGE <select value={language} onChange={(event) => changeLanguage(event.target.value as StudioLanguage)}>
        <option value="javascript" disabled={!availableLanguages.includes('js')}>JavaScript{availableLanguages.includes('js') ? '' : ' (unavailable)'}</option>
        <option value="python" disabled={!availableLanguages.includes('python')}>Python{availableLanguages.includes('python') ? '' : ' (unavailable)'}</option>
        <option value="java" disabled>Java (host only)</option>
        <option value="ruby" disabled={!availableLanguages.includes('ruby')}>Ruby{availableLanguages.includes('ruby') ? '' : ' (unavailable)'}</option>
      </select></label></div></div>
    <div className={`studio-editor studio-editor-${language}`} aria-label="Code editor">
      <MonacoEditor
        height="460px"
        language={monacoLanguage[language]}
        value={code}
        theme="polyglotmesh-dark"
        beforeMount={(monaco) => {
          monaco.editor.defineTheme('polyglotmesh-dark', {
            base: 'vs-dark',
            inherit: true,
            rules: [
              { token: 'keyword', foreground: 'C4B5FD', fontStyle: 'bold' },
              { token: 'string', foreground: 'FCD34D' },
              { token: 'string.quote', foreground: 'FCD34D' },
              { token: 'number', foreground: 'F9A8D4' },
              { token: 'comment', foreground: '94A3B8', fontStyle: 'italic' },
              { token: 'type', foreground: '93C5FD' },
              { token: 'function', foreground: '67E8F9' },
              { token: 'operator', foreground: 'FDBA74' },
              { token: 'variable', foreground: 'E2E8F0' },
            ],
            colors: {
              'editor.background': '#111827',
              'editor.foreground': '#E5E7EB',
              'editorLineNumber.foreground': '#64748B',
              'editorLineNumber.activeForeground': '#CBD5E1',
              'editorCursor.foreground': '#FDE68A',
              'editor.selectionBackground': '#3730A366',
              'editor.inactiveSelectionBackground': '#3730A344',
              'editorGutter.background': '#111827',
            },
          });
        }}
        onChange={(value) => {
          const nextCode = value ?? '';
          setCode(nextCode);
          setDrafts((current) => rememberDraft(current, language, nextCode));
          setSelectedExample('Custom code');
        }}
        options={{
          automaticLayout: true,
          fontFamily: 'JetBrains Mono',
          fontSize: 13,
          lineHeight: 22,
          minimap: { enabled: false },
          padding: { top: 14, bottom: 14 },
          readOnly: language === 'java',
          scrollBeyondLastLine: false,
          tabSize: language === 'python' ? 4 : 2,
          wordWrap: 'on',
        }}
      />
    </div>
    <div className="studio-actions"><span><b className={`studio-state studio-state-${status}`}>{executionStatusLabels[status]}</b> · Java host with isolated guest execution · results come from the execution API</span>
      <button onClick={() => void run()} disabled={running}>{running ? 'RUNNING...' : 'RUN CODE'}</button></div>
    <ExecutionConsole running={running} error={error} result={result} status={status} onCopy={() => void copyResult()} onClear={clearResult} copyMessage={copyMessage} />
    <aside className="execution-history" aria-label="Persistent execution history"><h3><span>EXECUTION HISTORY <small>Persisted in MongoDB · source code and outputs are saved</small></span><button type="button" onClick={() => void refreshHistory()} disabled={historyState === 'loading'}>REFRESH</button></h3>
      {historyState === 'loading' && <p role="status">Loading persisted history…</p>}
      {historyState === 'error' && <p role="alert">{historyError} <button type="button" onClick={() => void refreshHistory()}>Retry</button></p>}
      {historyMessage && <p role="status">{historyMessage}</p>}
      {historyState === 'ready' && history.length === 0 && <p>No saved executions yet.</p>}
      {historyState === 'ready' && history.length > 0 && <ol>{history.map((item) => {
        const historyLanguage = item.language === 'python' ? 'python'
          : item.language === 'java' ? 'java'
          : item.language === 'ruby' ? 'ruby'
          : 'javascript';
        return <li key={item.executionId} data-language={historyLanguage}>
          <div className="history-metadata">
            <span className="history-language"><i aria-hidden="true">{historyLanguage === 'javascript' ? 'JS' : historyLanguage === 'python' ? 'Py' : historyLanguage === 'ruby' ? 'Rb' : 'Java'}</i>{item.language}</span>
            <code title={item.executionId}><b>ID</b> {item.executionId.length > 12 ? `${item.executionId.slice(0, 8)}...` : item.executionId}</code>
            <time dateTime={item.executedAt}><b>WHEN</b> {new Date(item.executedAt).toLocaleString()}</time>
            <strong data-status={item.status.toLowerCase()}>{item.status}</strong>
            <span><b>TIME</b> {item.executionTimeMs} ms</span>
          </div>
          <div className="history-output">
            <span>{item.error ? 'ERROR' : 'OUTPUT'}</span>
            <code className="history-summary">{item.error || [item.output, item.stderr ? `stderr: ${item.stderr}` : ''].filter(Boolean).join('\n') || 'No output'}</code>
          </div>
          <div className="history-actions">
            <button type="button" onClick={() => {
              const nextLanguage: StudioLanguage = historyLanguage === 'javascript' || historyLanguage === 'python' || historyLanguage === 'java' || historyLanguage === 'ruby'
                ? historyLanguage : 'javascript';
              setLanguage(nextLanguage);
              setCode(item.sourceCode);
              setDrafts((current) => ({ ...current, [nextLanguage]: item.sourceCode }));
              setSelectedExample('Previous execution');
            }}>REOPEN</button>
            <button type="button" onClick={() => void removeHistory(item.executionId)}>DELETE</button>
          </div>
        </li>;
      })}</ol>}
    </aside>
  </section>;
}
