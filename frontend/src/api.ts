import { useEffect, useState } from 'react';

export type Session = { token: string; username: string; role: string };
export type Props = { s: Session; logout: () => void };

export async function request(url: string, { s, logout }: Props, method = 'GET', body?: object) {
  const r = await fetch(url, { method, body: body && JSON.stringify(body),
    headers: { Authorization: `Bearer ${s.token}`, 'Content-Type': 'application/json' } });
  if (r.status === 401) logout();
  if (!r.ok) throw new Error(String(r.status));
  return r;
}

export function useApi<T>(url: string, p: Props) {
  const [state, setState] = useState<{ url?: string; data?: T; error: string }>({ error: '' });
  useEffect(() => {
    let active = true;
    request(url, p)
      .then(r => r.json())
      .then(data => active && setState({ url, data, error: '' }))
      .catch(() => active && setState({ url, error: 'Could not load data. Refresh to try again.' }));
    return () => { active = false; };
  }, [url]);
  return state.url === url ? state : { data: undefined, error: '' };
}
