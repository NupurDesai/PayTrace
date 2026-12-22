import { useEffect, useState, FormEvent } from 'react';
import { createRoot } from 'react-dom/client';
import { BrowserRouter, NavLink, Route, Routes, Navigate } from 'react-router-dom';
import { Bar, BarChart, Line, LineChart, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts';
import './style.css';
import { Props, Session, useApi } from './api';
import { Transactions, TransactionDetail } from './transactions';
import { Reconciliation, RunDetail } from './reconciliation';
import { Exceptions, Settlements } from './ops';
import { Reports, Audit } from './reports';
import { Users } from './users';

type Summary = { total: number; inrAmount: number; byStatus: Record<string, number> };
type Day = { date: string; count: number };
type Txn = { id: number; externalRef: string; amount: number; currency: string; status: string };

function Login({ onLogin }: { onLogin: (s: Session) => void }) {
  const [error, setError] = useState('');
  async function submit(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    const body = JSON.stringify(Object.fromEntries(new FormData(e.currentTarget)));
    const r = await fetch('/api/auth/login', {
      method: 'POST', headers: { 'Content-Type': 'application/json' }, body,
    }).catch(() => null);
    if (r?.ok) onLogin(await r.json());
    else setError(r?.status === 401 ? 'Wrong username or password.' : 'Server unavailable.');
  }
  return (
    <form className="login" onSubmit={submit}>
      <h1>PayTrace</h1>
      <p>Demo environment. All data is simulated.</p>
      <label>Username<input name="username" required /></label>
      <label>Password<input name="password" type="password" required /></label>
      <button>Sign in</button>
      <p role="alert">{error}</p>
    </form>
  );
}


function Table({ rows }: { rows: Txn[] }) {
  if (!rows.length) return <p>No transactions yet.</p>;
  return (
    <div className="scroll"><table>
      <thead><tr><th>Reference</th><th>Amount</th><th>Status</th></tr></thead>
      <tbody>{rows.map(t => (
        <tr key={t.id}><td><NavLink to={`/transactions/${t.id}`}>{t.externalRef}</NavLink></td><td>{t.currency} {t.amount.toLocaleString('en-IN')}</td>
          <td className={t.status}>{t.status}</td></tr>
      ))}</tbody>
    </table></div>
  );
}

function Overview(p: Props) {
  const sum = useApi<Summary>('/api/dashboard/summary', p);
  const days = useApi<Day[]>('/api/dashboard/trends', p);
  const recent = useApi<{ items: Txn[] }>('/api/transactions?size=8', p);
  const error = sum.error || days.error || recent.error;
  if (error) return <p role="alert">{error}</p>;
  if (!sum.data || !days.data || !recent.data) return <p>Loading…</p>;
  const { total, inrAmount, byStatus } = sum.data;
  const cards = [['Transactions', total], ['INR amount', '₹' + inrAmount.toLocaleString('en-IN')],
    ['Successful', byStatus.SUCCESS ?? 0], ['Failed', byStatus.FAILED ?? 0],
    ['Pending', byStatus.PENDING ?? 0], ['Inconsistent', byStatus.INCONSISTENT ?? 0]];
  const statuses = Object.entries(byStatus).map(([status, count]) => ({ status, count }));
  return (
    <>
      <h2>Overview</h2>
      <div className="cards">{cards.map(([k, v]) => <div key={k}>{k}<strong>{v}</strong></div>)}</div>
      <div className="charts">
        <section><h3>Daily volume (UTC)</h3><ResponsiveContainer height={220}>
          <LineChart data={days.data}><XAxis dataKey="date" /><YAxis /><Tooltip />
            <Line dataKey="count" stroke="#2563eb" /></LineChart>
        </ResponsiveContainer></section>
        <section><h3>Payment status</h3><ResponsiveContainer height={220}>
          <BarChart data={statuses}><XAxis dataKey="status" /><YAxis /><Tooltip />
            <Bar dataKey="count" fill="#334e7d" /></BarChart>
        </ResponsiveContainer></section>
      </div>
      <h3>Recent transactions</h3>
      <Table rows={recent.data.items} />
    </>
  );
}

function App() {
  const [s, setS] = useState<Session | null>(() => JSON.parse(sessionStorage.getItem('s') ?? 'null'));
  const login = (v: Session) => { sessionStorage.setItem('s', JSON.stringify(v)); setS(v); };
  const logout = () => { sessionStorage.removeItem('s'); setS(null); };
  if (!s) return <Login onLogin={login} />;
  return (
    <div className="shell">
      <nav><b>PayTrace</b><NavLink to="/">Overview</NavLink><NavLink to="/transactions">Transactions</NavLink><NavLink to="/reconciliation">Reconciliation</NavLink><NavLink to="/exceptions">Exceptions</NavLink><NavLink to="/settlements">Settlements</NavLink><NavLink to="/reports">Reports</NavLink><NavLink to="/audit">Audit logs</NavLink>{s.role === 'ADMIN' && <NavLink to="/users">Users</NavLink>}</nav>
      <main>
        <header><span className="demo">DEMO</span><span>{s.username} ({s.role})</span>
          <button onClick={logout}>Log out</button></header>
        <Routes>
          <Route path="/" element={<Overview s={s} logout={logout} />} />
          <Route path="/transactions" element={<Transactions s={s} logout={logout} />} />
          <Route path="/transactions/:id" element={<TransactionDetail s={s} logout={logout} />} />
          <Route path="/reconciliation" element={<Reconciliation s={s} logout={logout} />} />
          <Route path="/reconciliation/:id" element={<RunDetail s={s} logout={logout} />} />
          <Route path="/exceptions" element={<Exceptions s={s} logout={logout} />} />
          <Route path="/settlements" element={<Settlements s={s} logout={logout} />} />
          <Route path="/reports" element={<Reports s={s} logout={logout} />} />
          <Route path="/audit" element={<Audit s={s} logout={logout} />} />
          <Route path="/users" element={<Users s={s} logout={logout} />} />
          <Route path="*" element={<Navigate to="/" />} />
        </Routes>
      </main>
    </div>
  );
}

createRoot(document.getElementById('root')!).render(<BrowserRouter><App /></BrowserRouter>);
