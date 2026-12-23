import React, { useEffect, useState } from 'react';
import { useNavigate, useSearchParams } from 'react-router-dom';
import { apiFetch, canUse, downloadPdfOrCsv, fmt, hasPerm } from '../api.js';
import { CustomerHome } from './CustomerHome.jsx';
import { AccountsList, Action, DataTable, Form, Panel, Status, Tabs, fmtDate, humanize, isAdmin, isStaff, requestOtp, send, useAccounts, useLive, usePaged } from '../ui.jsx';

const ACCOUNT_TYPES = ['SAVINGS', 'CURRENT'];
const ACCOUNT_STATUSES = ['ACTIVE', 'FROZEN', 'CLOSED'];

/** Customers get their personal home screen; staff and admin keep the bank overview. */
export function DashboardPage(props) {
  return props.user.role === 'CUSTOMER' ? <CustomerHome {...props} /> : <StaffDashboard {...props} />;
}

function StaffDashboard({ user, run }) {
  const navigate = useNavigate();
  const [summary, setSummary] = useState(null);
  const [accounts] = useAccounts();
  const [health, setHealth] = useState('CHECKING');
  const [unread, setUnread] = useState(0);
  const waiting = usePaged(run, hasPerm(user, 'MANAGE_ACCOUNTS') ? '/api/accounts/pending' : null, 1).totalElements || 0;
  const surrenders = usePaged(run, hasPerm(user, 'MANAGE_ACCOUNTS') ? '/api/lockers/surrender-requests' : null, 1).totalElements || 0;
  const tx = usePaged(run, canUse(user, 'PROCESS_TRANSACTIONS') ? '/api/transactions' : null, 5);

  useEffect(() => {
    if (user.role === 'ADMIN') apiFetch('/actuator/health').then((d) => setHealth(d?.status || 'UP')).catch(() => setHealth('DOWN')); else setHealth(null);
    apiFetch('/api/notifications/unread-count').then((d) => setUnread(d?.unreadCount ?? 0)).catch(() => {});
    if (hasPerm(user, 'VIEW_REPORTS')) run(() => apiFetch('/api/reports/summary')).then((d) => d && setSummary(d));
  }, []);
  useLive(() => {
    apiFetch('/api/notifications/unread-count').then((d) => setUnread(d?.unreadCount ?? 0)).catch(() => {});
    if (hasPerm(user, 'VIEW_REPORTS')) apiFetch('/api/reports/summary').then((d) => d && setSummary(d)).catch(() => {});
  });

  return (
    <div>
      <div className="row" style={{ justifyContent: 'space-between', marginBottom: '1rem' }}>
        <div>
          <h2>Welcome, {user.fullName}</h2>
          <span className="muted">Here's what's happening at {user.branchName || 'the bank'} today.</span>
        </div>
        <div className="row">
          <button className="btn ghost sm" onClick={() => navigate('/alerts')}>🔔 {unread ? `${unread} new` : 'No new alerts'}</button>
          {health && <><span className="muted small">System</span> <Status value={health} /></>}
        </div>
      </div>
      {waiting > 0 && (
        <Panel>
          <div className="row" style={{ justifyContent: 'space-between' }}>
            <span><strong>{waiting} new account{waiting === 1 ? '' : 's'}</strong> waiting for approval</span>
            <button className="btn sm" onClick={() => navigate('/approvals?tab=accounts')}>Review</button>
          </div>
        </Panel>
      )}
      {surrenders > 0 && (
        <Panel>
          <div className="row" style={{ justifyContent: 'space-between' }}>
            <span><strong>{surrenders} locker surrender{surrenders === 1 ? '' : 's'}</strong> waiting for approval</span>
            <button className="btn sm" onClick={() => navigate('/approvals?tab=lockers')}>Review</button>
          </div>
        </Panel>
      )}
      <div className="quick-actions">
        {hasPerm(user, 'MANAGE_CUSTOMERS') && <button className="qa" onClick={() => navigate('/customers?tab=new')}><span>＋</span>Add customer</button>}
        {hasPerm(user, 'MANAGE_ACCOUNTS') && <button className="qa" onClick={() => navigate('/accounts?tab=open')}><span>▤</span>Open account</button>}
        {hasPerm(user, 'MANAGE_ACCOUNTS') && <button className="qa" onClick={() => navigate('/accounts?tab=lookup')}><span>⌕</span>Find account</button>}
        {hasPerm(user, 'PROCESS_TRANSACTIONS') && <button className="qa" onClick={() => navigate('/transactions?tab=deposit')}><span>↓</span>Cash deposit</button>}
        {hasPerm(user, 'PROCESS_TRANSACTIONS') && <button className="qa" onClick={() => navigate('/transactions?tab=withdraw')}><span>↑</span>Cash withdrawal</button>}
        {hasPerm(user, 'MANAGE_LOANS') && <button className="qa" onClick={() => navigate('/loans')}><span>%</span>Review loans</button>}
        {user.role === 'EMPLOYEE' && <button className="qa" onClick={() => navigate('/approvals')}><span>✓</span>Approvals</button>}
        {user.role === 'ADMIN' && <button className="qa" onClick={() => navigate('/employees')}><span>★</span>Who can do what</button>}
        {user.role === 'ADMIN' && <button className="qa" onClick={() => navigate('/employees?tab=new')}><span>＋</span>Add employee</button>}
        {user.role === 'ADMIN' && <button className="qa" onClick={() => navigate('/approvals?tab=batch')}><span>⟳</span>Run batch jobs</button>}
        {hasPerm(user, 'MANAGE_SUPPORT') && <button className="qa" onClick={() => navigate('/support')}><span>?</span>Support tickets</button>}
      </div>
      {summary && (
        <div className="grid-4">
          <div className="stat"><span className="muted">Customers</span><strong>{summary.totalCustomers}</strong></div>
          <div className="stat"><span className="muted">Employees</span><strong>{summary.totalEmployees}</strong></div>
          <div className="stat"><span className="muted">Accounts</span><strong>{summary.totalAccounts}</strong></div>
          <div className="stat"><span className="muted">{user.role === 'ADMIN' ? 'Total bank balance' : 'Total balance in this branch'}</span><strong>{fmt(summary.totalBankBalance)}</strong></div>
          <div className="stat"><span className="muted">Transactions</span><strong>{summary.totalTransactions}</strong></div>
          <div className="stat"><span className="muted">Loans pending / active</span><strong>{summary.pendingLoans} / {summary.activeLoans}</strong></div>
          <div className="stat"><span className="muted">FDs / SIPs / SWPs</span><strong>{summary.activeFixedDeposits} / {summary.activeSips} / {summary.activeSwps}</strong></div>
          <div className="stat"><span className="muted">Policies / open claims</span><strong>{summary.activeInsurancePolicies} / {summary.submittedInsuranceClaims}</strong></div>
        </div>
      )}
      {!isStaff(user) && (
        <div className="grid-4">
          <div className="stat"><span className="muted">My accounts</span><strong>{accounts.length}</strong></div>
          <div className="stat"><span className="muted">Total balance</span><strong>{fmt(accounts.reduce((s, a) => s + Number(a.balance || 0), 0))}</strong></div>
        </div>
      )}
      {canUse(user, 'PROCESS_TRANSACTIONS') && (
        <Panel title="Recent transactions">
          <TxTable rows={tx.items} />
        </Panel>
      )}
    </div>
  );
}

function TxTable({ rows, pager }) {
  return (
    <DataTable
      pager={pager}
      rows={rows}
      columns={[
        { label: 'Date', render: (t) => fmtDate(t.createdAt) },
        { label: 'Reference', render: (t) => <code>{t.referenceNumber}</code> },
        { label: 'Type', render: (t) => humanize(t.type) },
        { label: 'From', render: (t) => t.sourceAccountNumber || '—' },
        { label: 'To', render: (t) => t.targetAccountNumber || '—' },
        { label: 'Amount', render: (t) => <strong>{fmt(t.amount)}</strong> },
        { label: 'Balance after', render: (t) => (t.balanceAfter == null ? '—' : fmt(t.balanceAfter)) },
        { label: 'Note', key: 'description' },
        { label: 'Status', render: (t) => <Status value={t.status} /> }
      ]}
    />
  );
}

export function ProfilePage({ user, run, notify }) {
  const [me, setMe] = useState(null);
  useEffect(() => { run(() => apiFetch('/api/customers/me')).then((d) => d && setMe(d)); }, []);
  if (!me) return <Panel title="My Profile"><span className="muted">Loading…</span></Panel>;
  return (
    <div>
      <Panel title="Personal details">
        <div className="grid-2">
          <div><span className="muted">Customer ID</span><div><strong>{me.id}</strong></div></div>
          <div><span className="muted">Name</span><div><strong>{me.fullName}</strong></div></div>
          <div><span className="muted">Email</span><div>{me.email}</div></div>
          <div><span className="muted">Phone</span><div>{me.phone}</div></div>
          <div><span className="muted">PAN</span><div>{me.panNumber}</div></div>
          <div><span className="muted">Date of birth</span><div>{me.dateOfBirth || '—'}</div></div>
          <div><span className="muted">Address</span><div>{me.address}</div></div>
          <div><span className="muted">Home branch</span><div>{me.branchName}</div></div>
          <div><span className="muted">IFSC code</span><div><code>{me.ifscCode}</code></div></div>
          <div><span className="muted">Customer since</span><div>{me.createdAt}</div></div>
        </div>
      </Panel>
      <Panel title="Tax certificate (TDS)">
        <p className="muted" style={{ marginBottom: '0.75rem' }}>Download your annual interest and TDS certificate as a PDF.</p>
        <button className="btn" onClick={() => downloadPdfOrCsv(`/api/statements/tax-certificate/${me.id}/pdf`, `tax-certificate-${me.id}.pdf`).catch((e) => notify(e.message, true))}>Download PDF</button>
      </Panel>
    </div>
  );
}

export function CustomersPage({ user, run, notify }) {
  const list = usePaged(run, '/api/customers?sortBy=id&sortDir=desc', 10);
  const [editing, setEditing] = useState(null);
  const [moving, setMoving] = useState(null);
  const [branches, setBranches] = useState([]);
  useEffect(() => { apiFetch('/api/public/branches').then((d) => setBranches(d || [])).catch(() => {}); }, []);

  return (
    <div>
      <Tabs
        tabs={[
          {
            key: 'list', label: 'All customers', render: () => (
              <>
                <Panel>
                  <DataTable
                    pager={list}
                    rows={list.items}
                    columns={[
                      { label: 'ID', key: 'id' },
                      { label: 'Name', render: (c) => <strong>{c.fullName}</strong> },
                      { label: 'Email', key: 'email' },
                      { label: 'Phone', key: 'phone' },
                      { label: 'PAN', key: 'panNumber' },
                      { label: 'Since', key: 'createdAt' },
                      {
                        label: 'Actions', render: (c) => (
                          <div className="row">
                            <button className="btn ghost sm" onClick={() => { setMoving(null); setEditing(c); }}>Edit</button>
                            {branches.length > 1 && <button className="btn ghost sm" onClick={() => { setEditing(null); setMoving(c); }}>Move branch</button>}
                            <button className="btn ghost sm" onClick={() => downloadPdfOrCsv(`/api/statements/tax-certificate/${c.id}/pdf`, `tax-certificate-${c.id}.pdf`).catch((e) => notify(e.message, true))}>Tax PDF</button>
                            <Action run={run} notify={notify} label="Delete" tone="danger" confirm={`Delete customer ${c.fullName}?`}
                              call={() => send(`/api/customers/${c.id}`, undefined, 'DELETE')} done="Customer deleted" after={list.reload} />
                          </div>
                        )
                      }
                    ]}
                  />
                </Panel>
                {moving && (
                  <Panel title={`Move ${moving.fullName} to another branch`} subtitle={`Their accounts and waiting requests move too. After this, ${moving.branchName} can no longer see them.`}
                    actions={<button className="btn ghost sm" onClick={() => setMoving(null)}>Cancel</button>}>
                    <Form
                      key={moving.id}
                      submitLabel="Move customer"
                      fields={[{ name: 'branchId', label: 'New branch', type: 'select', required: true, options: branches.filter((b) => b.id !== moving.branchId).map((b) => [b.id, `${b.name} · ${b.city}`]) }]}
                      onSubmit={async (v) => {
                        const res = await run(() => send(`/api/customers/${moving.id}/branch`, { branchId: Number(v.branchId) }, 'PATCH'));
                        if (res) { notify(`${res.fullName} now belongs to ${res.branchName}`); setMoving(null); list.reload(); }
                        return res;
                      }}
                    />
                  </Panel>
                )}
                {editing && (
                  <Panel title={`Edit ${editing.fullName}`} actions={<button className="btn ghost sm" onClick={() => setEditing(null)}>Cancel</button>}>
                    <Form
                      key={editing.id}
                      submitLabel="Save changes"
                      fields={[
                        { name: 'fullName', label: 'Full name', required: true, default: editing.fullName },
                        { name: 'phone', label: 'Phone (10 digits)', required: true, pattern: '[0-9]{10}', default: editing.phone },
                        { name: 'address', label: 'Address', required: true, default: editing.address },
                        { name: 'dateOfBirth', label: 'Date of birth', type: 'date', default: editing.dateOfBirth || '' }
                      ]}
                      onSubmit={async (v) => {
                        const res = await run(() => send(`/api/customers/${editing.id}`, v, 'PUT'));
                        if (res) { notify('Customer updated'); setEditing(null); list.reload(); }
                        return res;
                      }}
                    />
                  </Panel>
                )}
              </>
            )
          },
          {
            key: 'new', label: 'Add customer', render: () => (
              <Panel title="Add a customer profile">
                <Form
                  submitLabel="Create customer"
                  fields={[
                    { name: 'fullName', label: 'Full name', required: true },
                    { name: 'email', label: 'Email', type: 'email', required: true },
                    { name: 'phone', label: 'Phone (10 digits)', required: true, pattern: '[0-9]{10}' },
                    { name: 'panNumber', label: 'PAN number', required: true },
                    { name: 'address', label: 'Address', required: true },
                    { name: 'dateOfBirth', label: 'Date of birth', type: 'date' }
                  ]}
                  onSubmit={async (v) => {
                    const res = await run(() => send('/api/customers', v));
                    if (res) { notify(`Customer #${res.id} created`); list.reload(); }
                    return res;
                  }}
                />
              </Panel>
            )
          }
        ]}
      />
    </div>
  );
}

/** Staff view of customers' UPI IDs: look one up and see every registered ID. Staff cannot pay by UPI. */
export function UpiDirectory({ run }) {
  const list = usePaged(run, '/api/upi', 15);
  const [found, setFound] = useState(null);
  return (
    <>
      <Panel title="Look up a UPI ID" subtitle="Check who a UPI ID belongs to, for example when a customer reports a wrong payment.">
        <Form
          inline
          submitLabel="Look up"
          fields={[{ name: 'vpa', label: 'UPI ID', placeholder: 'name@novabank', required: true }]}
          onSubmit={async (v) => {
            const res = await run(() => apiFetch(`/api/upi/resolve?vpa=${encodeURIComponent(v.vpa)}`));
            setFound(res);
            return false;
          }}
        />
        {found && <p style={{ marginTop: '0.75rem' }}><strong>{found.vpa}</strong> belongs to <strong>{found.customerName}</strong> <Status value={found.active} /></p>}
      </Panel>
      <Panel title="Registered UPI IDs">
        <DataTable
          pager={list}
          rows={list.items}
          empty="No customer has registered a UPI ID yet."
          columns={[
            { label: 'UPI ID', render: (u) => <strong>{u.vpa}</strong> },
            { label: 'Customer', key: 'customerName' },
            { label: 'Linked account', key: 'accountNumber' },
            { label: 'Created', render: (u) => fmtDate(u.createdAt) },
            { label: 'Status', render: (u) => <Status value={u.active} /> }
          ]}
        />
      </Panel>
    </>
  );
}

export function AccountsPage({ user, run, notify }) {
  const navigate = useNavigate();
  const list = usePaged(run, '/api/accounts?sortBy=id&sortDir=desc', 10);
  const staff = isStaff(user);
  const [history, setHistory] = useState(null);

  return (
    <div>
      <Tabs
        tabs={[
          {
            key: 'list', label: staff ? 'All accounts' : 'My accounts', render: () => (
              <>
                <Panel>
                  <DataTable
                    pager={list}
                    rows={list.items}
                    columns={[
                      { label: 'Account #', render: (a) => <strong>{a.accountNumber}</strong> },
                      { label: 'Type', render: (a) => humanize(a.accountType) },
                      { label: 'Holder', render: (a) => <>{a.customerName}{a.jointHolderNames?.length ? <div className="muted">+ {a.jointHolderNames.join(', ')}</div> : null}</> },
                      { label: 'Balance', render: (a) => <strong>{fmt(a.balance)}</strong> },
                      { label: 'Status', render: (a) => <><Status value={a.status} />{a.status === 'REJECTED' && a.reviewRemarks && <div className="muted">{a.reviewRemarks}</div>}</> },
                      {
                        label: 'Actions', render: (a) => (a.status === 'PENDING' ? (
                          hasPerm(user, 'MANAGE_ACCOUNTS')
                            ? <button className="btn sm" onClick={() => navigate('/approvals?tab=accounts')}>Review</button>
                            : <span className="muted">Waiting for bank approval</span>
                        ) : a.status === 'REJECTED' ? null : (
                          <div className="row">
                            <button className="btn ghost sm" onClick={() => setHistory(a.accountNumber)}>Transactions</button>
                            <button className="btn ghost sm" onClick={() => downloadPdfOrCsv(`/api/statements/account/${a.accountNumber}/pdf`, `stmt-${a.accountNumber}.pdf`).catch((e) => notify(e.message, true))}>Statement PDF</button>
                            <button className="btn ghost sm" onClick={() => downloadPdfOrCsv(`/api/statements/account/${a.accountNumber}/csv`, `stmt-${a.accountNumber}.csv`).catch((e) => notify(e.message, true))}>CSV</button>
                            {hasPerm(user, 'MANAGE_ACCOUNTS') && ACCOUNT_STATUSES.filter((s) => s !== a.status).map((s) => (
                              <Action key={s} run={run} notify={notify} label={s === 'ACTIVE' ? 'Activate' : s === 'FROZEN' ? 'Freeze' : 'Close'}
                                tone={s === 'ACTIVE' ? 'success' : s === 'FROZEN' ? 'warning' : 'danger'}
                                confirm={s === 'CLOSED' ? `Close account ${a.accountNumber}?` : undefined}
                                call={() => send(`/api/accounts/${a.accountNumber}/status`, { status: s }, 'PATCH')}
                                done={`Account ${a.accountNumber} is now ${s}`} after={list.reload} />
                            ))}
                          </div>
                        ))
                      }
                    ]}
                  />
                </Panel>
                {history && <AccountHistory run={run} accountNumber={history} onClose={() => setHistory(null)} />}
              </>
            )
          },
          {
            key: 'open', label: 'Open new account', render: () => (
              <Panel title={staff ? 'Open a bank account' : 'Apply for a bank account'}>
                <p className="muted" style={{ marginBottom: '0.75rem' }}>{staff
                  ? 'For an opening balance, either take cash at the counter (leave "Pay from" empty) or move it from another account of the same customer.'
                  : 'A bank employee checks your details before you can use the account. Start with ₹0, or choose an opening balance to move from one of your other accounts once it is approved.'}</p>
                <Form
                  submitLabel={staff ? 'Open account' : 'Submit application'}
                  tone="success"
                  fields={[
                    ...(staff ? [{ name: 'customerId', label: 'Customer ID', type: 'number', required: true, min: 1 }] : []),
                    { name: 'accountType', label: 'Account type', type: 'select', options: ACCOUNT_TYPES, required: true, default: 'SAVINGS' },
                    { name: 'initialDeposit', label: 'Opening balance (₹)', type: 'number', min: 0, max: 10000000, default: '0' },
                    { name: 'fundingAccountNumber', label: staff ? 'Pay from account (optional)' : 'Pay from account', list: 'my-accts', placeholder: staff ? 'Leave empty for cash at the counter' : undefined }
                  ]}
                  onSubmit={async (v) => {
                    const amount = Number(v.initialDeposit || 0);
                    if (!staff && amount > 0 && !v.fundingAccountNumber) { notify('Choose one of your accounts to pay the opening balance from, or open the account with ₹0.', true); return null; }
                    const body = { ...v, initialDeposit: amount, fundingAccountNumber: amount > 0 && v.fundingAccountNumber ? v.fundingAccountNumber : null };
                    const res = await run(() => send('/api/accounts', body));
                    if (res) { notify(res.status === 'PENDING' ? "Application sent. We'll alert you once a bank employee has checked it." : `Account ${res.accountNumber} opened`); list.reload(); }
                    return res;
                  }}
                />
              </Panel>
            )
          },
          {
            key: 'joint', label: 'Add joint holder', render: () => (
              <Panel title="Add a joint holder to an account">
                <JointHolderForm run={run} notify={notify} onDone={list.reload} />
              </Panel>
            )
          },
          {
            key: 'lookup', label: 'Find account', show: hasPerm(user, 'MANAGE_ACCOUNTS'), render: () => (
              <Panel title="Look up an account or a customer's accounts"><AccountLookup run={run} /></Panel>
            )
          }
        ]}
      />
    </div>
  );
}

function JointHolderForm({ run, notify, onDone }) {
  const [accounts] = useAccounts();
  return (
    <>
      <AccountsList accounts={accounts} id="joint-accts" />
      <Form
        submitLabel="Add joint holder"
        fields={[
          { name: 'accountNumber', label: 'Account number', list: 'joint-accts', required: true },
          { name: 'customerId', label: 'Joint holder customer ID', type: 'number', min: 1, required: true, help: 'The second person must already be a NovaBank customer.' }
        ]}
        onSubmit={async (v) => {
          const res = await run(() => send(`/api/accounts/${v.accountNumber}/joint-holders`, { customerId: v.customerId }));
          if (res) { notify('Joint holder added'); onDone(); }
          return res;
        }}
      />
    </>
  );
}

function AccountLookup({ run }) {
  const [result, setResult] = useState(null);
  const [url, setUrl] = useState(null);
  const load = (u) => apiFetch(u).then((r) => setResult(r.content || [r]));
  const find = async (u) => { await run(async () => { await load(u); setUrl(u); }); return false; };
  useLive(() => { if (url) load(url).catch(() => {}); });
  return (
    <div className="grid-2">
      <Form
        submitLabel="Find by account number"
        fields={[{ name: 'accountNumber', label: 'Account number', required: true }]}
        onSubmit={(v) => find(`/api/accounts/${v.accountNumber}`)}
      />
      <Form
        submitLabel="Find by customer"
        fields={[{ name: 'customerId', label: 'Customer ID', type: 'number', min: 1, required: true }]}
        onSubmit={(v) => find(`/api/accounts/customer/${v.customerId}?page=0&size=50`)}
      />
      {result && (
        <div className="wide">
          <DataTable rows={result} columns={[
            { label: 'Account #', key: 'accountNumber' }, { label: 'Type', key: 'accountType' }, { label: 'Holder', key: 'customerName' },
            { label: 'Balance', render: (a) => fmt(a.balance) }, { label: 'Status', render: (a) => <Status value={a.status} /> }
          ]} />
        </div>
      )}
    </div>
  );
}

function AccountHistory({ run, accountNumber, onClose }) {
  const tx = usePaged(run, `/api/transactions/account/${accountNumber}`, 10);
  return (
    <Panel title={`Transactions for ${accountNumber}`} actions={<button className="btn ghost sm" onClick={onClose}>Close</button>}>
      <TxTable rows={tx.items} pager={tx} />
    </Panel>
  );
}

/** Asks who the money is for first (?to=self or ?to=other), then shows the matching form. */
function SendMoney({ user, run, notify, onSent }) {
  const navigate = useNavigate();
  const [params] = useSearchParams();
  const [accounts, , ready] = useAccounts();
  const [otp, setOtp] = useState('');
  const to = params.get('to');
  const self = to === 'self';
  const choose = (value) => { setOtp(''); navigate(`/transactions?tab=transfer${value ? `&to=${value}` : ''}`); };

  if (!self && to !== 'other') {
    return (
      <Panel title="Where do you want to send money?">
        <div className="choices">
          <button type="button" className="choice" onClick={() => choose('self')}>
            <span className="choice-icon" aria-hidden="true">⇄</span>
            <span><strong>Self transfer</strong><span className="muted">Move money between your own NovaBank accounts.</span></span>
          </button>
          <button type="button" className="choice" onClick={() => choose('other')}>
            <span className="choice-icon" aria-hidden="true">→</span>
            <span><strong>Another account</strong><span className="muted">Send to someone else's NovaBank account.</span></span>
          </button>
        </div>
        <button type="button" className="link-btn" onClick={() => navigate('/payments?tab=ext')}>Sending to a different bank? Use Other banks →</button>
      </Panel>
    );
  }

  const change = <button type="button" className="btn ghost sm" onClick={() => choose(null)}>← Change</button>;

  if (self && ready && accounts.filter((a) => a.status === 'ACTIVE').length < 2) {
    return (
      <Panel title="Self transfer" actions={change}>
        <p className="muted" style={{ marginBottom: '0.75rem' }}>You need at least two active NovaBank accounts to move money between them.</p>
        <button type="button" className="btn sm" onClick={() => navigate('/accounts?tab=open')}>Apply for another account</button>
      </Panel>
    );
  }

  return (
    <Panel
      title={self ? 'Self transfer' : 'Send to another account'}
      subtitle={self ? 'Between your own NovaBank accounts.' : "To someone else's NovaBank account."}
      actions={change}
    >
      <p className="muted" style={{ marginBottom: '0.75rem' }}>Money arrives instantly. Once a payment, or today's payments together, reach ₹50,000, we also ask for a security code sent to your email.</p>
      <Form
        key={to}
        submitLabel={self ? 'Transfer' : 'Send money'}
        tone="success"
        fields={[
          { name: 'fromAccountNumber', label: 'From account', list: 'tx-accts', required: true },
          self
            ? { name: 'toAccountNumber', label: 'To my account', list: 'tx-accts', ownOnly: true, differentFrom: 'fromAccountNumber', required: true }
            : { name: 'toAccountNumber', label: "Receiver's account number", placeholder: 'NovaBank account number', required: true },
          { name: 'amount', label: 'Amount (₹)', type: 'number', min: 0.01, required: true },
          { name: 'description', label: 'Note for your records', placeholder: self ? 'e.g. Move to savings' : 'e.g. Rent for March' }
        ]}
        extra={
          <div className="otp-inline">
            <span className="muted small">Paying ₹50,000 or more today?</span>
            <input inputMode="numeric" autoComplete="one-time-code" placeholder="Security code" aria-label="Security code for high-value transfer" value={otp} onChange={(e) => setOtp(e.target.value)} />
            <button type="button" className="btn ghost sm" onClick={() => requestOtp(run, notify, user, 'HIGH_VALUE_TRANSFER', setOtp)}>Email me a code</button>
          </div>
        }
        onSubmit={async (v) => {
          const res = await run(() => send('/api/transactions/transfer', { ...v, toAccountNumber: v.toAccountNumber.trim(), otpCode: otp || null }));
          if (res) { notify(`Transfer done (${res.referenceNumber})`); setOtp(''); onSent(); }
          return res;
        }}
      />
    </Panel>
  );
}

export function TransactionsPage({ user, run, notify }) {
  const [accounts, reloadAccounts] = useAccounts();
  const tx = usePaged(run, '/api/transactions', 10);
  const refresh = () => { tx.reload(); reloadAccounts(); };

  return (
    <div>
      <AccountsList accounts={accounts} id="tx-accts" />
      <Tabs
        tabs={[
          {
            key: 'transfer', label: 'Send money', show: !isStaff(user), render: () => (
              <SendMoney user={user} run={run} notify={notify} onSent={refresh} />
            )
          },
          {
            key: 'withdraw', label: 'Cash withdrawal', show: hasPerm(user, 'PROCESS_TRANSACTIONS'), render: () => (
              <Panel title="Cash withdrawal at the counter" subtitle="Only from accounts of your own branch.">
                <Form
                  submitLabel="Withdraw"
                  tone="warning"
                  fields={[
                    { name: 'accountNumber', label: 'Account', list: 'tx-accts', required: true },
                    { name: 'amount', label: 'Amount (₹)', type: 'number', min: 0.01, required: true },
                    { name: 'description', label: 'Description' }
                  ]}
                  onSubmit={async (v) => {
                    const res = await run(() => send('/api/transactions/withdraw', v));
                    if (res) { notify(`Withdrawn. New balance ${fmt(res.balanceAfter)}`); refresh(); }
                    return res;
                  }}
                />
              </Panel>
            )
          },
          {
            key: 'deposit', label: 'Cash deposit', show: hasPerm(user, 'PROCESS_TRANSACTIONS'), render: () => (
              <Panel title="Cash deposit at the counter" subtitle="You can deposit into an account of any branch. For another branch, type the full account number.">
                <Form
                  submitLabel="Deposit"
                  tone="success"
                  fields={[
                    { name: 'accountNumber', label: 'Account', list: 'tx-accts', required: true },
                    { name: 'amount', label: 'Amount (₹)', type: 'number', min: 0.01, required: true },
                    { name: 'description', label: 'Description', default: 'Cash deposit' }
                  ]}
                  onSubmit={async (v) => {
                    const res = await run(() => send('/api/transactions/deposit', v));
                    if (res) { notify(res.balanceAfter == null ? `Deposited ${fmt(res.amount)} into ${res.targetAccountNumber}, an account of another branch` : `Deposited. New balance ${fmt(res.balanceAfter)}`); refresh(); }
                    return res;
                  }}
                />
              </Panel>
            )
          },
          {
            key: 'history', label: 'History & statement', render: () => (
              <Panel title={isStaff(user) ? 'All transactions' : 'My transactions'}><TxTable rows={tx.items} pager={tx} /></Panel>
            )
          }
        ]}
      />
    </div>
  );
}
