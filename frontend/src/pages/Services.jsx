import React, { useEffect, useRef, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { aboveLimit, apiFetch, approvalLimit, canUse, fmt, fmtWhole, hasPerm } from '../api.js';
import { ExternalTab } from './Payments.jsx';
import { AccountsList, Action, DataTable, FeatureTabs, Form, Panel, Status, Tabs, fmtDate, humanize, isStaff, send, useAccounts, useLive, usePaged } from '../ui.jsx';

const DISPUTES = ['FAILED_TRANSACTION', 'CHARGEBACK', 'FRAUD_REPORT', 'CARD_DISPUTE', 'GENERAL'];

/* --------------------------- Cheques & lockers --------------------------- */

export function ChequesLockersPage({ user, run, notify }) {
  const [accounts, reloadAccounts] = useAccounts();
  return (
    <div>
      <AccountsList accounts={accounts} id="svc-accts" />
      <FeatureTabs
        back="Cheques & lockers"
        tabs={[
          { key: 'cheques', label: 'Cheque books', icon: '✎', about: 'Order a cheque book, check which cheques are used, or stop a cheque.', render: () => <ChequesTab user={user} run={run} notify={notify} onMoney={reloadAccounts} /> },
          { key: 'lockers', label: 'Safe deposit lockers', icon: '🔒', about: 'Rent a small, medium or large locker for valuables, and see its visit log.', render: () => <LockersTab user={user} run={run} notify={notify} onMoney={reloadAccounts} /> }
        ]}
      />
    </div>
  );
}

function ChequesTab({ user, run, notify, onMoney }) {
  const books = usePaged(run, '/api/cheques/books', 10);
  const [leavesFor, setLeavesFor] = useState(null);
  const [leaves, setLeaves] = useState([]);
  const loadLeaves = (book) => {
    setLeavesFor(book);
    run(() => apiFetch(`/api/cheques/books/${book.id}/leaves`)).then((d) => d && setLeaves(d));
  };
  const refreshLeaves = () => leavesFor && loadLeaves(leavesFor);
  const openBook = useRef(null);
  openBook.current = leavesFor?.id;
  useLive(() => {
    if (!leavesFor) return;
    apiFetch(`/api/cheques/books/${leavesFor.id}/leaves`)
      .then((d) => { if (d && openBook.current === leavesFor.id) setLeaves(d); })
      .catch(() => {});
  });

  return (
    <>
      <div className="grid-2">
        <Panel title="Request a cheque book" customerOnly>
          <Form
            submitLabel="Issue cheque book"
            fields={[
              { name: 'accountNumber', label: 'Account', list: 'svc-accts', required: true },
              { name: 'totalLeaves', label: 'Number of leaves', type: 'number', min: 5, max: 50, required: true, default: '10' }
            ]}
            onSubmit={async (v) => {
              const res = await run(() => send('/api/cheques/books', v));
              if (res) { notify(`Cheque book ${res.bookNumber} issued`); books.reload(); }
              return res;
            }}
          />
        </Panel>
        {hasPerm(user, 'PROCESS_TRANSACTIONS') && (
          <Panel title="Clear a presented cheque">
            <Form
              submitLabel="Clear cheque"
              tone="success"
              fields={[
                { name: 'chequeNumber', label: 'Cheque number', required: true },
                { name: 'payeeName', label: 'Payee name', required: true },
                { name: 'amount', label: 'Amount (₹)', type: 'number', min: 1, required: true }
              ]}
              onSubmit={async (v) => {
                const res = await run(() => send('/api/cheques/clear', v));
                if (res) { notify(`Cheque ${res.chequeNumber}: ${res.status}`); refreshLeaves(); onMoney(); }
                return res;
              }}
            />
          </Panel>
        )}
      </div>
      <Panel title="Cheque books">
        <DataTable
          pager={books}
          rows={books.items}
          columns={[
            { label: 'Book #', render: (b) => <code>{b.bookNumber}</code> },
            { label: 'Account', key: 'accountNumber' },
            { label: 'Leaves', render: (b) => `${b.startLeafNumber} – ${b.endLeafNumber} (${b.totalLeaves})` },
            { label: 'Issued', render: (b) => fmtDate(b.issuedAt) },
            { label: '', render: (b) => <button className="btn ghost sm" onClick={() => loadLeaves(b)}>View leaves</button> }
          ]}
        />
      </Panel>
      {leavesFor && (
        <Panel title={`Leaves in ${leavesFor.bookNumber}`} actions={<button className="btn ghost sm" onClick={() => setLeavesFor(null)}>Close</button>}>
          <DataTable
            rows={leaves}
            columns={[
              { label: 'Cheque #', render: (l) => <code>{l.chequeNumber}</code> },
              { label: 'Payee', render: (l) => l.payeeName || '—' },
              { label: 'Amount', render: (l) => (l.amount != null ? fmt(l.amount) : '—') },
              { label: 'Status', render: (l) => <Status value={l.status} /> },
              { label: 'Updated', render: (l) => fmtDate(l.updatedAt) },
              {
                label: '', render: (l) => l.status === 'UNUSED' && (
                  <Action customerOnly run={run} notify={notify} label="Stop payment" tone="danger" confirm={`Stop cheque ${l.chequeNumber}?`}
                    call={() => send(`/api/cheques/${l.chequeNumber}/stop`)} done="Stop payment recorded" after={refreshLeaves} />
                )
              }
            ]}
          />
        </Panel>
      )}
    </>
  );
}

function LockersTab({ user, run, notify, onMoney }) {
  const navigate = useNavigate();
  const staff = isStaff(user);
  const list = usePaged(run, '/api/lockers', 10);
  const [logsFor, setLogsFor] = useState(null);
  const [logs, setLogs] = useState([]);
  const [visitFor, setVisitFor] = useState(null);
  const loadLogs = (n) => { setLogsFor(n); run(() => apiFetch(`/api/lockers/${n}/logs`)).then((d) => d && setLogs(d)); };

  return (
    <>
      <Panel title="Rent a locker">
        <Form
          submitLabel="Allocate locker"
          fields={[
            { name: 'linkedAccountNumber', label: 'Pay rent from', list: 'svc-accts', required: true },
            { name: 'size', label: 'Size', type: 'select', options: ['SMALL', 'MEDIUM', 'LARGE'], required: true, default: 'SMALL' }
          ]}
          onSubmit={async (v) => {
            const res = await run(() => send('/api/lockers/allocate', v));
            if (res) { notify(`Locker ${res.lockerNumber} allocated. Rent ${fmt(res.annualRent)}/yr`); list.reload(); onMoney(); }
            return res;
          }}
        />
      </Panel>
      <Panel title="Lockers">
        <DataTable
          pager={list}
          rows={list.items}
          columns={[
            { label: 'Locker #', render: (l) => <code>{l.lockerNumber}</code> },
            { label: 'Holder', key: 'customerName' },
            { label: 'Size', key: 'size' },
            { label: 'Rent', render: (l) => `${fmt(l.annualRent)}/yr` },
            { label: 'Next rent due', key: 'nextRentDueDate' },
            {
              label: 'Status', render: (l) => (
                <>
                  <Status value={l.status} />
                  {l.status === 'SURRENDER_PENDING' && !staff && <div className="muted">Waiting for a bank employee to approve</div>}
                  {l.status === 'OCCUPIED' && l.surrenderRemarks && <div className="muted">Surrender rejected: {l.surrenderRemarks}</div>}
                </>
              )
            },
            {
              label: 'Actions', render: (l) => (
                <div className="row">
                  <button className="btn ghost sm" onClick={() => loadLogs(l.lockerNumber)}>Visit log</button>
                  {l.status !== 'SURRENDERED' && <button className="btn sm" onClick={() => setVisitFor(l.lockerNumber)}>Record visit</button>}
                  {l.status === 'OCCUPIED' && (
                    <Action run={run} notify={notify} label="Surrender" tone="danger"
                      confirm={staff
                        ? `Surrender locker ${l.lockerNumber} for ${l.customerName}? Check that it is empty and the key is returned. This takes effect at once.`
                        : `Ask the bank to take back locker ${l.lockerNumber}? It stays yours until a bank employee approves.`}
                      call={() => send(`/api/lockers/${l.lockerNumber}/surrender`)}
                      done={(res) => (res.status === 'SURRENDERED' ? 'Locker surrendered' : "Request sent. We'll alert you once a bank employee has checked it.")}
                      after={list.reload} />
                  )}
                  {l.status === 'SURRENDER_PENDING' && staff && <button className="btn sm" onClick={() => navigate('/approvals?tab=lockers')}>Review</button>}
                </div>
              )
            }
          ]}
        />
      </Panel>
      {visitFor && (
        <Panel title={`Record a visit to ${visitFor}`} actions={<button className="btn ghost sm" onClick={() => setVisitFor(null)}>Cancel</button>}>
          <Form
            inline
            submitLabel="Log visit"
            fields={[{ name: 'remarks', label: 'Remarks', placeholder: 'Routine vault visit' }]}
            onSubmit={async (v) => {
              const res = await run(() => send(`/api/lockers/${visitFor}/access`, { remarks: v.remarks || '' }));
              if (res) { notify('Visit recorded'); setVisitFor(null); loadLogs(visitFor); }
              return res;
            }}
          />
        </Panel>
      )}
      {logsFor && (
        <Panel title={`Visit log for ${logsFor}`} actions={<button className="btn ghost sm" onClick={() => setLogsFor(null)}>Close</button>}>
          <DataTable rows={logs} columns={[
            { label: 'When', render: (r) => fmtDate(r.accessedAt) },
            { label: 'By', key: 'accessedBy' },
            { label: 'Remarks', key: 'remarks' }
          ]} />
        </Panel>
      )}
    </>
  );
}

/* ------------------------------ Forex ------------------------------ */

export function ForexPage({ user, run, notify }) {
  const [accounts, reloadAccounts] = useAccounts();
  const [rates, setRates] = useState({});
  const wallets = usePaged(run, '/api/forex/wallets', 10);
  useEffect(() => { run(() => apiFetch('/api/forex/rates')).then((d) => d && setRates(d)); }, []);
  const currencies = Object.keys(rates);
  const refresh = () => { wallets.reload(); reloadAccounts(); };

  const convertForm = (dir) => (
    <Form
      submitLabel={dir === 'buy' ? 'Buy currency' : 'Sell currency'}
      tone={dir === 'buy' ? 'success' : 'warning'}
      fields={[
        { name: 'linkedInrAccountNumber', label: 'INR account', list: 'fx-accts', required: true },
        { name: 'currency', label: 'Currency', type: 'select', options: currencies.length ? currencies : ['USD', 'EUR', 'GBP'], required: true, default: 'USD' },
        { name: 'amount', label: 'Amount in foreign currency', type: 'number', min: 1, required: true }
      ]}
      onSubmit={async (v) => {
        const res = await run(() => send(`/api/forex/${dir}`, v));
        if (res) { notify(`${res.currency} wallet balance: ${res.balance}`); refresh(); }
        return res;
      }}
    />
  );

  return (
    <div>
      <AccountsList accounts={accounts} id="fx-accts" />
      <div className="grid-2">
        <Panel title="Today's rates (INR)">
          <DataTable rows={Object.entries(rates).map(([k, v]) => ({ id: k, k, v }))} columns={[
            { label: 'Currency', render: (r) => <strong>{r.k}</strong> },
            { label: '1 unit =', render: (r) => `₹${r.v}` }
          ]} />
        </Panel>
        <Panel title="Buy foreign currency" customerOnly>{convertForm('buy')}</Panel>
        <Panel title="Sell back to INR" customerOnly>{convertForm('sell')}</Panel>
      </div>
      <Panel title="Forex wallets">
        <DataTable
          pager={wallets}
          rows={wallets.items}
          columns={[
            { label: 'Wallet #', render: (w) => <code>{w.walletNumber}</code> },
            ...(isStaff(user) ? [{ label: 'Customer', key: 'customerName' }] : []),
            { label: 'INR account', key: 'linkedInrAccountNumber' },
            { label: 'Currency', key: 'currency' },
            { label: 'Balance', render: (w) => <strong>{w.currency} {Number(w.balance).toFixed(2)}</strong> },
            { label: 'Updated', render: (w) => fmtDate(w.updatedAt) }
          ]}
        />
      </Panel>
    </div>
  );
}

/* ----------------------------- Support ----------------------------- */

export function SupportPage({ user, run, notify }) {
  const list = usePaged(run, '/api/support/tickets', 10);
  const [resolving, setResolving] = useState(null);
  const staff = isStaff(user);
  const canResolve = hasPerm(user, 'MANAGE_SUPPORT');

  return (
    <div>
      {!staff && (
        <Panel title="Raise a ticket" customerOnly>
          <Form
            submitLabel="Submit ticket"
            fields={[
              { name: 'category', label: 'Category', type: 'select', options: DISPUTES, required: true, default: 'GENERAL' },
              { name: 'subject', label: 'Subject', required: true },
              { name: 'referenceNumber', label: 'Transaction reference', help: 'Needed for failed transactions and chargebacks' },
              { name: 'disputedAmount', label: 'Disputed amount (₹)', type: 'number', min: 0 },
              { name: 'description', label: 'Details', type: 'textarea', required: true }
            ]}
            onSubmit={async (v) => {
              const res = await run(() => send('/api/support/tickets', v));
              if (res) { notify(`Ticket ${res.ticketNumber} raised`); list.reload(); }
              return res;
            }}
          />
        </Panel>
      )}
      <Panel title={staff ? 'All tickets' : 'My tickets'}>
        <DataTable
          pager={list}
          rows={list.items}
          columns={[
            { label: 'Ticket', render: (t) => <code>{t.ticketNumber}</code> },
            ...(staff ? [{ label: 'Customer', key: 'customerName' }] : []),
            { label: 'Category', key: 'category' },
            { label: 'Subject', render: (t) => <><strong>{t.subject}</strong><div className="muted">{t.description}</div></> },
            { label: 'Ref / amount', render: (t) => <>{t.referenceNumber || '—'}{t.disputedAmount != null && <div className="muted">{fmt(t.disputedAmount)}</div>}</> },
            { label: 'Raised', render: (t) => fmtDate(t.createdAt) },
            { label: 'Status', render: (t) => <><Status value={t.status} />{t.resolutionNotes && <div className="muted">{t.resolutionNotes}</div>}</> },
            { label: '', render: (t) => canResolve && ['OPEN', 'IN_PROGRESS'].includes(t.status) && <button className="btn sm" onClick={() => setResolving(t)}>Resolve</button> }
          ]}
        />
      </Panel>
      {resolving && (
        <Panel title={`Resolve ${resolving.ticketNumber}`} actions={<button className="btn ghost sm" onClick={() => setResolving(null)}>Cancel</button>}>
          <Form
            key={resolving.id}
            submitLabel="Update ticket"
            fields={[
              { name: 'status', label: 'New status', type: 'select', options: ['IN_PROGRESS', 'RESOLVED', 'REJECTED'], required: true, default: 'RESOLVED' },
              { name: 'refundAmount', label: 'Refund to customer (₹)', type: 'number', min: 0, help: 'Leave empty for no refund' },
              { name: 'resolutionNotes', label: 'Notes', type: 'textarea' }
            ]}
            onSubmit={async (v) => {
              const res = await run(() => send(`/api/support/tickets/${resolving.ticketNumber}/resolve`, v, 'PATCH'));
              if (res) { notify(`Ticket ${res.status.toLowerCase()}`); setResolving(null); list.reload(); }
              return res;
            }}
          />
        </Panel>
      )}
    </div>
  );
}

/* -------------------------- Approvals & batch -------------------------- */

/** Accounts customers applied for. The employee checks who the customer is, then approves or rejects. */
function NewAccounts({ run, notify, list }) {
  const [rejecting, setRejecting] = useState(null);
  const review = (a, body) => send(`/api/accounts/${a.accountNumber}/review`, body, 'PATCH');
  return (
    <>
      <Panel subtitle="Check the customer's details before you approve. The account can't be used until then." title="New accounts waiting for approval">
        <DataTable
          pager={list}
          rows={list.items}
          empty="No new accounts are waiting."
          columns={[
            { label: 'Customer', render: (a) => <><strong>{a.customerName}</strong><div className="muted">Customer #{a.customerId}</div></> },
            { label: 'PAN', render: (a) => <code>{a.customerPan}</code> },
            { label: 'Date of birth', render: (a) => a.customerDateOfBirth || 'Not given' },
            { label: 'Contact', render: (a) => <>{a.customerPhone}<div className="muted">{a.customerEmail}</div><div className="muted">{a.customerAddress}</div></> },
            { label: 'Account', render: (a) => <>{humanize(a.accountType)}<div className="muted">{a.accountNumber}</div></> },
            { label: 'Opening balance', render: (a) => (a.openingAmount ? <>{fmt(a.openingAmount)}<div className="muted">from {a.openingFromAccount}</div></> : fmt(0)) },
            { label: 'Applied', render: (a) => fmtDate(a.appliedAt) },
            {
              label: 'Actions', render: (a) => (
                <div className="row">
                  <Action run={run} notify={notify} label="Approve" tone="success"
                    confirm={`Have you checked ${a.customerName}'s identity? The account can be used as soon as you approve it.`}
                    call={() => review(a, { approve: true })}
                    done={(res) => (a.openingAmount && !Number(res.balance)
                      ? `Account approved with ₹0. The opening balance of ${fmt(a.openingAmount)} was no longer available.`
                      : `Account ${a.accountNumber} approved`)}
                    after={() => { setRejecting(null); list.reload(); }} />
                  <button className="btn sm danger" onClick={() => setRejecting(a)}>Reject</button>
                </div>
              )
            }
          ]}
        />
      </Panel>
      {rejecting && (
        <Panel title={`Reject ${rejecting.customerName}'s application`} actions={<button className="btn ghost sm" onClick={() => setRejecting(null)}>Cancel</button>}>
          <Form
            key={rejecting.id}
            submitLabel="Reject application"
            tone="danger"
            fields={[{ name: 'remarks', label: 'Reason', required: true, wide: true, placeholder: 'e.g. The PAN does not match the name', help: 'The customer sees this reason.' }]}
            onSubmit={async (v) => {
              const res = await run(() => review(rejecting, { approve: false, remarks: v.remarks }));
              if (res) { notify('Application rejected'); setRejecting(null); list.reload(); }
              return res;
            }}
          />
        </Panel>
      )}
    </>
  );
}

/** Lockers customers asked to give up. The locker stays the customer's until an employee approves. */
function LockerSurrenders({ run, notify, list }) {
  const [rejecting, setRejecting] = useState(null);
  const review = (l, body) => send(`/api/lockers/${l.lockerNumber}/surrender/review`, body, 'PATCH');
  return (
    <>
      <Panel subtitle="Check that the locker is empty and the key is returned before you approve." title="Locker surrenders waiting for approval">
        <DataTable
          pager={list}
          rows={list.items}
          empty="No locker surrenders are waiting."
          columns={[
            { label: 'Locker #', render: (l) => <code>{l.lockerNumber}</code> },
            { label: 'Customer', render: (l) => <><strong>{l.customerName}</strong><div className="muted">Account {l.linkedAccountNumber}</div></> },
            { label: 'Size', render: (l) => humanize(l.size) },
            { label: 'Rent', render: (l) => `${fmt(l.annualRent)}/yr` },
            { label: 'Next rent due', key: 'nextRentDueDate' },
            { label: 'Requested', render: (l) => fmtDate(l.surrenderRequestedAt) },
            {
              label: 'Actions', render: (l) => (
                <div className="row">
                  <Action run={run} notify={notify} label="Approve" tone="success"
                    confirm={`Is locker ${l.lockerNumber} empty and the key returned? ${l.customerName} loses the locker as soon as you approve.`}
                    call={() => review(l, { approve: true })}
                    done={`Locker ${l.lockerNumber} surrendered`}
                    after={() => { setRejecting(null); list.reload(); }} />
                  <button className="btn sm danger" onClick={() => setRejecting(l)}>Reject</button>
                </div>
              )
            }
          ]}
        />
      </Panel>
      {rejecting && (
        <Panel title={`Reject the surrender of ${rejecting.lockerNumber}`} actions={<button className="btn ghost sm" onClick={() => setRejecting(null)}>Cancel</button>}>
          <Form
            key={rejecting.id}
            submitLabel="Reject request"
            tone="danger"
            fields={[{ name: 'remarks', label: 'Reason', required: true, wide: true, placeholder: 'e.g. Please return the locker key first', help: 'The customer sees this reason and keeps the locker.' }]}
            onSubmit={async (v) => {
              const res = await run(() => review(rejecting, { approve: false, remarks: v.remarks }));
              if (res) { notify('Request rejected'); setRejecting(null); list.reload(); }
              return res;
            }}
          />
        </Panel>
      )}
    </>
  );
}

export function ApprovalsPage({ user, run, notify }) {
  const [accounts] = useAccounts();
  const list = usePaged(run, user.role === 'EMPLOYEE' ? '/api/approvals' : null, 10);
  const [batch, setBatch] = useState(null);
  const canCheck = hasPerm(user, 'CHECKER');
  const newAccounts = usePaged(run, hasPerm(user, 'MANAGE_ACCOUNTS') ? '/api/accounts/pending' : null, 10);
  const surrenders = usePaged(run, hasPerm(user, 'MANAGE_ACCOUNTS') ? '/api/lockers/surrender-requests' : null, 10);

  return (
    <div>
      <AccountsList accounts={accounts} id="mk-accts" />
      <Tabs
        tabs={[
          {
            key: 'queue', label: 'Approval queue', show: user.role === 'EMPLOYEE', render: () => (
              <Panel>
                <DataTable
                  pager={list}
                  rows={list.items}
                  columns={[
                    { label: 'Request', render: (a) => <code>{a.requestNumber}</code> },
                    { label: 'Type', key: 'actionType' },
                    { label: 'Summary', render: (a) => <>{a.summary}<div className="muted">{[a.sourceAccountNumber, a.targetAccountNumber, a.referenceId].filter(Boolean).join(' → ')}</div></> },
                    { label: 'Amount', render: (a) => <strong>{fmt(a.amount)}</strong> },
                    { label: 'Maker', key: 'makerEmail' },
                    { label: 'Checker', render: (a) => a.checkerEmail || '—' },
                    { label: 'Status', render: (a) => <><Status value={a.status} />{a.remarks && <div className="muted">{a.remarks}</div>}</> },
                    {
                      label: '', render: (a) => a.status === 'PENDING' && canCheck && (a.makerEmail !== user.email ? (
                        aboveLimit(user, a.actionType === 'HIGH_VALUE_LOAN' ? 'loan' : 'checker', a.amount)
                          || (a.actionType === 'HIGH_VALUE_LOAN' && !hasPerm(user, 'MANAGE_LOANS')) ? (
                          <div className="row">
                            <span className="muted">{a.actionType === 'HIGH_VALUE_LOAN' && !hasPerm(user, 'MANAGE_LOANS')
                              ? 'Needs someone with the Loans permission'
                              : `Above your ${fmtWhole(approvalLimit(user, a.actionType === 'HIGH_VALUE_LOAN' ? 'loan' : 'checker'))} limit: needs the Branch Manager`}</span>
                            <Action run={run} notify={notify} label="Reject" tone="danger" call={() => send(`/api/approvals/${a.requestNumber}/review`, { approve: false, remarks: 'Rejected' }, 'PATCH')} done="Rejected" after={list.reload} />
                          </div>
                        ) :
                        <div className="row">
                          <Action run={run} notify={notify} label="Approve" tone="success" call={() => send(`/api/approvals/${a.requestNumber}/review`, { approve: true, remarks: 'Approved' }, 'PATCH')} done="Approved and executed" after={list.reload} />
                          <Action run={run} notify={notify} label="Reject" tone="danger" call={() => send(`/api/approvals/${a.requestNumber}/review`, { approve: false, remarks: 'Rejected' }, 'PATCH')} done="Rejected" after={list.reload} />
                        </div>
                      ) : <span className="muted">Needs another checker</span>)
                    }
                  ]}
                />
              </Panel>
            )
          },
          {
            key: 'accounts', label: `New accounts${newAccounts.totalElements ? ` (${newAccounts.totalElements})` : ''}`, show: hasPerm(user, 'MANAGE_ACCOUNTS'),
            render: () => <NewAccounts run={run} notify={notify} list={newAccounts} />
          },
          {
            key: 'lockers', label: `Locker surrenders${surrenders.totalElements ? ` (${surrenders.totalElements})` : ''}`, show: hasPerm(user, 'MANAGE_ACCOUNTS'),
            render: () => <LockerSurrenders run={run} notify={notify} list={surrenders} />
          },
          {
            key: 'maker', label: 'Submit high-value transfer', show: hasPerm(user, 'PROCESS_TRANSACTIONS'), render: () => (
              <Panel title="Submit a transfer for checker approval">
                <p className="muted" style={{ marginBottom: '0.75rem' }}>The money moves only after a different employee with the checker role approves it.</p>
                <Form
                  submitLabel="Submit for approval"
                  fields={[
                    { name: 'fromAccountNumber', label: 'From account', list: 'mk-accts', required: true },
                    { name: 'toAccountNumber', label: 'To account', list: 'mk-accts', required: true },
                    { name: 'amount', label: 'Amount (₹)', type: 'number', min: 0.01, required: true },
                    { name: 'description', label: 'Description' }
                  ]}
                  onSubmit={async (v) => {
                    const res = await run(() => send('/api/approvals/transfers', v));
                    if (res) { notify(`Request ${res.requestNumber} submitted`); list.reload(); }
                    return res;
                  }}
                />
              </Panel>
            )
          },
          {
            key: 'batch', label: 'Batch jobs', show: user.role === 'ADMIN', render: () => (
              <Panel title="Run scheduled jobs now">
                <p className="muted" style={{ marginBottom: '0.75rem' }}>These normally run on a schedule. Running them now processes everything that is due.</p>
                <div className="row">
                  <Action run={run} notify={notify} label="Run daily batch" tone="" confirm="Run the daily batch now?" call={() => send('/api/scheduler/run-daily')} done="Daily batch finished" after={setBatch} />
                  <Action run={run} notify={notify} label="Credit monthly savings interest" tone="warning" confirm="Credit monthly savings interest to every savings account now?" call={() => send('/api/scheduler/run-monthly-interest')} done="Interest credited" after={setBatch} />
                </div>
                {batch && typeof batch === 'object' && (
                  <div style={{ marginTop: '1rem' }}>
                    <DataTable rows={Object.entries(batch).map(([k, v]) => ({ id: k, k, v }))} columns={[
                      { label: 'Job', render: (r) => r.k.replace(/([A-Z])/g, ' $1').toLowerCase() },
                      { label: 'Processed', render: (r) => <strong>{r.v}</strong> }
                    ]} />
                  </div>
                )}
              </Panel>
            )
          },
          {
            key: 'settle', label: 'Settle bank transfers', show: hasPerm(user, 'PROCESS_TRANSACTIONS'),
            render: () => <ExternalTab user={user} run={run} notify={notify} onPaid={() => {}} settleOnly />
          }
        ]}
      />
    </div>
  );
}

/* --------------------------- Alerts & security --------------------------- */

export function AlertsPage({ user, setUser, run, notify, onUnreadChange }) {
  const list = usePaged(run, '/api/notifications', 15);
  const refresh = () => { list.reload(); onUnreadChange && onUnreadChange(); };
  const [askPw, setAskPw] = useState(false);
  const [pw, setPw] = useState('');
  const toggle2fa = async (enabled) => {
    const body = enabled ? { enabled } : { enabled, currentPassword: pw };
    const res = await run(() => send('/api/auth/2fa', body, 'PATCH'));
    if (res && res !== true) {
      setAskPw(false); setPw('');
      const updated = { ...user, twoFactorEnabled: res.twoFactorEnabled };
      localStorage.setItem('bank_user', JSON.stringify(updated));
      setUser(updated);
      notify(`2FA ${res.twoFactorEnabled ? 'enabled' : 'disabled'}`);
    }
  };
  return (
    <div>
      <Panel title="Two-factor sign-in">
        <div className="row" style={{ justifyContent: 'space-between' }}>
          <span>2FA is <strong>{user.twoFactorEnabled ? 'ON' : 'OFF'}</strong>. When it's on, you need an OTP to sign in and to add payees.</span>
          {user.twoFactorEnabled
            ? !askPw && <button className="btn warning sm" onClick={() => setAskPw(true)}>Turn off 2FA</button>
            : <button className="btn success sm" onClick={() => toggle2fa(true)}>Turn on 2FA</button>}
        </div>
        {user.twoFactorEnabled && askPw && (
          <form className="row" style={{ marginTop: '0.75rem' }} onSubmit={(e) => { e.preventDefault(); toggle2fa(false); }}>
            <span className="muted small">Enter your password to turn off 2FA:</span>
            <input type="password" autoComplete="current-password" aria-label="Current password" value={pw} onChange={(e) => setPw(e.target.value)} required autoFocus />
            <button className="btn warning sm" type="submit" disabled={!pw}>Confirm turn off</button>
            <button className="btn ghost sm" type="button" onClick={() => { setAskPw(false); setPw(''); }}>Cancel</button>
          </form>
        )}
      </Panel>
      <Panel title="Alerts inbox" actions={<Action run={run} notify={notify} label="Mark all read" call={() => send('/api/notifications/read-all', undefined, 'PATCH')} done="All alerts marked read" after={refresh} />}>
        <DataTable
          pager={list}
          rows={list.items}
          empty="No alerts."
          columns={[
            { label: '', render: (n) => (n.readFlag ? '' : <span className="dot" title="Unread" />) },
            { label: 'When', render: (n) => fmtDate(n.createdAt) },
            { label: 'Type', key: 'type' },
            { label: 'Alert', render: (n) => <><strong>{n.title}</strong><div className="muted">{n.message}</div></> },
            { label: 'Channel', key: 'channel' },
            { label: '', render: (n) => !n.readFlag && <Action run={run} notify={notify} label="Mark read" call={() => send(`/api/notifications/${n.id}/read`, undefined, 'PATCH')} after={refresh} /> }
          ]}
        />
      </Panel>
    </div>
  );
}
