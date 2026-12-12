import { lazy, Suspense, useCallback, useEffect, useState } from 'react';
import { ApiError, fetchHealth, fetchRuntimeCapabilities, type RuntimeCapabilities } from './api/health';
import { RuntimeCapabilitiesPanel, type CapabilityViewState } from './RuntimeCapabilitiesPanel';
import { languageAvailabilityLabel } from './languageAvailability';
import { StudioCanvas } from './StudioCanvas';
import { DatabaseIntegration } from './DatabaseIntegration';
import { fetchBenchmarkComparison, type BenchmarkReport, type BenchmarkSample } from './api/benchmark';
const CrystalCanvas = lazy(() => import('./CrystalCanvas').then((module) => ({ default: module.CrystalCanvas })));

type WindowKey = 'hub' | 'ide' | 'security' | 'benchmark' | 'database';
const windows: { key: WindowKey; title: string; icon: string }[] = [
  { key: 'hub', title: 'Runtime Hub', icon: '*' }, { key: 'ide', title: 'Polyglot IDE', icon: '</>' },
  { key: 'security', title: 'Sandbox Isolation', icon: 'S' }, { key: 'benchmark', title: 'Zero-Copy Audit', icon: '0' },
  { key: 'database', title: 'MongoDB & Scripts', icon: 'DB' },
];
const windowTitles = ['GraalVM Polyglot Runtime Hub', 'Multi-Language Polyglot IDE & Console', 'Sandbox Security & Context Isolation', 'Zero-Copy & Latency Benchmarks', 'MongoDB Data Binding & Script Persistence'];

export default function App() {
  const [active, setActive] = useState<WindowKey>('hub');
  const [direction, setDirection] = useState<'forward' | 'backward'>('forward');
  const [connection, setConnection] = useState<'checking' | 'connected' | 'unavailable' | 'unexpected'>('checking');
  const [checkedAt, setCheckedAt] = useState('');
  const [detail, setDetail] = useState('');
  const [runtimeState, setRuntimeState] = useState<CapabilityViewState>('checking');
  const [capabilities, setCapabilities] = useState<RuntimeCapabilities>();
  const [runtimeError, setRuntimeError] = useState('');
  const [crystalPulse, setCrystalPulse] = useState(0);
  const [quickCode, setQuickCode] = useState('console.log(\"Hello PolyglotMesh\");');
  const [dispatchedCode, setDispatchedCode] = useState<string | undefined>();
  const [dispatchedLanguage, setDispatchedLanguage] = useState<'javascript' | 'python' | 'ruby'>('javascript');
  const [benchmark, setBenchmark] = useState<BenchmarkReport>();
  const [benchmarkLoading, setBenchmarkLoading] = useState(false);
  const [benchmarkError, setBenchmarkError] = useState('');

  const loadBenchmark = useCallback(async () => {
    setBenchmarkLoading(true); setBenchmarkError('');
    try { setBenchmark(await fetchBenchmarkComparison()); }
    catch (error) { setBenchmarkError(error instanceof Error ? error.message : 'Benchmark request failed.'); }
    finally { setBenchmarkLoading(false); }
  }, []);

  const checkConnection = useCallback(async () => {
    setConnection('checking'); setDetail('');
    try { await fetchHealth(); setConnection('connected'); }
    catch (error) { if (error instanceof ApiError) { setConnection(error.kind); setDetail(error.message); } else { setConnection('unexpected'); setDetail('Unexpected backend response.'); } }
    finally { setCheckedAt(new Date().toLocaleTimeString()); }
  }, []);
  useEffect(() => { void checkConnection(); }, [checkConnection]);
  const checkRuntime = useCallback(async () => {
    setRuntimeState('checking'); setRuntimeError(''); setCapabilities(undefined);
    try { const result = await fetchRuntimeCapabilities(); setCapabilities(result); setRuntimeState(result.status === 'INITIALIZED' ? 'ready' : 'unavailable'); }
    catch (error) { setRuntimeState('failed'); setRuntimeError(error instanceof ApiError ? error.message : 'Unexpected runtime response.'); }
  }, []);
  useEffect(() => { void checkRuntime(); }, [checkRuntime]);
  function navigate(key: WindowKey) {
    const next = windows.findIndex((item) => item.key === key), prev = windows.findIndex((item) => item.key === active);
    setDirection(next >= prev ? 'forward' : 'backward'); setActive(key); setCrystalPulse((pulse) => pulse + 1);
  }
  const runtimeLabel = runtimeState === 'checking' ? 'Checking' : runtimeState === 'ready' ? 'Initialized' : runtimeState === 'unavailable' ? 'Unavailable' : 'API error';
  const language = (id: string) => capabilities?.languages.find((item) => item.id === id);
  const backendLabel = connection === 'connected' ? 'Backend online' : connection === 'checking' ? 'Connecting...' : connection === 'unexpected' ? 'Unexpected response' : 'Backend offline';

  return <div className="pm-page"><div className="pm-window">
    <aside className="pm-rail">
      <div><div className="pm-brand"><div className="pm-mark">*</div><div><b>PolyglotMesh</b><small>GRAALVM RUNTIME STUDIO</small></div></div>
        <div className="pm-nav-label">PROJECT WINDOWS (5)</div><nav className="pm-nav" aria-label="Project windows">
          {windows.map((item, i) => <button key={item.key} className={active === item.key ? 'active' : ''} onClick={() => navigate(item.key)}><span className="pm-nav-icon">{item.icon}</span><span>{i + 1}. {item.title}</span></button>)}
        </nav>
        <section className="pm-rail-status"><div><b>Polyglot Runtime</b><span className={`pm-pill ${runtimeState}`}>{runtimeLabel}</span></div><p>Java host <strong>{capabilities?.hostJavaVersion ?? '--'}</strong></p>{runtimeError && <p className="pm-rail-error">{runtimeError}</p>}{['JavaScript','Python','Ruby'].map((name, i) => {const cap = language(['js','python','ruby'][i]); return <p key={name}>{name}<strong className={cap?.status === 'AVAILABLE' ? 'ok' : ''}>{languageAvailabilityLabel(cap?.status, runtimeState)}</strong></p>})}</section>
      </div>
      <div className="pm-profile"><div className="pm-avatar">VS</div><div><b>Veera Shiva Kumar</b><small>Associate L1 | Java Intern</small></div><footer>INFOTACT SOLUTIONS <strong>ITS/JD/1350</strong></footer></div>
    </aside>
    <main className="pm-main"><header className="pm-header"><div><small>WINDOW 0{windows.findIndex(x => x.key === active) + 1} / 05</small><h1>{windowTitles[windows.findIndex(x => x.key === active)]}</h1></div><div className={`pm-health ${connection}`}><i />{backendLabel}<button onClick={() => {void checkConnection(); void checkRuntime();}} disabled={connection === 'checking' || runtimeState === 'checking'} aria-label="Refresh backend and runtime">R</button></div></header>
      <div key={active} className={`pm-screen pm-slide-${direction}`}>
        {active === 'hub' && <>
          <section className="pm-hero">
            <div className="pm-crystal-area">
              <Suspense fallback={<div className="pm-crystal-loading" role="status" aria-live="polite"><div className="pm-crystal" aria-hidden="true"/><span>Loading polyglot core</span></div>}>
                <CrystalCanvas pulseKey={crystalPulse}/>
              </Suspense>
              <small>TOUCH, DRAG, OR CLICK THE 3D POLYGLOT CORE</small>
            </div>
            <div className="pm-hero-copy">
              <span className="pm-eyebrow">DEVELOPER RUNTIME STUDIO</span>
              <h2>Welcome, shiva!</h2>
              <p>One host. Multiple languages. A single connected workspace.</p>
              <div className="pm-statusline"><span className={connection}>{connection === 'connected' ? '*' : 'o'} {backendLabel}</span><span>{checkedAt ? `Checked ${checkedAt}` : detail}</span></div>
              <div className="pm-hub-actions"><button className="pm-primary" onClick={() => navigate('ide')}>Open Polyglot IDE <b>{'>'}</b></button><button className="pm-secondary" onClick={() => {void checkConnection(); void checkRuntime();}} disabled={runtimeState === 'checking'}>Refresh runtime</button></div>
            </div>
          </section>
          <section className="pm-panel pm-capabilities" aria-label="Live runtime capabilities">
            <div className="pm-section-heading"><div><span className="pm-eyebrow">LIVE BACKEND RUNTIME</span><h2>Runtime capabilities</h2></div></div>
            <RuntimeCapabilitiesPanel state={runtimeState} capabilities={capabilities} error={runtimeError} onRetry={() => void checkRuntime()}/>
          </section>
          <HubLaunchTiles onNavigate={navigate}/>
          <section className="pm-dispatch pm-tilt-card">
            <div className="pm-dispatch-label"><span className="pm-eyebrow">QUICK COMMAND DISPATCH</span><p>Load a JavaScript snippet into the execution workspace.</p></div>
            <div className="pm-dispatch-row"><input aria-label="Quick command source" value={quickCode} onChange={(event) => setQuickCode(event.target.value)} onKeyDown={(event) => { if (event.key === 'Enter') { setDispatchedLanguage('javascript'); setDispatchedCode(quickCode); navigate('ide'); } }}/><button className="pm-primary" onClick={() => { setDispatchedLanguage('javascript'); setDispatchedCode(quickCode); navigate('ide'); }}>OPEN IN IDE</button></div>
          </section>
        </>}
        {active === 'ide' && <div className="pm-page-panel pm-tilt-card"><div className="pm-section-heading"><div><span className="pm-eyebrow">JAVA HOST | ISOLATED GUESTS</span><h2>Polyglot IDE</h2></div><span className="pm-pill ready">API EXECUTION</span></div><p className="pm-copy">Edit JavaScript, Python, or Ruby source and run it only when its isolated worker reports available. Java remains the host language.</p><StudioCanvas initialCode={dispatchedCode} initialLanguage={dispatchedLanguage} availableLanguages={capabilities?.languages.filter((item) => item.status === 'AVAILABLE').map((item) => item.id) ?? []}/></div>}
        {active === 'security' && <><section className="pm-page-panel pm-tilt-card"><div className="pm-section-heading"><div><span className="pm-eyebrow">EXECUTION BOUNDARIES</span><h2>Sandbox Isolation</h2></div><span className="pm-pill ready">DOCKER DEFAULT</span></div><p className="pm-copy">The production execution provider starts a one-shot Docker worker. The API process's in-process GraalVM context is a separate development option and does not provide an OS isolation boundary.</p><div className="pm-flow"><div><span>01</span><b>Spring API</b><small>Validates request | 20s deadline</small></div><i>{'>'}</i><div><span>02</span><b>Docker worker</b><small>One-shot container | no network</small></div><i>{'>'}</i><div><span>03</span><b>Isolated guest runtime</b><small>Language-specific worker (JavaScript, Python, or Ruby)</small></div></div><div className="pm-policy-grid">{[['Read-only root filesystem','Configured on Docker worker'],['Non-root user (UID 65534)','Configured on Docker worker'],['Dropped Linux capabilities','Configured on Docker worker'],['No-new-privileges','Configured on Docker worker'],['Memory / CPU / process limits','128 MiB | 0.5 CPU | 32 PIDs'],['Temporary filesystems','16 MiB /tmp; JavaScript-only 32 MiB cache'],['Network access','Docker network disabled'],['Timeout handling','20 second worker deadline']].map(([a,b])=><article key={a}><span className="pm-check">OK</span><div><b>{a}</b><small>{b}</small></div></article>)}</div><div className="pm-warning"><b>Two different boundaries</b><p>Docker mode supplies a separate OS process and container controls. <code>EXECUTION_PROVIDER=in-process</code> only restricts a GraalVM Context; it is not equivalent to Docker isolation.</p></div><p className="pm-honest-note">Configuration details are documented in docs/architecture.md.</p></section>
          <section className="pm-page-panel pm-tilt-card"><div className="pm-section-heading"><div><span className="pm-eyebrow">POLICY VIEW</span><h2>Host access controls</h2></div></div><div className="pm-policy-controls">{[['Host filesystem I/O','No host mounts; Python may read files baked into its image'],['Outbound network sockets','Docker worker network is disabled']].map(([name, status])=><div key={name} className="pm-toggle-row"><span><b>{name}</b><small>{status}</small></span><span className="pm-switch on">RESTRICTED</span></div>)}</div><p className="pm-honest-note">These are read-only architecture annotations from the current implementation. They do not change runtime security configuration.</p></section></>}
        {active === 'benchmark' && <section className="pm-page-panel pm-tilt-card"><div className="pm-section-heading"><div><span className="pm-eyebrow">MEASUREMENTS</span><h2>Zero-Copy Audit</h2></div><span className={`pm-pill ${benchmark ? 'ready' : 'unavailable'}`}>{benchmark ? 'MEASURED' : 'NOT MEASURED'}</span></div><div className="pm-audit-art"><div className="pm-data-node">Java<br/><small>host object</small></div><div className="pm-dashed-arrow">-&gt;<small>measured latency, not copying</small></div><div className="pm-data-node purple">Guest<br/><small>runtime provider</small></div></div><div className="pm-warning"><b>Zero-copy proof remains unavailable</b><p>Latency is measured only. The demonstration does not claim that Java and GraalPy share memory without bridge or serialization cost.</p></div><button className="pm-primary" type="button" disabled={benchmarkLoading} onClick={() => void loadBenchmark()}>{benchmarkLoading ? 'MEASURING...' : 'RUN REAL COMPARISON'}</button>{benchmarkError && <p role="alert">{benchmarkError}</p>}<BenchmarkResults benchmark={benchmark}/><p className="pm-honest-note">{benchmark?.methodology ?? 'The API compares equivalent JavaScript operations only when the benchmark is run.'}</p></section>}
        {active === 'database' && <DatabaseIntegration onOpenIde={() => navigate('ide')} onLoadScript={(language, code) => { setDispatchedLanguage(language); setDispatchedCode(code); navigate('ide'); }}/>}
      </div>
      <footer className="pm-footer"><span>POLYGLOTMESH <i/> GRAALVM RUNTIME STUDIO</span><span>DAY 10 | MID-REVIEW WORKSPACE <b>*</b></span></footer>
    </main>
  </div></div>;
}


function HubLaunchTiles({ onNavigate }: { onNavigate: (key: WindowKey) => void }) {
  const cards: { key: WindowKey; title: string; description: string; icon: string; tone: string }[] = [
    { key: 'ide', title: 'Polyglot IDE', description: 'Edit and execute JavaScript through the backend API.', icon: '</>', tone: 'indigo' },
    { key: 'security', title: 'Sandbox Isolation', description: 'Inspect the configured Docker execution boundary.', icon: 'S', tone: 'emerald' },
    { key: 'benchmark', title: 'Zero-Copy Audit', description: 'Review what has and has not been measured.', icon: '0', tone: 'orange' },
    { key: 'database', title: 'Database Integration', description: 'Inspect the MongoDB to host to guest flow.', icon: 'DB', tone: 'sky' },
  ];
  return <div className="pm-hub-cards">{cards.map((card) => <button type="button" key={card.key} className={`pm-launch-card pm-tilt-card ${card.tone}`} onClick={() => onNavigate(card.key)}><span className="pm-launch-icon">{card.icon}</span><b>{card.title}</b><small>{card.description}</small><span className="pm-launch-arrow">OPEN WINDOW</span></button>)}</div>;
}

function BenchmarkResults({ benchmark }: { benchmark?: BenchmarkReport }) {
  if (!benchmark) return <p className="pm-honest-note">No benchmark result has been requested yet.</p>;
  const renderSample = (title: string, sample: BenchmarkSample) => <article><small>{title}</small><b>{sample.status}</b>{sample.diagnostic && <p>{sample.diagnostic}</p>}<MetricLine label="Total median" value={sample.totalRequest?.medianMs}/><MetricLine label="Total p95" value={sample.totalRequest?.p95Ms}/><MetricLine label="Guest median" value={sample.guestExecution?.medianMs}/><MetricLine label="Cold total" value={sample.coldStartMs}/><MetricLine label="Cold guest" value={sample.coldGuestExecutionMs}/></article>;
  return <>
    <p className="pm-honest-note">{benchmark.warmupIterations} warm-up iterations · {benchmark.measuredIterations} measured iterations · operation <code>{benchmark.operation}</code></p>
    <div className="pm-metric-grid">{renderSample('In-process GraalVM', benchmark.inProcess)}{renderSample('Docker worker', benchmark.dockerWorker)}{renderSample('Loopback HTTP baseline', benchmark.traditionalRest)}</div>
  </>;
}

function MetricLine({ label, value }: { label: string; value?: number | null }) {
  return <p>{label}: <b>{value == null ? 'N/A' : `${value.toFixed(2)} ms`}</b></p>;
}
