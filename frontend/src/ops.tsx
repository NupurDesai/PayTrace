import { useState } from 'react';
import { Link } from 'react-router-dom';
import { Props, request, useApi } from './api';

type Case = { id: number; transactionId: number; severity: string; description: string; status: string;
  assignee?: string; notes?: string; createdAt: string; resolvedAt?: string };
type Comment = { author: string; body: string; createdAt: string };
type Settlement = { status: string; outstanding: number; row: { id: number; transactionId: number;
  reference: string; expected: number; actual?: number; dueDate: string; settledDate?: string } };
const next: Record<string, string[]> = { OPEN: ['INVESTIGATING'], INVESTIGATING: ['PENDING_APPROVAL'],
  PENDING_APPROVAL: ['INVESTIGATING', 'RESOLVED'], RESOLVED: ['CLOSED'], CLOSED: [] };

function CaseCard({ c, p, reload }: { c: Case; p: Props; reload: () => void }) {
  const [text, setText] = useState('');
  const [error, setError] = useState('');
  const history = useApi<Comment[]>(`/api/exceptions/${c.id}/comments`, p);
  async function send(path: string, method: string, body: object) {
    try {
      await request(`/api/exceptions/${c.id}/${path}`, p, method, body);
      reload();
    } catch { setError('Not saved. Check your role, the notes and the username.'); }
  }
  return (
    <section>
      <h3>Case #{c.id}: {c.status}</h3>
      <p>{c.description} · <Link to={`/transactions/${c.transactionId}`}>View transaction</Link></p>
      <p>Assigned: {c.assignee ?? 'nobody'} · Notes: {c.notes ?? 'none'}</p>
      <ul>{history.data?.map((h, i) => <li key={i}>{h.author}: {h.body}</li>)}</ul>
      {p.s.role !== 'VIEWER' && <>
        <input aria-label="Comment, notes or username" placeholder="Comment, notes or username"
          value={text} onChange={e => setText(e.target.value)} />
        <p>
          <button onClick={() => send('comments', 'POST', { text })}>Comment</button>
          <button onClick={() => send('assign', 'POST', { text })}>Assign to username</button>
          {next[c.status].map(status => (
            <button key={status} onClick={() => send('status', 'PATCH', { status, text })}>Move to {status}</button>
          ))}
        </p>
      </>}
      <p role="alert">{error}</p>
    </section>
  );
}

export function Exceptions(p: Props) {
  const [version, setVersion] = useState(0);
  const [status, setStatus] = useState('');
  const [severity, setSeverity] = useState('');
  const [open, setOpen] = useState<number>();
  const { data, error } = useApi<Case[]>(`/api/exceptions?v=${version}`, p);
  if (error) return <p role="alert">{error}</p>;
  if (!data) return <p>Loading…</p>;
  const done = data.filter(c => c.resolvedAt);
  const hours = done.reduce((n, c) => n + Date.parse(c.resolvedAt!) - Date.parse(c.createdAt), 0)
    / (done.length || 1) / 3600000;
  const rows = data.filter(c => (!status || c.status === status) && (!severity || c.severity === severity));
  const chosen = data.find(c => c.id === open);
  const select = (label: string, value: string, set: (v: string) => void, options: string[]) => (
    <label>{label} <select value={value} onChange={e => set(e.target.value)}>
      <option value="">All</option>{options.map(o => <option key={o}>{o}</option>)}
    </select></label>
  );
  return (
    <>
      <h2>Exceptions</h2>
      <p>Unresolved: {data.length - data.filter(c => ['RESOLVED', 'CLOSED'].includes(c.status)).length}
        {' '}· Average resolution: {done.length ? `${hours.toFixed(1)} hours` : 'no resolved cases yet'}</p>
      <p>{select('Status', status, setStatus, Object.keys(next))}{' '}
        {select('Severity', severity, setSeverity, ['CRITICAL', 'HIGH', 'MEDIUM'])}</p>
      {chosen && <CaseCard key={`${chosen.id}-${version}`} c={chosen} p={p} reload={() => setVersion(version + 1)} />}
      {!rows.length ? <p>No cases. Run reconciliation to detect problems.</p> : (
        <div className="scroll"><table>
          <thead><tr><th>Case</th><th>Severity</th><th>Status</th><th>Problem</th></tr></thead>
          <tbody>{rows.map(c => (
            <tr key={c.id}><td><button className="link" onClick={() => setOpen(c.id)}>#{c.id}</button></td>
              <td>{c.severity}</td><td>{c.status}</td><td>{c.description}</td></tr>
          ))}</tbody>
        </table></div>
      )}
    </>
  );
}

export function Settlements(p: Props) {
  const { data, error } = useApi<Settlement[]>('/api/settlements', p);
  if (error) return <p role="alert">{error}</p>;
  if (!data) return <p>Loading…</p>;
  const counts: Record<string, number> = {};
  data.forEach(s => { counts[s.status] = (counts[s.status] ?? 0) + 1; });
  return (
    <>
      <h2>Settlement monitoring</h2>
      <p>A successful payment is not yet settled money. Settlement is tracked separately; all data is simulated.</p>
      <div className="cards">{Object.entries(counts).map(([k, v]) => <div key={k}>{k}<strong>{v}</strong></div>)}</div>
      <div className="scroll"><table>
        <thead><tr><th>Reference</th><th>Expected</th><th>Actual</th><th>Outstanding</th><th>Due</th><th>Status</th></tr></thead>
        <tbody>{data.map(({ row: r, status, outstanding }) => (
          <tr key={r.id}><td><Link to={`/transactions/${r.transactionId}`}>{r.reference}</Link></td>
            <td>{r.expected}</td><td>{r.actual ?? '—'}</td><td>{outstanding}</td><td>{r.dueDate}</td><td>{status}</td></tr>
        ))}</tbody>
      </table></div>
    </>
  );
}
