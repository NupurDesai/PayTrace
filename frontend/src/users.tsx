import { FormEvent, useState } from 'react';
import { Props, request, useApi } from './api';

type User = { id: number; username: string; role: string };

export function Users(p: Props) {
  const [version, setVersion] = useState(0);
  const [message, setMessage] = useState('');
  const { data, error } = useApi<User[]>(`/api/users?v=${version}`, p);
  async function add(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    const form = e.currentTarget;
    try {
      await request('/api/users', p, 'POST', Object.fromEntries(new FormData(form)));
      form.reset();
      setMessage('User added.');
      setVersion(version + 1);
    } catch { setMessage('Not added. The name may be taken or too short.'); }
  }
  if (error) return <p role="alert">Only admins can manage users.</p>;
  return (
    <>
      <h2>User management</h2>
      <form className="filters" onSubmit={add}>
        <label>Username<input name="username" required minLength={3} pattern="[a-z0-9._\-]+" /></label>
        <label>Password (10+)<input name="password" type="password" required minLength={10} /></label>
        <label>Role<select name="role" defaultValue="VIEWER">
          {['VIEWER', 'ANALYST', 'OPERATIONS_MANAGER', 'ADMIN'].map(r => <option key={r}>{r}</option>)}
        </select></label>
        <button>Add user</button>
      </form>
      <p role="status">{message}</p>
      <ul>{data?.map(u => <li key={u.id}>{u.username}: {u.role}</li>)}</ul>
    </>
  );
}
