import React, { useEffect, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { apiFetch, fmtWhole } from '../api.js';
import { Form, Panel, Status, askConfirm, send, usePaged } from '../ui.jsx';

/** What each permission lets an employee do, in plain words. The admin sees permissions as "jobs". */
export const PERMISSION_INFO = {
  MANAGE_CUSTOMERS: ['Customers', 'Add, edit and remove customer profiles'],
  MANAGE_ACCOUNTS: ['Accounts', 'Open accounts, add joint holders, freeze or close accounts, cheques and lockers'],
  PROCESS_TRANSACTIONS: ['Cash & payments', 'Counter deposits and withdrawals, settle transfers to other banks, submit high-value transfers'],
  MANAGE_LOANS: ['Loans', 'Approve or reject loan applications'],
  MANAGE_INVESTMENTS: ['Investments', 'View and oversee FDs, RDs, SIPs and SWPs'],
  MANAGE_INSURANCE: ['Insurance', 'Review insurance claims and oversee policies'],
  MANAGE_CARDS: ['Cards', 'Block and unblock debit and credit cards'],
  MANAGE_SUPPORT: ['Support', 'Resolve customer tickets and disputes'],
  CHECKER: ['Second approval', 'Approve or reject requests waiting for a second person, such as high-value transfers'],
  VIEW_REPORTS: ['Reports', 'See the branch\'s totals on the dashboard'],
  PROPOSE_RATES: ['Propose rates', 'Suggest a new interest rate, which then needs approval'],
  APPROVE_RATES: ['Approve rates', 'Approve or reject proposed interest rate changes']
};
const permLabel = (p) => PERMISSION_INFO[p]?.[0] || String(p).toLowerCase().replace(/_/g, ' ');
const permList = (perms) => perms.map(permLabel).join(', ');

const JOB_GROUPS = [
  ['Customers & everyday banking', ['MANAGE_CUSTOMERS', 'MANAGE_ACCOUNTS', 'PROCESS_TRANSACTIONS', 'MANAGE_CARDS', 'MANAGE_SUPPORT']],
  ['Loans, investments & insurance', ['MANAGE_LOANS', 'MANAGE_INVESTMENTS', 'MANAGE_INSURANCE']],
  ['Approvals, rates & reports', ['CHECKER', 'PROPOSE_RATES', 'APPROVE_RATES', 'VIEW_REPORTS']]
];

/** Groups the server's permissions for display. Any the page doesn't know yet go under "Other jobs". */
function groupJobs(perms) {
  const known = JOB_GROUPS.flatMap(([, jobs]) => jobs);
  return [...JOB_GROUPS, ['Other jobs', perms.filter((p) => !known.includes(p))]]
    .map(([title, jobs]) => [title, jobs.filter((p) => perms.includes(p))])
    .filter(([, jobs]) => jobs.length > 0);
}

/** Which of a role's approval limits applies to a job. */
const LIMIT_FIELD = { MANAGE_LOANS: 'loanApprovalLimit', MANAGE_INSURANCE: 'claimApprovalLimit', CHECKER: 'checkerApprovalLimit' };
const limitText = (v) => (v == null ? 'No limit' : `Up to ${fmtWhole(v)}`);

const ROLE_DEPARTMENT = {
  BRANCH_MANAGER: 'Branch Management',
  OPERATIONS_MANAGER: 'Operations',
  LOAN_OFFICER: 'Credit & Loans',
  RELATIONSHIP_MANAGER: 'Wealth & Insurance',
  CUSTOMER_SERVICE_OFFICER: 'Customer Service',
  TREASURY_OFFICER: 'Treasury',
  TELLER: 'Retail Banking'
};

/** Departments a bank employee can belong to. */
export const DEPARTMENTS = [
  'Branch Management', 'Operations', 'Retail Banking', 'Cash & Teller Services', 'Credit & Loans',
  'Wealth & Insurance', 'Customer Service', 'Cards & Payments', 'Treasury', 'Compliance & Risk'
];
const departmentOptions = (current) => (current && !DEPARTMENTS.includes(current) ? [...DEPARTMENTS, current] : DEPARTMENTS);

const initials = (name = '') => name.split(/\s+/).filter(Boolean).slice(0, 2).map((w) => w[0].toUpperCase()).join('') || '?';

const without = (list, other) => list.filter((x) => !other.includes(x));
const sameSet = (a, b) => a.length === b.length && without(a, b).length === 0;

/* ---------------------------- Shared blocks ---------------------------- */

/** Every role as a block to pick from. */
function RolePicker({ roles, value, onPick }) {
  return (
    <div className="pick-grid" role="group" aria-label="Role">
      {roles.map((r) => (
        <button key={r.code} type="button" className={`pick ${value === r.code ? 'on' : ''}`} aria-pressed={value === r.code} onClick={() => onPick(r)}>
          <strong>{r.label}</strong>
          <span className="muted">{r.description}</span>
        </button>
      ))}
    </div>
  );
}

/** Every job as a block to tick, marking the ones that differ from what the role normally has. */
function JobPicker({ perms, value, role, onChange }) {
  const usual = role?.defaultPermissions;
  return groupJobs(perms).map(([title, jobs]) => (
    <fieldset key={title} className="job-group">
      <legend>{title}</legend>
      <div className="pick-grid">
        {jobs.map((p) => {
          const on = value.includes(p);
          const limit = on && role && LIMIT_FIELD[p];
          return (
            <label key={p} className={`pick job ${on ? 'on' : ''}`}>
              <input type="checkbox" className="check" checked={on}
                onChange={() => onChange(on ? value.filter((x) => x !== p) : [...value, p])} />
              <span>
                <strong>{permLabel(p)}</strong>
                <span className="muted">{PERMISSION_INFO[p]?.[1]}</span>
                {limit && <span className="job-limit">Approval limit: {limitText(role[limit]).toLowerCase()}</span>}
                {usual && on && !usual.includes(p) && <span className="badge">Extra for this role</span>}
                {usual && !on && usual.includes(p) && <span className="badge warn">Usually on for this role</span>}
              </span>
            </label>
          );
        })}
      </div>
    </fieldset>
  ));
}

function PageTop({ title, about, onBack, backLabel = 'All employees' }) {
  return (
    <div className="panel-head">
      <div>
        <h2>{title}</h2>
        {about && <p className="muted">{about}</p>}
      </div>
      <button type="button" className="btn ghost sm" onClick={onBack}>← {backLabel}</button>
    </div>
  );
}

/** A person as a block that opens their page. */
function PersonCard({ emp, perms, onOpen }) {
  const jobs = perms.filter((p) => (emp.permissions || []).includes(p));
  let canDo = `Can do: ${permList(jobs)}`;
  if (jobs.length === 0) canDo = 'No jobs yet';
  else if (jobs.length === perms.length) canDo = 'Can do every job';
  return (
    <button type="button" className={`person ${emp.active ? '' : 'off'}`} onClick={() => onOpen(emp)}>
      <span className="avatar" aria-hidden="true">{initials(emp.fullName)}</span>
      <span className="person-text">
        <strong>{emp.fullName}</strong>
        <span>{emp.designation?.label || 'No role'}</span>
        <span className="muted small">{emp.branchName || 'No branch'} · {emp.department}</span>
        <span className="muted small person-jobs">{canDo}</span>
        {!emp.active && <span className="badge bad">Can't sign in</span>}
      </span>
      <span className="muted" aria-hidden="true">›</span>
    </button>
  );
}

/* ------------------------------ The page ------------------------------ */

/** Starts with everyone who works here. Opening a person (?person=id), another view (?tab=…) or a role (?tab=roles&role=code) replaces the list. */
export function EmployeesPage({ run, notify }) {
  const list = usePaged(run, '/api/employees', 200);
  const [perms, setPerms] = useState([]);
  const [roles, setRoles] = useState([]);
  const [branches, setBranches] = useState([]);
  const [params, setParams] = useSearchParams();
  useEffect(() => {
    run(() => apiFetch('/api/employees/permissions')).then((d) => d && setPerms(d));
    run(() => apiFetch('/api/employees/designations')).then((d) => d && setRoles(d));
    run(() => apiFetch('/api/branches')).then((d) => d && setBranches(d));
  }, []);

  const tab = params.get('tab');
  const personId = params.get('person');
  const roleCode = params.get('role');
  useEffect(() => { window.scrollTo(0, 0); }, [tab, personId, roleCode]);

  const home = () => setParams({});
  const openPerson = (e) => setParams({ person: String(e.id) });
  const shared = { run, notify, employees: list.items, perms, roles, branches, reload: list.reload, home, openPerson };

  if (personId) {
    const emp = list.items.find((e) => String(e.id) === personId);
    if (emp) return <EmployeeDetail key={emp.id} emp={emp} {...shared} />;
    return (
      <Panel>
        <PageTop title={list.loading ? 'Loading…' : 'Employee not found'} onBack={home} />
      </Panel>
    );
  }
  if (tab === 'new') return <AddEmployee {...shared} />;
  if (tab === 'jobs') return <WhoDoesWhat {...shared} />;
  if (tab === 'roles') {
    const openRoles = () => setParams({ tab: 'roles' });
    const role = roles.find((r) => r.code === roleCode);
    if (role) return <RoleDetail role={role} back={openRoles} {...shared} />;
    return <RolesAndLimits {...shared} openRole={(r) => setParams({ tab: 'roles', role: r.code })} />;
  }
  return <EmployeeList {...shared} pager={list} openTab={(key) => setParams({ tab: key })} />;
}

function EmployeeList({ employees: everyone, perms, branches, pager, openPerson, openTab }) {
  const [search, setSearch] = useState('');
  const [params, setParams] = useSearchParams();
  const branch = branches.find((b) => String(b.id) === params.get('branch'));
  const employees = branch ? everyone.filter((e) => e.branchId === branch.id) : everyone;
  const uncovered = perms.filter((p) => !employees.some((e) => e.active && (e.permissions || []).includes(p)));
  // Each branch needs its own manager, because a manager can't approve another branch's requests.
  const noManager = pager.loading ? [] : (branch ? [branch] : branches).filter((b) => b.active
    && !everyone.some((e) => e.branchId === b.id && e.active && e.designation?.code === 'BRANCH_MANAGER'));
  const words = search.trim().toLowerCase();
  const shown = employees.filter((e) => [e.fullName, e.employeeCode, e.department, e.designation?.label, e.branchName].join(' ').toLowerCase().includes(words));

  return (
    <>
      {noManager.length > 0 && (
        <div className="panel notice">
          <strong>No active Branch Manager in {noManager.map((b) => b.name).join(', ')}.</strong> Loans, claims and transfers above the staff limits can't be approved there until someone has the Branch Manager role.
        </div>
      )}
      {uncovered.length > 0 && employees.length > 0 && (
        <div className="panel notice">
          <strong>Nobody{branch ? ` in ${branch.name}` : ''} can do these jobs right now:</strong> {permList(uncovered)}. Open an employee below to give them the job.
        </div>
      )}
      <Panel title="Your employees" subtitle="Choose a person to change their role, their jobs or their sign-in."
        actions={<button type="button" className="btn" onClick={() => openTab('new')}>+ Add employee</button>}>
        {branches.length > 1 && (
          <div className="chips branch-filter" role="group" aria-label="Branch">
            {[null, ...branches].map((b) => (
              <button key={b?.id ?? 'all'} type="button" className={`chip ${branch?.id === b?.id ? 'on' : ''}`} aria-pressed={branch?.id === b?.id}
                onClick={() => setParams(b ? { branch: String(b.id) } : {}, { replace: true })}>{b ? b.name : 'All branches'}</button>
            ))}
          </div>
        )}
        {employees.length > 6 && (
          <input type="search" className="people-search" placeholder="Search by name, role, branch or department" aria-label="Search employees"
            value={search} onChange={(e) => setSearch(e.target.value)} />
        )}
        {shown.length === 0 && (
          <div className="empty">
            {pager.loading && employees.length === 0 ? <><span className="spinner" /> Loading…</> : words ? 'No employee matches your search.' : 'No employees here yet. Add the first one.'}
          </div>
        )}
        <div className="people">
          {shown.map((e) => (
            <PersonCard key={e.id} emp={e} perms={perms} onOpen={openPerson} />
          ))}
        </div>
        {pager.totalPages > 1 && (
          <div className="pager">
            <button type="button" className="btn ghost sm" disabled={pager.page === 0} onClick={() => pager.setPage(pager.page - 1)}>‹ Previous</button>
            <span className="muted">Page {pager.page + 1} of {pager.totalPages}</span>
            <button type="button" className="btn ghost sm" disabled={pager.page + 1 >= pager.totalPages} onClick={() => pager.setPage(pager.page + 1)}>Next ›</button>
          </div>
        )}
      </Panel>
      <div className="choices">
        <button type="button" className="choice" onClick={() => openTab('jobs')}>
          <span className="choice-icon" aria-hidden="true">✓</span>
          <span><strong>Who can do each job</strong><span className="muted">Pick a job, such as Loans, and see everyone who can do it</span></span>
        </button>
        <button type="button" className="choice" onClick={() => openTab('roles')}>
          <span className="choice-icon" aria-hidden="true">₹</span>
          <span><strong>Roles & approval limits</strong><span className="muted">What each role normally does, and how much it can approve</span></span>
        </button>
      </div>
    </>
  );
}

/** One employee. Changes are collected here and nothing is sent until the admin presses Save. */
function EmployeeDetail({ emp, run, notify, perms, roles, branches, reload, home }) {
  // Only what the admin has changed, so a background reload still updates everything else.
  const [draft, setDraft] = useState({});
  const [pickingRole, setPickingRole] = useState(false);
  const [saving, setSaving] = useState(false);
  const change = (part) => setDraft((d) => ({ ...d, ...part }));

  const savedJobs = emp.permissions || [];
  const roleCode = draft.designation ?? emp.designation?.code;
  const role = roles.find((r) => r.code === roleCode) || emp.designation;
  const jobs = draft.permissions ?? savedJobs;
  const active = draft.active ?? emp.active;
  const department = draft.department ?? emp.department ?? '';
  const branchId = draft.branchId ?? emp.branchId ?? '';

  const roleChanged = roleCode !== emp.designation?.code;
  const added = without(jobs, savedJobs);
  const removed = without(savedJobs, jobs);
  const changes = [
    roleChanged && `Role: ${role?.label}`,
    added.length > 0 && `Add: ${permList(added)}`,
    removed.length > 0 && `Remove: ${permList(removed)}`,
    department !== (emp.department ?? '') && `Department: ${department}`,
    branchId !== (emp.branchId ?? '') && `Branch: ${branches.find((b) => b.id === branchId)?.name}`,
    active !== emp.active && (active ? 'Allow sign-in' : 'Stop sign-in')
  ].filter(Boolean);
  const dirty = changes.length > 0;
  const customised = role && !sameSet(jobs, role.defaultPermissions);

  useEffect(() => {
    if (!dirty) return undefined;
    const warn = (e) => { e.preventDefault(); };
    window.addEventListener('beforeunload', warn);
    return () => window.removeEventListener('beforeunload', warn);
  }, [dirty]);

  const back = async () => {
    if (dirty && !(await askConfirm(`Your changes to ${emp.fullName} haven't been saved.`, { confirmLabel: 'Leave without saving' }))) return;
    home();
  };

  const save = async () => {
    if (emp.active && !active && !(await askConfirm(
      `${emp.fullName} will be signed out and won't be able to sign in until you turn this back on.`, { confirmLabel: 'Stop sign-in' }))) return;
    // Anything left out keeps its current value on the server.
    const body = {};
    if (roleChanged) body.designation = roleCode;
    if (roleChanged || added.length > 0 || removed.length > 0) body.permissions = jobs;
    if (department !== (emp.department ?? '')) body.department = department;
    if (branchId !== (emp.branchId ?? '')) body.branchId = branchId;
    if (active !== emp.active) body.active = active;
    setSaving(true);
    const res = await run(() => send(`/api/employees/${emp.id}/permissions`, body, 'PUT'));
    if (res) {
      await reload();
      setDraft({});
      setPickingRole(false);
      notify(`Changes to ${emp.fullName} saved`);
    }
    setSaving(false);
  };

  return (
    <>
      <div className="panel-head">
        <div className="person-head">
          <span className="avatar" aria-hidden="true">{initials(emp.fullName)}</span>
          <div>
            <h2>{emp.fullName}</h2>
            <p className="muted">{emp.employeeCode} · {emp.email}</p>
          </div>
          <Status value={emp.active} />
        </div>
        <button type="button" className="btn ghost sm" onClick={back}>← All employees</button>
      </div>

      <fieldset className="plain" disabled={saving}>
        <Panel title={`Role: ${role?.label || 'No role'}`} subtitle={role?.description || 'Pick a role to give this person its usual jobs and approval limits.'}
          actions={<button type="button" className="btn ghost sm" aria-expanded={pickingRole} onClick={() => setPickingRole(!pickingRole)}>{pickingRole ? 'Close roles' : 'Change role'}</button>}>
          {pickingRole && (
            <>
              <p className="muted pick-note">Picking a role ticks its usual jobs below, replacing the ones ticked now.</p>
              <RolePicker roles={roles} value={roleCode} onPick={(r) => change({ designation: r.code, permissions: [...r.defaultPermissions] })} />
            </>
          )}
        </Panel>

        <Panel title={`What ${emp.fullName} can do`} subtitle="Click a job to turn it on or off. Nothing changes until you save."
          actions={customised && (
            <button type="button" className="btn ghost sm" onClick={() => change({ permissions: [...role.defaultPermissions] })}>Use the usual {role.label} jobs</button>
          )}>
          <JobPicker perms={perms} value={jobs} role={role} onChange={(permissions) => change({ permissions })} />
        </Panel>

        <Panel title="Branch" subtitle="They see and serve only this branch's customers and requests.">
          <label className="field">
            <span className="field-label">Works in</span>
            <select value={branchId} onChange={(e) => change({ branchId: Number(e.target.value) })}>
              {!branchId && <option value="" disabled>Choose…</option>}
              {branches.filter((b) => b.active || b.id === emp.branchId).map((b) => <option key={b.id} value={b.id}>{b.name} · {b.city}</option>)}
            </select>
          </label>
        </Panel>

        <Panel title="Sign-in and department">
          <div className="grid-2">
            <label className={`pick job ${active ? 'on' : ''}`}>
              <input type="checkbox" className="check" checked={active} onChange={(e) => change({ active: e.target.checked })} />
              <span>
                <strong>Can sign in</strong>
                <span className="muted">Turn this off when someone leaves or is away. Their role and jobs are kept.</span>
              </span>
            </label>
            <label className="field">
              <span className="field-label">Department</span>
              <select value={department} onChange={(e) => change({ department: e.target.value })}>
                {!department && <option value="" disabled>Choose…</option>}
                {departmentOptions(emp.department).map((d) => <option key={d} value={d}>{d}</option>)}
              </select>
            </label>
          </div>
        </Panel>
      </fieldset>

      {dirty && (
        <div className="save-bar" role="region" aria-label="Unsaved changes">
          <div>
            <strong>Not saved yet</strong>
            <div className="muted">{changes.join(' · ')}</div>
            <div className="muted small">Applies as soon as you save. {emp.fullName} may need to sign in again to see the new menu.</div>
          </div>
          <div className="row">
            <button type="button" className="btn ghost" disabled={saving} onClick={() => setDraft({})}>Undo changes</button>
            <button type="button" className="btn success" disabled={saving} onClick={save}>{saving ? 'Saving…' : 'Save changes'}</button>
          </div>
        </div>
      )}
    </>
  );
}

function WhoDoesWhat({ employees, perms, home, openPerson }) {
  return (
    <>
      <PageTop title="Who can do each job" about="Choose a name to change what that person can do." onBack={home} />
      {groupJobs(perms).map(([title, jobs]) => (
        <Panel key={title} title={title}>
          <div className="list">
            {jobs.map((p) => {
              const people = employees.filter((e) => e.active && (e.permissions || []).includes(p));
              return (
                <div key={p} className="job-row">
                  <div>
                    <strong>{permLabel(p)}</strong>
                    <div className="muted">{PERMISSION_INFO[p]?.[1]}</div>
                  </div>
                  <div className="chips">
                    {people.map((e) => <button key={e.id} type="button" className="chip" onClick={() => openPerson(e)}>{e.fullName}</button>)}
                    {people.length === 0 && <span className="badge warn">Nobody yet</span>}
                  </div>
                </div>
              );
            })}
          </div>
        </Panel>
      ))}
    </>
  );
}

function RolesAndLimits({ employees, perms, roles, home, openRole }) {
  return (
    <>
      <PageTop title="Roles & approval limits" about="Choose a role to see its jobs, how much it can approve and who has it." onBack={home} />
      <div className="people">
        {roles.map((r) => {
          const people = employees.filter((e) => e.designation?.code === r.code);
          return (
            <button key={r.code} type="button" className="person" onClick={() => openRole(r)}>
              <span className="avatar" aria-hidden="true">{initials(r.label)}</span>
              <span className="person-text">
                <strong>{r.label}</strong>
                <span className="muted small">{r.description}</span>
                <span className="muted small person-jobs">Usual jobs: {r.defaultPermissions.length === perms.length ? 'every job' : permList(r.defaultPermissions)}</span>
                <span className="small person-jobs">{people.map((e) => e.fullName).join(', ') || 'Nobody has this role yet'}</span>
              </span>
              <span className="muted" aria-hidden="true">›</span>
            </button>
          );
        })}
      </div>
    </>
  );
}

/** Everything about one role. Roles themselves are fixed; the admin changes people, not roles. */
function RoleDetail({ role, employees, perms, back, openPerson }) {
  const people = employees.filter((e) => e.designation?.code === role.code);
  const usual = role.defaultPermissions;
  const others = without(perms, usual);
  const limits = [['Loans', 'MANAGE_LOANS'], ['Insurance claims', 'MANAGE_INSURANCE'], ['Second approvals', 'CHECKER']];
  const unlimited = limits.every(([, job]) => role[LIMIT_FIELD[job]] == null);
  return (
    <>
      <PageTop title={role.label} about={role.description} onBack={back} backLabel="All roles" />
      <Panel title="People with this role" subtitle={people.length > 0 ? 'Choose a person to change their role or jobs.' : 'Nobody has this role yet. To give it to someone, open them from the employee list and press Change role.'}>
        {people.length > 0 && (
          <div className="people">
            {people.map((e) => <PersonCard key={e.id} emp={e} perms={perms} onOpen={openPerson} />)}
          </div>
        )}
      </Panel>
      <Panel title="How much they can approve" subtitle={unlimited ? 'This role has no approval limits.' : 'Anything above a limit has to be approved by the Branch Manager.'}>
        <div className="pick-grid">
          {limits.map(([label, job]) => (
            <div key={job} className="pick info">
              <span className="muted">{label}</span>
              <strong>{limitText(role[LIMIT_FIELD[job]])}</strong>
              {!usual.includes(job) && <span className="muted small">Only counts if you give the person the {permLabel(job)} job</span>}
            </div>
          ))}
        </div>
      </Panel>
      <Panel title="Usual jobs" subtitle="Everyone given this role starts with these. You can change them for one person on that person's page.">
        {groupJobs(usual).map(([title, jobs]) => (
          <div key={title} className="job-group">
            <h4>{title}</h4>
            <div className="pick-grid">
              {jobs.map((p) => (
                <div key={p} className="pick info">
                  <strong>{permLabel(p)}</strong>
                  <span className="muted">{PERMISSION_INFO[p]?.[1]}</span>
                </div>
              ))}
            </div>
          </div>
        ))}
        {others.length > 0 && <p className="muted not-included">Not included: {permList(others)}</p>}
      </Panel>
    </>
  );
}

function AddEmployee({ run, notify, perms, roles, branches, reload, home }) {
  const [params] = useSearchParams();
  const open = branches.filter((b) => b.active);
  const [role, setRole] = useState(null);
  const [jobs, setJobs] = useState([]);
  const pick = (r) => { setRole(r); setJobs([...r.defaultPermissions]); };

  return (
    <>
      <PageTop title="Add an employee" about="Create a staff login in three steps." onBack={home} />
      <Panel title="1. What is their role?" subtitle="The role decides their usual jobs and how much they can approve.">
        <RolePicker roles={roles} value={role?.code} onPick={pick} />
      </Panel>
      {role && (
        <>
          <Panel title="2. What can they do?" subtitle={`The usual ${role.label} jobs are ticked. Change them only if this person needs something different.`}>
            <JobPicker perms={perms} value={jobs} role={role} onChange={setJobs} />
          </Panel>
          <Panel title="3. Who are they?">
            <Form
              submitLabel="Add employee"
              tone="success"
              fields={[
                { name: 'fullName', label: 'Full name', required: true },
                { name: 'email', label: 'Work email', type: 'email', required: true },
                { name: 'password', label: 'Temporary password', type: 'password', required: true, help: 'At least 6 characters. Ask them to change it after signing in.' },
                { name: 'branchId', label: 'Branch', type: 'select', options: open.map((b) => [b.id, `${b.name} · ${b.city}`]), required: true, default: params.get('branch') || (open.length === 1 ? open[0].id : ''), help: "They see and serve only this branch's customers." },
                { name: 'department', label: 'Department', type: 'select', options: DEPARTMENTS.map((d) => [d, d]), required: true, default: ROLE_DEPARTMENT[role.code] || '' }
              ]}
              key={role.code}
              onSubmit={async (v) => {
                if (!jobs.length) { notify('Pick at least one job in step 2', true); return false; }
                const res = await run(() => send('/api/employees', { ...v, branchId: Number(v.branchId), permissions: jobs, designation: role.code }));
                if (res) {
                  notify(`${res.fullName} (${res.employeeCode}) added as ${role.label} in ${res.branchName}`);
                  await reload();
                  home();
                }
                return res;
              }}
            />
          </Panel>
        </>
      )}
    </>
  );
}
