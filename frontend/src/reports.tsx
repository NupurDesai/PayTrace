import { Line, LineChart, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts';
import { Props, useApi } from './api';

type Row = Record<string, string | number | null>;

function Grid({ rows }: { rows: Row[] }) {
  if (!rows.length) return <p>Nothing recorded yet.</p>;
  const keys = Object.keys(rows[0]);
  return (
    <div className="scroll"><table>
      <thead><tr>{keys.map(k => <th key={k}>{k}</th>)}</tr></thead>
      <tbody>{rows.map((r, i) => <tr key={i}>{keys.map(k => <td key={k}>{r[k] ?? '—'}</td>)}</tr>)}</tbody>
    </table></div>
  );
}

export function Reports(p: Props) {
  const { data, error } = useApi<{ methods: Row[]; runs: Row[] }>('/api/reports', p);
  if (error) return <p role="alert">{error}</p>;
  if (!data) return <p>Loading…</p>;
  const csv = () => [Object.keys(data.methods[0] ?? {}), ...data.methods.map(r => Object.values(r))]
    .map(r => r.join(',')).join('\n');
  return (
    <>
      <h2>Analytics and reports</h2>
      <h3>By payment method</h3>
      <Grid rows={data.methods} />
      <p><a download="methods.csv" href={'data:text/csv,' + encodeURIComponent(csv())}>Download CSV</a></p>
      <h3>Matched percentage per reconciliation run</h3>
      {!data.runs.length ? <p>No runs yet.</p> : (
        <ResponsiveContainer height={240}>
          <LineChart data={data.runs}><XAxis dataKey="run" /><YAxis domain={[0, 100]} /><Tooltip />
            <Line dataKey="matchedPercent" stroke="#2563eb" /></LineChart>
        </ResponsiveContainer>
      )}
    </>
  );
}

export function Audit(p: Props) {
  const { data, error } = useApi<Row[]>('/api/audit-logs', p);
  if (error) return <p role="alert">Only admins and operations managers can view audit logs.</p>;
  return <><h2>Audit logs</h2>{data ? <Grid rows={data} /> : <p>Loading…</p>}</>;
}
