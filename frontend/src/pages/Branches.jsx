import React, { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { apiFetch } from '../api.js';
import { Form, Panel, askConfirm, send, useLive } from '../ui.jsx';

const count = (n, one, many) => `${n} ${n === 1 ? one : many}`;

const detailFields = (b = {}) => [
  { name: 'name', label: 'Branch name', required: true, default: b.name, placeholder: 'e.g. Pune Camp' },
  { name: 'city', label: 'City', required: true, default: b.city, placeholder: 'e.g. Pune' },
  {
    name: 'ifscCode', label: 'IFSC code', required: true, default: b.ifscCode || 'NOVA0', pattern: '[Nn][Oo][Vv][Aa]0[A-Za-z0-9]{6}',
    help: b.customerCount > 0 ? "Can't change while the branch has customers, because people use it to pay them." : 'NOVA0 followed by 6 letters or digits, e.g. NOVA0001002. Each branch needs its own.'
  },
  { name: 'address', label: 'Address', default: b.address || '' }
];
const toBody = (v) => ({ ...v, ifscCode: v.ifscCode.trim().toUpperCase() });

/** The admin's list of branches. Employees are placed in a branch on the Employees page. */
export function BranchesPage({ run, notify }) {
  const navigate = useNavigate();
  const [branches, setBranches] = useState(null);
  const [open, setOpen] = useState(null); // 'new', or the id of the branch being edited
  const load = () => run(() => apiFetch('/api/branches')).then((d) => d && setBranches(d));
  useEffect(() => { load(); }, []);
  useLive(() => { apiFetch('/api/branches').then((d) => d && setBranches(d)).catch(() => {}); });

  const save = async (url, method, body, message) => {
    const res = await run(() => send(url, body, method));
    if (res) { notify(message(res)); setOpen(null); await load(); }
    return res;
  };

  const setActive = async (b, active) => {
    if (!active && !(await askConfirm(`${b.name} will take no new customers or employees.`, { confirmLabel: 'Close branch' }))) return;
    await save(`/api/branches/${b.id}`, 'PUT', { name: b.name, city: b.city, address: b.address, ifscCode: b.ifscCode, active },
      (r) => `${r.name} is now ${active ? 'open' : 'closed'}`);
  };

  return (
    <>
      <Panel title="Your branches" subtitle="Customers choose one of the open branches when they register."
        actions={open !== 'new' && <button type="button" className="btn" onClick={() => setOpen('new')}>+ Add branch</button>}>
        {open === 'new' && (
          <div className="branch-form">
            <Form
              submitLabel="Add branch"
              tone="success"
              fields={detailFields()}
              extra={<button type="button" className="btn ghost" onClick={() => setOpen(null)}>Cancel</button>}
              onSubmit={(v) => save('/api/branches', 'POST', toBody(v), (r) => `${r.name} added. Next, add its employees.`)}
            />
          </div>
        )}
        {!branches && <span className="muted">Loading…</span>}
      </Panel>
      {(branches || []).map((b) => (
        <Panel key={b.id} title={b.name} subtitle={[b.city, b.address].filter(Boolean).join(' · ')} actions={<span className={`badge ${b.active ? 'ok' : 'bad'}`}>{b.active ? 'Open' : 'Closed'}</span>}>
          <dl className="kv">
            <dt>IFSC code</dt><dd><code>{b.ifscCode}</code></dd>
            <dt>Branch Manager</dt>
            <dd>{b.managerNames.join(', ') || <span className="badge warn">None yet</span>}</dd>
            <dt>Size</dt><dd>{count(b.customerCount, 'customer', 'customers')} · {count(b.employeeCount, 'employee', 'employees')}</dd>
          </dl>
          {b.active && b.managerNames.length === 0 && (
            <p className="muted small" style={{ marginTop: '0.6rem' }}>Without a Branch Manager, nobody can approve this branch's loans, claims and transfers above the staff limits.</p>
          )}
          <div className="row branch-actions">
            {b.active && <button type="button" className="btn ghost sm" onClick={() => navigate(`/employees?tab=new&branch=${b.id}`)}>+ Add employee</button>}
            <button type="button" className="btn ghost sm" onClick={() => navigate(`/employees?branch=${b.id}`)}>See employees</button>
            <button type="button" className="btn ghost sm" onClick={() => setOpen(open === b.id ? null : b.id)}>{open === b.id ? 'Cancel' : 'Edit details'}</button>
            <button type="button" className="btn ghost sm" onClick={() => setActive(b, !b.active)}>{b.active ? 'Close branch' : 'Reopen branch'}</button>
          </div>
          {open === b.id && (
            <div className="branch-form">
              <Form
                submitLabel="Save changes"
                fields={detailFields(b)}
                onSubmit={(v) => save(`/api/branches/${b.id}`, 'PUT', toBody(v), (r) => `${r.name} saved`)}
              />
            </div>
          )}
        </Panel>
      ))}
    </>
  );
}
