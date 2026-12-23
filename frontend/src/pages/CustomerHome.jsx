import React, { useEffect, useRef, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { apiFetch, downloadPdfOrCsv, fmt } from '../api.js';
import { DataTable, Panel, Status, fmtDate, humanize, useLive } from '../ui.jsx';

/** The customer's own lists shown on this page. The backend already limits each one to the logged-in customer. */
const LISTS = {
  accounts: '/api/accounts?page=0&size=50',
  transactions: '/api/transactions?page=0&size=6',
  debitCards: '/api/cards?page=0&size=50',
  creditCards: '/api/credit-cards?page=0&size=50',
  loans: '/api/loans?page=0&size=50',
  fds: '/api/fds?page=0&size=50',
  rds: '/api/rds?page=0&size=50',
  sips: '/api/sips?page=0&size=50',
  policies: '/api/insurance/policies?page=0&size=50'
};

/** Returns the rows, or null if the list could not be loaded. */
const loadList = (url) => apiFetch(url).then((d) => d?.content || []).catch(() => null);

const sum = (rows, pick) => rows.reduce((s, r) => s + Number(pick(r) || 0), 0);

const greeting = () => {
  const h = new Date().getHours();
  if (h < 12) return 'Good morning';
  if (h < 17) return 'Good afternoon';
  return 'Good evening';
};

const daysUntil = (date) => {
  if (!date) return null;
  const today = new Date();
  today.setHours(0, 0, 0, 0);
  return Math.round((new Date(date) - today) / 86400000);
};

const dueLabel = (date) => {
  const d = daysUntil(date);
  if (d === null) return 'Monthly';
  if (d < 0) return `Overdue by ${-d} day${d === -1 ? '' : 's'}`;
  if (d === 0) return 'Due today';
  if (d === 1) return 'Due tomorrow';
  return `In ${d} days · ${date}`;
};

/** Next date this credit card's bill is generated, from its billing day. */
const nextBillingDate = (billingDay) => {
  if (!billingDay) return null;
  const now = new Date();
  let d = new Date(now.getFullYear(), now.getMonth(), billingDay);
  if (d < new Date(now.getFullYear(), now.getMonth(), now.getDate())) d = new Date(now.getFullYear(), now.getMonth() + 1, billingDay);
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
};

export function CustomerHome({ user, notify }) {
  const navigate = useNavigate();
  const [data, setData] = useState(null);
  const [unread, setUnread] = useState(0);
  const latest = useRef(0);

  const load = () => {
    apiFetch('/api/notifications/unread-count').then((d) => setUnread(d?.unreadCount ?? 0)).catch(() => {});
    const id = ++latest.current;
    Promise.all(Object.entries(LISTS).map(([name, url]) => loadList(url).then((rows) => [name, rows]))).then((lists) => {
      if (id !== latest.current) return;
      // A list that failed to load keeps the rows already on screen.
      setData((old) => Object.fromEntries(lists.map(([name, rows]) => [name, rows || old?.[name] || []])));
    });
  };
  useEffect(load, []);
  useLive(load);

  const download = (accountNumber, kind) =>
    downloadPdfOrCsv(`/api/statements/account/${accountNumber}/${kind}`, `stmt-${accountNumber}.${kind}`).catch((e) => notify(e.message, true));

  if (!data) {
    return (
      <div>
        <h2 style={{ marginBottom: '1rem' }}>{greeting()}, {user.fullName}</h2>
        <Panel><span className="muted">Loading your accounts…</span></Panel>
      </div>
    );
  }

  const { transactions, debitCards, creditCards, loans, fds, rds, sips, policies } = data;
  // A rejected application isn't an account. The Accounts page still lists it, with the reason.
  const accounts = data.accounts.filter((a) => a.status !== 'REJECTED');
  const opened = accounts.filter((a) => a.status !== 'PENDING');
  const waiting = accounts.length - opened.length;
  const activeLoans = loans.filter((l) => l.status === 'APPROVED');
  const pendingLoans = loans.filter((l) => l.status === 'PENDING');
  const activeFds = fds.filter((f) => f.status === 'ACTIVE');
  const activeRds = rds.filter((r) => r.status === 'ACTIVE');
  const activeSips = sips.filter((s) => s.status === 'ACTIVE');
  const activePolicies = policies.filter((p) => p.status === 'ACTIVE');
  const activeCredit = creditCards.filter((c) => c.status === 'ACTIVE');

  const totalBalance = sum(accounts.filter((a) => a.status !== 'CLOSED'), (a) => a.balance);
  const investments = sum(activeFds, (f) => f.principalAmount) + sum(activeRds, (r) => r.totalDeposited) + sum(activeSips, (s) => s.estimatedValue);
  const loanOutstanding = sum(activeLoans, (l) => l.remainingPrincipal);
  const cardOutstanding = sum(creditCards, (c) => c.outstandingBalance);

  // Everything the customer has to pay soon, soonest first. Loans have no due date, so they go last.
  const dues = [
    ...activeLoans.map((l) => ({ key: `loan-${l.id}`, what: `${humanize(l.loanType)} loan EMI`, ref: l.loanNumber, amount: l.emiAmount, date: null, to: '/loans' })),
    ...activeCredit.filter((c) => Number(c.outstandingBalance) > 0).map((c) => ({ key: `cc-${c.id}`, what: 'Credit card bill', ref: c.maskedCardNumber, amount: c.outstandingBalance, date: nextBillingDate(c.billingDay), to: '/cards?tab=credit' })),
    ...activeRds.map((r) => ({ key: `rd-${r.id}`, what: 'RD instalment', ref: r.rdNumber, amount: r.monthlyInstallment, date: r.nextInstallmentDate, to: '/investments?tab=rd' })),
    ...activeSips.map((s) => ({ key: `sip-${s.id}`, what: `SIP · ${s.fundName}`, ref: s.sipNumber, amount: s.monthlyAmount, date: s.nextInstallmentDate, to: '/investments?tab=sip' })),
    ...activePolicies.map((p) => ({ key: `ins-${p.id}`, what: `${humanize(p.insuranceType)} insurance premium`, ref: p.policyNumber, amount: p.premiumAmount, date: p.nextPremiumDate, to: '/insurance' }))
  ].sort((a, b) => (a.date || '9999') .localeCompare(b.date || '9999'));

  const myAccounts = new Set(accounts.map((a) => a.accountNumber));

  return (
    <div className="home">
      <div className="row" style={{ justifyContent: 'space-between', marginBottom: '1rem' }}>
        <div>
          <h2>{greeting()}, {user.fullName}</h2>
          <span className="muted">Here's a summary of your money with NovaBank.</span>
        </div>
        <button className="btn ghost sm" onClick={() => navigate('/alerts')}>
          🔔 {unread ? `${unread} new alert${unread === 1 ? '' : 's'}` : 'No new alerts'}
        </button>
      </div>

      <div className="grid-4">
        <div className="stat"><span className="muted">Total balance</span><strong>{fmt(totalBalance)}</strong><span className="muted">{opened.length} account{opened.length === 1 ? '' : 's'}{waiting ? ` · ${waiting} waiting for approval` : ''}</span></div>
        <div className="stat"><span className="muted">Deposits & investments</span><strong>{fmt(investments)}</strong><span className="muted">{activeFds.length} FD · {activeRds.length} RD · {activeSips.length} SIP</span></div>
        <div className="stat"><span className="muted">Loans outstanding</span><strong>{fmt(loanOutstanding)}</strong><span className="muted">{activeLoans.length} active{pendingLoans.length ? ` · ${pendingLoans.length} pending` : ''}</span></div>
        <div className="stat"><span className="muted">Credit card dues</span><strong>{fmt(cardOutstanding)}</strong><span className="muted">{creditCards.length} credit · {debitCards.length} debit card{debitCards.length === 1 ? '' : 's'}</span></div>
      </div>

      <div className="quick-actions">
        <button className="qa" onClick={() => navigate('/transactions?tab=transfer')}><span>⇄</span>Send money</button>
        <button className="qa" onClick={() => navigate('/payments?tab=upi')}><span>₹</span>Pay by UPI</button>
        <button className="qa" onClick={() => navigate('/payments?tab=bills')}><span>🧾</span>Pay a bill</button>
        <button className="qa" onClick={() => navigate('/payments?tab=ext')}><span>🏦</span>Other banks</button>
        <button className="qa" onClick={() => navigate('/cards')}><span>💳</span>Cards</button>
        <button className="qa" onClick={() => navigate('/investments')}><span>📈</span>Invest</button>
        <button className="qa" onClick={() => navigate('/transactions?tab=history')}><span>☰</span>Statement</button>
        <button className="qa" onClick={() => navigate('/support')}><span>?</span>Get help</button>
      </div>

      <h3 className="home-heading">My accounts</h3>
      {accounts.length === 0 ? (
        <Panel>
          <div className="row" style={{ justifyContent: 'space-between' }}>
            <span className="muted">You don't have a bank account yet. Apply for one here. You can use it once a bank employee approves it.</span>
            <button className="btn sm" onClick={() => navigate('/accounts?tab=open')}>Open an account</button>
          </div>
        </Panel>
      ) : (
        <div className="acct-grid">
          {accounts.map((a) => (a.status === 'PENDING' ? (
            <div key={a.id} className="acct-card inactive">
              <div className="row" style={{ justifyContent: 'space-between' }}>
                <span className="acct-type">{humanize(a.accountType)} account</span>
                <Status value={a.status} />
              </div>
              <code className="acct-no">{a.accountNumber}</code>
              <span className="muted">Waiting for a bank employee to approve it. We'll send you an alert.</span>
              {a.openingAmount > 0 && <span className="muted">{fmt(a.openingAmount)} moves in from ••{a.openingFromAccount.slice(-4)} on approval.</span>}
            </div>
          ) : (
            <div key={a.id} className={`acct-card ${a.status !== 'ACTIVE' ? 'inactive' : ''}`}>
              <div className="row" style={{ justifyContent: 'space-between' }}>
                <span className="acct-type">{humanize(a.accountType)} account</span>
                <Status value={a.status} />
              </div>
              <code className="acct-no">{a.accountNumber}</code>
              <span className="muted small">{a.branchName} · IFSC {a.ifscCode}</span>
              <span className="muted">Available balance</span>
              <div className="acct-bal">{fmt(a.balance)}</div>
              {a.jointHolderNames?.length > 0 && <span className="muted">Joint with {a.jointHolderNames.join(', ')}</span>}
              <div className="row" style={{ marginTop: '0.5rem' }}>
                <button className="btn sm" disabled={a.status !== 'ACTIVE'} onClick={() => navigate('/transactions?tab=transfer')}>Send money</button>
                <button className="btn ghost sm" disabled={a.status !== 'ACTIVE'} onClick={() => navigate('/payments?tab=upi')}>Pay</button>
                <button className="btn ghost sm" onClick={() => download(a.accountNumber, 'pdf')}>Statement PDF</button>
                <button className="btn ghost sm" onClick={() => download(a.accountNumber, 'csv')}>CSV</button>
              </div>
            </div>
          )))}
        </div>
      )}

      <div className="grid-2">
        <Panel title="Upcoming payments">
          {dues.length === 0 ? (
            <span className="muted">Nothing due. You're all caught up.</span>
          ) : (
            <div className="list">
              {dues.map((d) => {
                const days = daysUntil(d.date);
                return (
                  <button key={d.key} className="list-item" onClick={() => navigate(d.to)}>
                    <div>
                      <div>{d.what}</div>
                      <span className={`muted ${days !== null && days <= 3 ? 'urgent' : ''}`}>{dueLabel(d.date)} · {d.ref}</span>
                    </div>
                    <strong>{fmt(d.amount)}</strong>
                  </button>
                );
              })}
            </div>
          )}
        </Panel>

        <Panel title="Cards" actions={<button className="btn ghost sm" onClick={() => navigate('/cards')}>Manage</button>}>
          {debitCards.length + creditCards.length === 0 ? (
            <span className="muted">No cards yet. Request one from the Cards page.</span>
          ) : (
            <div className="list">
              {creditCards.map((c) => (
                <div key={`cc-${c.id}`} className="list-item static">
                  <div>
                    <div>Credit card <code>{c.maskedCardNumber}</code></div>
                    <span className="muted">Available {fmt(c.availableLimit)} of {fmt(c.creditLimit)} · {c.rewardPoints ?? 0} points</span>
                    <div className="meter"><div style={{ width: `${Math.min(100, (Number(c.outstandingBalance || 0) / Number(c.creditLimit || 1)) * 100)}%` }} /></div>
                  </div>
                  <Status value={c.status} />
                </div>
              ))}
              {debitCards.map((c) => (
                <div key={`dc-${c.id}`} className="list-item static">
                  <div>
                    <div>Debit card <code>{c.maskedCardNumber}</code></div>
                    <span className="muted">Linked to {c.linkedAccountNumber} · Daily limit {fmt(c.dailyLimit)} · Expires {c.expiryDate}</span>
                  </div>
                  <Status value={c.status} />
                </div>
              ))}
            </div>
          )}
        </Panel>

        <Panel title="Loans & EMIs" actions={<button className="btn ghost sm" onClick={() => navigate('/loans')}>View all</button>}>
          {loans.length === 0 ? (
            <span className="muted">No loans. Apply from the Loans page.</span>
          ) : (
            <div className="list">
              {loans.filter((l) => l.status === 'APPROVED' || l.status === 'PENDING').map((l) => (
                <div key={l.id} className="list-item static">
                  <div>
                    <div>{humanize(l.loanType)} loan <code>{l.loanNumber}</code></div>
                    <span className="muted">
                      {l.status === 'PENDING'
                        ? `Applied for ${fmt(l.principalAmount)} · awaiting approval`
                        : `EMI ${fmt(l.emiAmount)} · ${l.emisPaid}/${l.tenureMonths} paid · ${fmt(l.remainingPrincipal)} left`}
                    </span>
                    {l.status === 'APPROVED' && <div className="meter"><div style={{ width: `${Math.min(100, (l.emisPaid / (l.tenureMonths || 1)) * 100)}%` }} /></div>}
                  </div>
                  <Status value={l.status} />
                </div>
              ))}
              {activeLoans.length + pendingLoans.length === 0 && <span className="muted">All your loans are closed.</span>}
            </div>
          )}
        </Panel>

        <Panel title="Deposits & investments" actions={<button className="btn ghost sm" onClick={() => navigate('/investments')}>View all</button>}>
          {activeFds.length + activeRds.length + activeSips.length === 0 ? (
            <span className="muted">No active FDs, RDs or SIPs. Start one from the Investments page.</span>
          ) : (
            <div className="list">
              {activeFds.map((f) => (
                <button key={`fd-${f.id}`} className="list-item" title="View details" onClick={() => navigate(`/investments?tab=fd&open=${f.fdNumber}`)}>
                  <div>
                    <div>Fixed deposit <code>{f.fdNumber}</code></div>
                    <span className="muted">{fmt(f.principalAmount)} at {f.interestRate}% · matures {f.maturityDate} for {fmt(f.maturityAmount)}</span>
                  </div>
                  <strong>{fmt(f.principalAmount)}</strong>
                </button>
              ))}
              {activeRds.map((r) => (
                <button key={`rd-${r.id}`} className="list-item" title="View details" onClick={() => navigate(`/investments?tab=rd&open=${r.rdNumber}`)}>
                  <div>
                    <div>Recurring deposit <code>{r.rdNumber}</code></div>
                    <span className="muted">{fmt(r.monthlyInstallment)}/month · {r.installmentsPaid}/{r.tenureMonths} paid · matures for {fmt(r.maturityAmount)}</span>
                  </div>
                  <strong>{fmt(r.totalDeposited)}</strong>
                </button>
              ))}
              {activeSips.map((s) => (
                <button key={`sip-${s.id}`} className="list-item" title="View details" onClick={() => navigate(`/investments?tab=sip&open=${s.sipNumber}`)}>
                  <div>
                    <div>SIP · {s.fundName}</div>
                    <span className="muted">{fmt(s.monthlyAmount)}/month · invested {fmt(s.totalInvested)}</span>
                  </div>
                  <strong>{fmt(s.estimatedValue)}</strong>
                </button>
              ))}
            </div>
          )}
        </Panel>

        <Panel title="Insurance" actions={<button className="btn ghost sm" onClick={() => navigate('/insurance')}>View all</button>}>
          {policies.length === 0 ? (
            <span className="muted">No policies yet.</span>
          ) : (
            <div className="list">
              {policies.map((p) => (
                <div key={p.id} className="list-item static">
                  <div>
                    <div>{humanize(p.insuranceType)} cover <code>{p.policyNumber}</code></div>
                    <span className="muted">Cover {fmt(p.coverageAmount)} · premium {fmt(p.premiumAmount)} · ends {p.endDate}</span>
                  </div>
                  <Status value={p.status} />
                </div>
              ))}
            </div>
          )}
        </Panel>

        <Panel title="Recent transactions" actions={<button className="btn ghost sm" onClick={() => navigate('/transactions')}>View all</button>}>
          <DataTable
            rows={transactions}
            empty="No transactions yet."
            columns={[
              { label: 'Date', render: (t) => fmtDate(t.createdAt) },
              { label: 'Details', render: (t) => <>{t.description || humanize(t.type)}<div className="muted">{humanize(t.type)}</div></> },
              {
                label: 'Amount', render: (t) => {
                  // Money leaving one of the customer's accounts is a debit, unless it also lands in one of theirs.
                  const out = t.sourceAccountNumber && myAccounts.has(t.sourceAccountNumber) && !myAccounts.has(t.targetAccountNumber);
                  return <strong className={out ? 'debit' : 'credit'}>{out ? '−' : '+'}{fmt(t.amount)}</strong>;
                }
              }
            ]}
          />
        </Panel>
      </div>
    </div>
  );
}
