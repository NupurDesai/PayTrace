import { useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { Props, request, useApi } from './api';

type Run = { id: number; startedAt: string; triggeredBy: string; total: number; matched: number;
  mismatched: number; missing: number; autoResolved: number; manualReview: number };
type Result = { id: number; transactionId: number; outcome: string; reason: string };

const columns: [keyof Run, string][] = [['total', 'Processed'], ['matched', 'Matched'],
  ['mismatched', 'Mismatched'], ['missing', 'Missing'], ['autoResolved', 'Auto-resolved'],
  ['manualReview', 'Manual review']];

export function Reconciliation(p: Props) {
  const { data, error } = useApi<Run[]>('/api/reconciliation/runs', p);
  const [busy, setBusy] = useState(false);
  const [failed, setFailed] = useState('');
  const go = useNavigate();
  async function start() {
    setBusy(true);
    setFailed('');
    try {
      const run = await (await request('/api/reconciliation/run', p, 'POST')).json();
      go(`/reconciliation/${run.id}`);
    } catch { setFailed('Reconciliation failed. Try again.'); setBusy(false); }
  }
  const allowed = ['ADMIN', 'OPERATIONS_MANAGER'].includes(p.s.role);
  return (
    <>
      <h2>Reconciliation</h2>
      {allowed ? <p><button onClick={start} disabled={busy}>{busy ? 'Running…' : 'Run reconciliation'}</button></p>
        : <p>Only admins and operations managers can start a run.</p>}
      <p role="alert">{error || failed}</p>
      {!data ? !error && <p>Loading…</p> : !data.length ? <p>No runs yet.</p> : (
        <div className="scroll"><table>
          <thead><tr><th>Run</th><th>Started</th><th>By</th>{columns.map(([, l]) => <th key={l}>{l}</th>)}</tr></thead>
          <tbody>{data.map(r => (
            <tr key={r.id}>
              <td><Link to={`/reconciliation/${r.id}`}>#{r.id}</Link></td>
              <td>{new Date(r.startedAt).toLocaleString('en-IN')}</td><td>{r.triggeredBy}</td>
              {columns.map(([k]) => <td key={k}>{r[k]}</td>)}
            </tr>
          ))}</tbody>
        </table></div>
      )}
    </>
  );
}

export function RunDetail(p: Props) {
  const { id } = useParams();
  const { data, error } = useApi<{ run: Run; results: Result[] }>(`/api/reconciliation/runs/${id}`, p);
  const [only, setOnly] = useState('');
  if (error) return <p role="alert">{error}</p>;
  if (!data) return <p>Loading…</p>;
  return (
    <>
      <Link to="/reconciliation">← All runs</Link>
      <h2>Run #{data.run.id}</h2>
      <div className="cards">{columns.map(([k, l]) => <div key={k}>{l}<strong>{data.run[k]}</strong></div>)}</div>
      <p><label>Outcome <select value={only} onChange={e => setOnly(e.target.value)}>
        <option value="">All</option>
        {['MATCHED', 'AWAITING', 'AUTO_RESOLVED', 'MANUAL_REVIEW'].map(o => <option key={o}>{o}</option>)}
      </select></label></p>
      <div className="scroll"><table>
        <thead><tr><th>Transaction</th><th>Outcome</th><th>Why</th></tr></thead>
        <tbody>{data.results.filter(r => !only || r.outcome === only).map(r => (
          <tr key={r.id}><td><Link to={`/transactions/${r.transactionId}`}>{r.transactionId}</Link></td>
            <td>{r.outcome}</td><td>{r.reason}</td></tr>
        ))}</tbody>
      </table></div>
    </>
  );
}
