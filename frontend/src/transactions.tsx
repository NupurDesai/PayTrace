import { FormEvent, useState } from 'react';
import { Link, useParams, useSearchParams } from 'react-router-dom';
import { Props, request, useApi } from './api';

type Txn = { id: number; externalRef: string; amount: number; currency: string; method: string;
  status: string; reconciliationStatus: string; createdAt: string };
type Page = { items: Txn[]; page: number; size: number; total: number };
type Source = { source: string; status: string; amount: number; currency: string };
type Detail = { transaction: Txn; merchantRef: string; customerRef: string; records: Source[] };
type Entry = { detail: string; occurredAt: string };

const money = (c: string, n: number) => `${c} ${n.toLocaleString('en-IN')}`;
const time = (s: string) => new Date(s).toLocaleString('en-IN');

export function Transactions(p: Props) {
  const [params, setParams] = useSearchParams();
  const [exportError, setExportError] = useState('');
  const query = new URLSearchParams(params);
  const from = query.get('from'), to = query.get('to');
  if (from) query.set('from', `${from}T00:00:00Z`);
  if (to) query.set('to', `${to}T23:59:59.999Z`);
  const { data, error } = useApi<Page>(`/api/transactions?${query}`, p);
  const page = Number(params.get('page') ?? 0);

  function set(key: string, value: string) {
    const next = new URLSearchParams(params);
    next.set(key, value);
    if (key !== 'page') next.delete('page');
    setParams(next);
  }

  function filter(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    const next = new URLSearchParams();
    new FormData(e.currentTarget).forEach((v, k) => { if (v) next.set(k, String(v)); });
    const sort = params.get('sort');
    if (sort) next.set('sort', sort);
    setParams(next);
  }

  async function exportCsv() {
    setExportError('');
    try {
      const blob = await (await request(`/api/transactions/export?${query}`, p)).blob();
      const a = document.createElement('a');
      a.href = URL.createObjectURL(blob);
      a.download = 'transactions.csv';
      a.click();
      URL.revokeObjectURL(a.href);
    } catch { setExportError('Export failed. Try again.'); }
  }

  const input = (name: string, label: string, type = 'text') => (
    <label>{label}<input name={name} type={type} step="any" defaultValue={params.get(name) ?? ''} /></label>
  );
  const select = (name: string, label: string, options: string[]) => (
    <label>{label}<select name={name} defaultValue={params.get(name) ?? ''}>
      <option value="">All</option>{options.map(o => <option key={o}>{o}</option>)}
    </select></label>
  );
  const sortable = (field: string, label: string) => {
    const asc = params.get('sort') === `${field},asc`;
    return <th><button className="link" onClick={() => set('sort', `${field},${asc ? 'desc' : 'asc'}`)}>
      {label} ↕</button></th>;
  };

  return (
    <>
      <h2>Transactions</h2>
      <form className="filters" onSubmit={filter} key={params.toString()}>
        {input('q', 'ID or reference')}
        {select('status', 'Status', ['SUCCESS', 'FAILED', 'PENDING', 'INCONSISTENT'])}
        {select('method', 'Method', ['UPI', 'CARD', 'NET_BANKING', 'WALLET'])}
        {input('from', 'From (UTC)', 'date')}{input('to', 'To (UTC)', 'date')}
        {input('min', 'Min amount', 'number')}{input('max', 'Max amount', 'number')}
        <button>Apply</button>
        <button type="button" onClick={() => setParams({})}>Clear</button>
        <button type="button" onClick={exportCsv}>Export CSV</button>
      </form>
      <p role="alert">{error || exportError}</p>
      {!data ? !error && <p>Loading…</p> : !data.items.length ? <p>No transactions match.</p> : (
        <>
          <div className="scroll"><table>
            <thead><tr>{sortable('externalRef', 'Reference')}{sortable('amount', 'Amount')}
              <th>Method</th>{sortable('status', 'Status')}{sortable('createdAt', 'Time')}</tr></thead>
            <tbody>{data.items.map(t => (
              <tr key={t.id}>
                <td><Link to={`/transactions/${t.id}`}>{t.externalRef}</Link></td>
                <td>{money(t.currency, t.amount)}</td><td>{t.method}</td>
                <td className={t.status}>{t.status}</td><td>{time(t.createdAt)}</td>
              </tr>
            ))}</tbody>
          </table></div>
          <p>
            <button disabled={page === 0} onClick={() => set('page', String(page - 1))}>Previous</button>
            {' '}Page {page + 1} of {Math.ceil(data.total / data.size)} ({data.total} results){' '}
            <button disabled={(page + 1) * data.size >= data.total}
              onClick={() => set('page', String(page + 1))}>Next</button>
          </p>
        </>
      )}
    </>
  );
}

export function TransactionDetail(p: Props) {
  const { id } = useParams();
  const detail = useApi<Detail>(`/api/transactions/${id}`, p);
  const timeline = useApi<Entry[]>(`/api/transactions/${id}/timeline`, p);
  if (detail.error || timeline.error) return <p role="alert">{detail.error || timeline.error}</p>;
  if (!detail.data || !timeline.data) return <p>Loading…</p>;
  const { transaction: t, records, merchantRef, customerRef } = detail.data;
  return (
    <>
      <Link to="/transactions">← Transactions</Link>
      <h2>{t.externalRef}</h2>
      <p>{money(t.currency, t.amount)} by {t.method} · <span className={t.status}>{t.status}</span>
        {' '}· Reconciliation: {t.reconciliationStatus}</p>
      <p>Merchant {merchantRef} · Customer {customerRef} · {time(t.createdAt)}</p>
      <h3>Record comparison</h3>
      <div className="scroll"><table>
        <thead><tr><th>Source</th><th>Status</th><th>Amount</th></tr></thead>
        <tbody>{['BANK', 'GATEWAY', 'MERCHANT'].map(name => {
          const r = records.find(x => x.source === name);
          return <tr key={name}><td>{name}</td>
            <td className={r?.status ?? 'FAILED'}>{r?.status ?? 'MISSING'}</td>
            <td>{r ? money(r.currency, r.amount) : '—'}</td></tr>;
        })}</tbody>
      </table></div>
      {['ADMIN', 'OPERATIONS_MANAGER'].includes(p.s.role) && records.filter(r => r.status === 'PENDING').map(r => (
        <button key={r.source} onClick={() => request('/api/events/confirmations', p, 'POST',
          { eventId: crypto.randomUUID(), transactionId: t.id, source: r.source, status: 'SUCCESS' })
          .then(() => setTimeout(() => window.location.reload(), 2000))
          .catch(() => window.alert('Event not sent. Check that Kafka is running.'))}>
          Send {r.source} success event</button>
      ))}
      <h3>Timeline</h3>
      <ol>{timeline.data.map((e, i) => <li key={i}>{e.detail} <small>{time(e.occurredAt)}</small></li>)}</ol>
    </>
  );
}
