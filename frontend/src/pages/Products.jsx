import React, { useCallback, useEffect, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { aboveLimit, apiFetch, approvalLimit, downloadPdfOrCsv, fmt, fmtWhole, hasPerm } from '../api.js';
import { AccountsList, Action, DataTable, DetailDrawer, FeatureTabs, Form, Panel, Status, Tabs, fmtDate, humanize, isAdmin, isStaff, send, useAccounts, useLive, usePaged, useUser, RatesLine } from '../ui.jsx';

const LOAN_TYPES = ['HOME', 'PERSONAL', 'AUTO', 'EDUCATION', 'BUSINESS'];
const INSURANCE_TYPES = ['LIFE', 'HEALTH', 'VEHICLE', 'TERM', 'HOME'];

/* ----------------------------- Cards ----------------------------- */

const FUNDS = [
  'Nifty 50 Index Fund', 'Sensex Index Fund', 'Nifty Next 50 Index Fund', 'Flexi Cap Fund', 'Large Cap Fund', 'Mid Cap Fund',
  'Small Cap Fund', 'ELSS Tax Saver Fund', 'Balanced Advantage Fund', 'Corporate Bond Fund', 'Liquid Fund', 'Gold ETF Fund of Fund'
];

export function CardsPage({ user, run, notify }) {
  const [accounts] = useAccounts();
  return (
    <div>
      <AccountsList accounts={accounts} id="card-accts" />
      <FeatureTabs
        back="All cards"
        tabs={[
          { key: 'debit', label: 'Debit cards', icon: '▭', about: 'Spend from your account. Request a card, block it, or change its daily limit.', render: () => <DebitCards run={run} notify={notify} /> },
          { key: 'credit', label: 'Credit cards', icon: '💳', about: 'Spend now and pay later. Apply for a card, pay your bill, and see statements.', render: () => <CreditCards run={run} notify={notify} /> }
        ]}
      />
    </div>
  );
}

function DebitCards({ run, notify }) {
  const user = useUser();
  const list = usePaged(run, '/api/cards', 10);
  const [limitFor, setLimitFor] = useState(null);
  return (
    <>
      <Panel title="Request a debit card" customerOnly>
        <Form
          submitLabel="Issue card"
          fields={[
            { name: 'linkedAccountNumber', label: 'Linked account', list: 'card-accts', required: true },
            { name: 'dailyLimit', label: 'Daily limit (₹)', type: 'number', min: 1000, required: true, default: '50000' }
          ]}
          onSubmit={async (v) => {
            const res = await run(() => send('/api/cards', v));
            if (res) { notify(`Card ${res.maskedCardNumber} issued`); list.reload(); }
            return res;
          }}
        />
      </Panel>
      <Panel title="Debit cards">
        <DataTable
          pager={list}
          rows={list.items}
          columns={[
            { label: 'Card', render: (c) => <strong>{c.maskedCardNumber}</strong> },
            { label: 'Holder', key: 'cardHolderName' },
            { label: 'Account', key: 'linkedAccountNumber' },
            { label: 'Expiry', key: 'expiryDate' },
            { label: 'Daily limit', render: (c) => fmt(c.dailyLimit) },
            { label: 'Status', render: (c) => <Status value={c.status} /> },
            {
              label: 'Actions', render: (c) => (
                <div className="row">
                  <Action run={run} notify={notify} label={c.status === 'ACTIVE' ? 'Block' : 'Unblock'} tone={c.status === 'ACTIVE' ? 'danger' : 'success'}
                    call={() => send(`/api/cards/${c.id}/status`, { status: c.status === 'ACTIVE' ? 'BLOCKED' : 'ACTIVE' }, 'PATCH')}
                    done="Card status updated" after={list.reload} />
                  {!isStaff(user) && <button className="btn ghost sm" onClick={() => setLimitFor(c)}>Change limit</button>}
                </div>
              )
            }
          ]}
        />
      </Panel>
      {limitFor && (
        <Panel title={`Daily limit for ${limitFor.maskedCardNumber}`} actions={<button className="btn ghost sm" onClick={() => setLimitFor(null)}>Cancel</button>}>
          <Form
            key={limitFor.id}
            inline
            submitLabel="Save limit"
            fields={[{ name: 'dailyLimit', label: 'New daily limit (₹)', type: 'number', min: 1000, required: true, default: String(limitFor.dailyLimit) }]}
            onSubmit={async (v) => {
              const res = await run(() => send(`/api/cards/${limitFor.id}/limit`, v, 'PATCH'));
              if (res) { notify('Limit updated'); setLimitFor(null); list.reload(); }
              return res;
            }}
          />
        </Panel>
      )}
    </>
  );
}

function CreditCards({ run, notify }) {
  const user = useUser();
  const list = usePaged(run, '/api/credit-cards', 10);
  const [selected, setSelected] = useState(null);
  return (
    <>
      <Panel title="Apply for a credit card" customerOnly>
        <Form
          submitLabel="Issue credit card"
          fields={[
            { name: 'linkedAccountNumber', label: 'Linked account (for bill payment)', list: 'card-accts', required: true },
            { name: 'creditLimit', label: 'Credit limit (₹)', type: 'number', min: 10000, max: 200000, required: true, default: '100000', help: 'Up to ₹2,00,000.' }
          ]}
          onSubmit={async (v) => {
            const res = await run(() => send('/api/credit-cards', v));
            if (res) { notify(`Credit card ${res.maskedCardNumber} issued`); list.reload(); }
            return res;
          }}
        />
      </Panel>
      <Panel title="Credit cards">
        <DataTable
          pager={list}
          rows={list.items}
          columns={[
            { label: 'Card', render: (c) => <strong>{c.maskedCardNumber}</strong> },
            { label: 'Holder', key: 'cardHolderName' },
            { label: 'Limit / available', render: (c) => <>{fmt(c.creditLimit)}<div className="muted">{fmt(c.availableLimit)} available</div></> },
            { label: 'Outstanding', render: (c) => <strong>{fmt(c.outstandingBalance)}</strong> },
            { label: 'Points', key: 'rewardPoints' },
            { label: 'Bill day', key: 'billingDay' },
            { label: 'Status', render: (c) => <Status value={c.status} /> },
            { label: '', render: (c) => <button className="btn sm" onClick={() => setSelected(c)}>{isStaff(user) ? 'Statements' : 'Manage'}</button> }
          ]}
        />
      </Panel>
      {selected && <CreditCardDetail key={selected.id} card={selected} run={run} notify={notify} onClose={() => setSelected(null)} onChange={list.reload} />}
    </>
  );
}

function CreditCardDetail({ card, run, notify, onClose, onChange }) {
  const user = useUser();
  const statements = usePaged(run, `/api/credit-cards/${card.id}/statements`, 6);
  const refresh = () => { statements.reload(); onChange(); };
  return (
    <Panel title={`Manage ${card.maskedCardNumber}`} actions={<button className="btn ghost sm" onClick={onClose}>Close</button>}>
      {!isStaff(user) && <div className="grid-2">
        <div>
          <h4>Record a purchase</h4>
          <Form
            submitLabel="Charge card"
            fields={[
              { name: 'merchant', label: 'Merchant', required: true },
              { name: 'amount', label: 'Amount (₹)', type: 'number', min: 1, required: true }
            ]}
            onSubmit={async (v) => {
              const res = await run(() => send(`/api/credit-cards/${card.id}/spend`, v));
              if (res) { notify(`Charged. Outstanding ${fmt(res.outstandingBalance)}`); refresh(); }
              return res;
            }}
          />
        </div>
        <div>
          <h4>Pay the card bill</h4>
          <Form
            submitLabel="Pay from linked account"
            tone="success"
            fields={[{ name: 'amount', label: 'Amount (₹)', type: 'number', min: 1, required: true, default: String(card.outstandingBalance || '') }]}
            onSubmit={async (v) => {
              const res = await run(() => send(`/api/credit-cards/${card.id}/pay`, v));
              if (res) { notify(`Paid. Outstanding ${fmt(res.outstandingBalance)}`); refresh(); }
              return res;
            }}
          />
        </div>
      </div>}
      <div className="row" style={{ justifyContent: 'space-between', margin: '1rem 0 0.5rem' }}>
        <h4>Statements</h4>
        <Action run={run} notify={notify} label="Generate statement now" tone="" call={() => send(`/api/credit-cards/${card.id}/generate-statement`)}
          done={(s) => `Statement ${s.statementNumber} generated`} after={refresh} />
      </div>
      <DataTable
        pager={statements}
        rows={statements.items}
        columns={[
          { label: 'Statement', render: (s) => <code>{s.statementNumber}</code> },
          { label: 'Date', key: 'statementDate' },
          { label: 'Due', key: 'dueDate' },
          { label: 'Total due', render: (s) => fmt(s.totalDue) },
          { label: 'Minimum due', render: (s) => fmt(s.minimumDue) },
          { label: 'Late fee', render: (s) => (s.lateFeeApplied ? 'Yes' : 'No') },
          { label: 'Paid', render: (s) => <Status value={s.paid ? 'SETTLED' : 'PENDING'} /> }
        ]}
      />
    </Panel>
  );
}

/* ----------------------------- Loans ----------------------------- */

export function LoansPage({ user, run, notify }) {
  const [accounts, reloadAccounts] = useAccounts();
  const list = usePaged(run, '/api/loans', 10);
  const canReview = hasPerm(user, 'MANAGE_LOANS');
  const refresh = () => { list.reload(); reloadAccounts(); };
  return (
    <div>
      <AccountsList accounts={accounts} id="loan-accts" />
      <Tabs
        tabs={[
          {
            key: 'list', label: canReview ? 'All loans' : 'My loans', render: () => (
              <Panel>
                <DataTable
                  pager={list}
                  rows={list.items}
                  columns={[
                    { label: 'Loan #', render: (l) => <code>{l.loanNumber}</code> },
                    ...(isStaff(user) ? [{ label: 'Customer', key: 'customerName' }] : []),
                    { label: 'Type', key: 'loanType' },
                    { label: 'Principal', render: (l) => fmt(l.principalAmount) },
                    { label: 'Rate', render: (l) => `${l.annualInterestRate}%` },
                    { label: 'EMI', render: (l) => <>{fmt(l.emiAmount)}<div className="muted">{l.emisPaid}/{l.tenureMonths} paid</div></> },
                    { label: 'Outstanding', render: (l) => fmt(l.remainingPrincipal) },
                    { label: 'Status', render: (l) => <Status value={l.status} /> },
                    {
                      label: 'Actions', render: (l) => (
                        <div className="row">
                          <button className="btn ghost sm" onClick={() => downloadPdfOrCsv(`/api/statements/loan/${l.loanNumber}/amortization/pdf`, `amortization-${l.loanNumber}.pdf`).catch((e) => notify(e.message, true))}>Schedule PDF</button>
                          {l.status === 'APPROVED' && (
                            <Action customerOnly run={run} notify={notify} label="Pay EMI" tone="success" call={() => send(`/api/loans/${l.loanNumber}/pay-emi`)}
                              done={(r) => `EMI paid. ${fmt(r.remainingPrincipal)} left`} after={refresh} />
                          )}
                          {l.status === 'PENDING' && canReview && (aboveLimit(user, 'loan', l.principalAmount) ? (
                            <>
                              <span className="badge warn" title={`Your approval limit is ${fmtWhole(approvalLimit(user, 'loan'))}`}>Above your {fmtWhole(approvalLimit(user, 'loan'))} limit</span>
                              <Action run={run} notify={notify} label="Send to Branch Manager" call={() => send(`/api/approvals/loans/${l.loanNumber}`)} done={(r) => `Sent to the Branch Manager for approval (${r.requestNumber})`} after={refresh} />
                              <Action run={run} notify={notify} label="Reject" tone="danger" call={() => send(`/api/loans/${l.loanNumber}/review`, { approve: false }, 'PATCH')} done="Loan rejected" after={refresh} />
                            </>
                          ) : (
                            <>
                              <Action run={run} notify={notify} label="Approve" tone="success" call={() => send(`/api/loans/${l.loanNumber}/review`, { approve: true }, 'PATCH')} done="Loan approved and disbursed" after={refresh} />
                              <Action run={run} notify={notify} label="Reject" tone="danger" call={() => send(`/api/loans/${l.loanNumber}/review`, { approve: false }, 'PATCH')} done="Loan rejected" after={refresh} />
                              <Action run={run} notify={notify} label="Send to checker" call={() => send(`/api/approvals/loans/${l.loanNumber}`)} done={(r) => `Sent for approval (${r.requestNumber})`} after={refresh} />
                            </>
                          ))}
                        </div>
                      )
                    }
                  ]}
                />
              </Panel>
            )
          },
          {
            key: 'apply', label: 'Apply for a loan', show: !isStaff(user), render: () => (
              <Panel title="Loan application">
                <RatesLine codes={['LOAN_HOME', 'LOAN_EDUCATION', 'LOAN_AUTO', 'LOAN_BUSINESS', 'LOAN_PERSONAL']} labels={['Home', 'Education', 'Car', 'Business', 'Personal']} />
                <Form
                  submitLabel="Submit application"
                  tone="success"
                  fields={[
                    { name: 'linkedAccountNumber', label: 'Disburse to account', list: 'loan-accts', required: true },
                    { name: 'loanType', label: 'Loan type', type: 'select', options: LOAN_TYPES, required: true, default: 'PERSONAL' },
                    { name: 'principalAmount', label: 'Amount (₹)', type: 'number', min: 1000, required: true },
                    { name: 'tenureMonths', label: 'Tenure (months)', type: 'number', min: 3, max: 360, required: true, default: '36' },
                    { name: 'purpose', label: 'Purpose', type: 'textarea' }
                  ]}
                  onSubmit={async (v) => {
                    const res = await run(() => send('/api/loans/apply', v));
                    if (res) { notify(`Application ${res.loanNumber} submitted. EMI ${fmt(res.emiAmount)}`); list.reload(); }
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

/* --------------------------- Investments --------------------------- */

const INV_KINDS = {
  fd: { url: '/api/fds', idKey: 'fdNumber', title: 'Fixed deposits', short: 'FD', about: 'Lock in one amount for a set time and earn fixed interest.' },
  rd: { url: '/api/rds', idKey: 'rdNumber', title: 'Recurring deposits', short: 'RD', about: 'Save a fixed amount every month and earn interest.' },
  sip: { url: '/api/sips', idKey: 'sipNumber', title: 'SIP plans', short: 'SIP', about: 'Invest a fixed amount in a mutual fund every month.' },
  swp: { url: '/api/swps', idKey: 'swpNumber', title: 'SWP plans', short: 'SWP', about: 'Invest a lump sum and get a regular payout from it.' }
};

const sumOf = (rows, pick) => rows.reduce((s, r) => s + Number(pick(r) || 0), 0);
const pct = (a, b) => (Number(b) ? (Number(a) / Number(b)) * 100 : 0);
const daysBetween = (from, to) => Math.round((new Date(to) - new Date(from)) / 86400000);
const todayIso = () => new Date().toISOString().slice(0, 10);
const daysLeftText = (date) => {
  if (!date) return null;
  const d = daysBetween(todayIso(), date);
  if (d < 0) return `${-d} days ago`;
  if (d === 0) return 'today';
  return `in ${d} day${d === 1 ? '' : 's'}`;
};

/** Every plan of each kind (not just the current table page), for the summary cards and details. */
function useAllInvestments() {
  const [data, setData] = useState({ fd: [], rd: [], sip: [], swp: [] });
  const [loaded, setLoaded] = useState(false);
  const reload = useCallback(() => {
    const kinds = Object.keys(INV_KINDS);
    return Promise.all(kinds.map((k) => apiFetch(`${INV_KINDS[k].url}?page=0&size=100`).then((d) => d?.content || []).catch(() => null)))
      // A list that failed to load keeps the plans already on screen.
      .then((lists) => { setData((old) => Object.fromEntries(kinds.map((k, i) => [k, lists[i] || old[k]]))); setLoaded(true); });
  }, []);
  useEffect(() => { reload(); }, [reload]);
  useLive(reload);
  return { ...data, loaded, reload };
}

export function InvestmentsPage({ user, run, notify }) {
  const [accounts, reloadAccounts] = useAccounts();
  const all = useAllInvestments();
  const [params, setParams] = useSearchParams();
  const tab = INV_KINDS[params.get('tab')] ? params.get('tab') : 'fd';
  const openId = params.get('open');
  const [version, setVersion] = useState(0);

  const setParam = (changes) => {
    const next = new URLSearchParams(params);
    Object.entries(changes).forEach(([k, v]) => (v ? next.set(k, v) : next.delete(k)));
    setParams(next, { replace: false });
  };
  const openDetail = (kind, item) => setParam({ tab: kind, open: item[INV_KINDS[kind].idKey] });
  const closeDetail = () => setParam({ open: null });
  // After any action: refresh the summary, the open table and balances.
  const refreshAll = () => { all.reload(); reloadAccounts(); setVersion((v) => v + 1); };

  const props = { user, run, notify, onMoney: refreshAll, onOpen: openDetail, version };
  const openItem = openId ? all[tab].find((x) => x[INV_KINDS[tab].idKey] === openId) : null;

  const active = (k) => all[k].filter((x) => x.status === 'ACTIVE');
  const cards = [
    { k: 'fd', total: sumOf(active('fd'), (f) => f.principalAmount), line: (f) => `${fmt(f.principalAmount)} · matures ${f.maturityDate}` },
    { k: 'rd', total: sumOf(active('rd'), (r) => r.totalDeposited), line: (r) => `${fmt(r.monthlyInstallment)}/month · ${r.installmentsPaid}/${r.tenureMonths} paid` },
    { k: 'sip', total: sumOf(active('sip'), (s) => s.estimatedValue), line: (s) => `${s.fundName} · ${fmt(s.monthlyAmount)}/month` },
    { k: 'swp', total: sumOf(active('swp'), (s) => s.remainingCorpus), line: (s) => `${s.fundName} · ${fmt(s.remainingCorpus)} left` }
  ];
  const totalLabel = { fd: 'invested', rd: 'deposited', sip: 'current value', swp: 'corpus left' };

  const staff = isStaff(user);
  const summary = (
    <div className="inv-cards">
      {cards.map(({ k, total, line }) => (
        <div key={k} className={`inv-card ${staff && tab === k ? 'active' : ''}`} role="button" tabIndex={0}
          onClick={() => setParam({ tab: k, open: null })}
          onKeyDown={(e) => { if (e.key === 'Enter' && e.target === e.currentTarget) setParam({ tab: k, open: null }); }}>
          <span className="inv-title">{INV_KINDS[k].title} <span className="badge">{all[k].length}</span></span>
          {!staff && <span className="muted">{INV_KINDS[k].about}</span>}
          <strong>{fmt(total)}</strong>
          <span className="muted small">{active(k).length} active · {totalLabel[k]}</span>
          {all[k].length > 0 && (
            <div className="inv-items">
              {all[k].slice(0, 3).map((x) => (
                <button key={x.id} type="button" className="inv-item" title="View details"
                  onClick={(e) => { e.stopPropagation(); openDetail(k, x); }}>
                  <span><code>{x[INV_KINDS[k].idKey]}</code> <span className="muted small">{line(x)}</span></span>
                  <span aria-hidden="true">›</span>
                </button>
              ))}
              {all[k].length > 3 && <span className="muted small">+ {all[k].length - 3} more{staff && ' below'}</span>}
            </div>
          )}
          {all.loaded && all[k].length === 0 && <span className="muted small" style={{ marginTop: '0.4rem' }}>None yet.</span>}
        </div>
      ))}
    </div>
  );

  return (
    <div>
      <AccountsList accounts={accounts} id="inv-accts" />
      {staff && summary}
      <FeatureTabs
        back="All savings & investments"
        landing={summary}
        tabs={[
          { key: 'fd', label: 'Fixed deposits', about: INV_KINDS.fd.about, render: () => <FdTab {...props} /> },
          { key: 'rd', label: 'Recurring deposits', about: INV_KINDS.rd.about, render: () => <RdTab {...props} /> },
          { key: 'sip', label: 'SIP (mutual funds)', about: INV_KINDS.sip.about, render: () => <SipTab {...props} /> },
          { key: 'swp', label: 'SWP (regular payouts)', about: INV_KINDS.swp.about, render: () => <SwpTab {...props} /> }
        ]}
      />
      {openItem && tab === 'fd' && <FdDetail fd={openItem} {...props} onClose={closeDetail} />}
      {openItem && tab === 'rd' && <RdDetail rd={openItem} {...props} onClose={closeDetail} />}
      {openItem && tab === 'sip' && <SipDetail sip={openItem} {...props} onClose={closeDetail} />}
      {openItem && tab === 'swp' && <SwpDetail swp={openItem} {...props} onClose={closeDetail} />}
    </div>
  );
}

/** usePaged that also reloads whenever the page bumps `version` after an action. */
function useInvList(run, url, version) {
  const list = usePaged(run, url, 10);
  useEffect(() => { if (version) list.reload(); }, [version]);
  return list;
}

function FdDetail({ fd, user, run, notify, onMoney, onClose }) {
  const interest = Number(fd.maturityAmount) - Number(fd.principalAmount);
  const totalDays = daysBetween(fd.startDate, fd.maturityDate);
  const elapsed = Math.max(0, daysBetween(fd.startDate, todayIso()));
  return (
    <DetailDrawer
      title={`Fixed deposit ${fd.fdNumber}`}
      subtitle={isStaff(user) ? fd.customerName : `Funded from account ${fd.linkedAccountNumber}`}
      status={fd.status}
      highlight={[['You invested', fmt(fd.principalAmount)], ['You get at maturity', fmt(fd.maturityAmount)], ['Interest earned', fmt(interest)]]}
      progress={fd.status === 'ACTIVE' && totalDays > 0 ? { label: 'Time to maturity', value: pct(elapsed, totalDays), caption: `Matures ${daysLeftText(fd.maturityDate)}` } : null}
      sections={[
        { title: 'Deposit', rows: [['FD number', <code>{fd.fdNumber}</code>], ['Interest rate', `${fd.interestRate}% a year`], ['Tenure', `${fd.tenureMonths} months`], ['Start date', fd.startDate], ['Maturity date', fd.maturityDate]] },
        { title: 'Account', rows: [isStaff(user) && ['Customer', `${fd.customerName} (#${fd.customerId})`], ['Linked account', fd.linkedAccountNumber], ['Opened on', fmtDate(fd.createdAt)]] }
      ]}
      actions={fd.status === 'ACTIVE' && (
        <Action customerOnly run={run} notify={notify} label="Withdraw early" tone="warning" confirm={`Break FD ${fd.fdNumber} early? A penalty may apply and you'll earn less interest.`}
          call={() => send(`/api/fds/${fd.fdNumber}/withdraw`)} done="FD closed and paid out" after={() => { onMoney(); onClose(); }} />
      )}
      onClose={onClose}
    />
  );
}

function RdDetail({ rd, user, run, notify, onMoney, onClose }) {
  const plannedDeposits = Number(rd.monthlyInstallment) * Number(rd.tenureMonths);
  const left = Math.max(0, rd.tenureMonths - rd.installmentsPaid);
  return (
    <DetailDrawer
      title={`Recurring deposit ${rd.rdNumber}`}
      subtitle={isStaff(user) ? rd.customerName : `Paid from account ${rd.linkedAccountNumber}`}
      status={rd.status}
      highlight={[['Deposited so far', fmt(rd.totalDeposited)], ['You get at maturity', fmt(rd.maturityAmount)], ['Interest you earn', fmt(Number(rd.maturityAmount) - plannedDeposits)]]}
      progress={{ label: 'Instalments paid', value: pct(rd.installmentsPaid, rd.tenureMonths), caption: `${rd.installmentsPaid} of ${rd.tenureMonths} · ${left} left` }}
      sections={[
        { title: 'Plan', rows: [['RD number', <code>{rd.rdNumber}</code>], ['Monthly instalment', fmt(rd.monthlyInstallment)], ['Interest rate', `${rd.interestRate}% a year`], ['Tenure', `${rd.tenureMonths} months`], ['Total you will deposit', fmt(plannedDeposits)]] },
        { title: 'Dates', rows: [['Next instalment', rd.status === 'ACTIVE' && rd.nextInstallmentDate ? `${rd.nextInstallmentDate} (${daysLeftText(rd.nextInstallmentDate)})` : '—'], ['Maturity date', rd.maturityDate], ['Opened on', fmtDate(rd.createdAt)]] },
        { title: 'Account', rows: [isStaff(user) && ['Customer', rd.customerName], ['Linked account', rd.linkedAccountNumber]] }
      ]}
      actions={rd.status === 'ACTIVE' && (
        <>
          <Action customerOnly run={run} notify={notify} label="Pay instalment now" tone="success" call={() => send(`/api/rds/${rd.rdNumber}/installment`)} done="Instalment paid" after={onMoney} />
          <Action customerOnly run={run} notify={notify} label="Close RD" tone="warning" confirm={`Close RD ${rd.rdNumber}? You'll be paid what you've deposited plus interest so far.`} call={() => send(`/api/rds/${rd.rdNumber}/withdraw`)} done="RD closed and paid out" after={() => { onMoney(); onClose(); }} />
        </>
      )}
      onClose={onClose}
    />
  );
}

function SipDetail({ sip, user, run, notify, onMoney, onClose }) {
  const gain = Number(sip.estimatedValue) - Number(sip.totalInvested);
  const gainPct = pct(gain, sip.totalInvested);
  return (
    <DetailDrawer
      title={sip.fundName}
      subtitle={`SIP ${sip.sipNumber}${isStaff(user) ? ` · ${sip.customerName}` : ''}`}
      status={sip.status}
      highlight={[['Invested', fmt(sip.totalInvested)], ['Current value (est.)', fmt(sip.estimatedValue)], ['Gain', <span className={gain >= 0 ? 'credit' : 'debit'}>{gain >= 0 ? '+' : '−'}{fmt(Math.abs(gain))} ({gainPct.toFixed(1)}%)</span>]]}
      progress={{ label: 'Instalments invested', value: pct(sip.installmentsPaid, sip.totalInstallments), caption: `${sip.installmentsPaid} of ${sip.totalInstallments}` }}
      sections={[
        { title: 'Plan', rows: [['SIP number', <code>{sip.sipNumber}</code>], ['Fund', sip.fundName], ['Monthly amount', fmt(sip.monthlyAmount)], ['Expected return', sip.expectedAnnualReturn != null ? `${sip.expectedAnnualReturn}% a year` : '—'], ['Total you plan to invest', fmt(Number(sip.monthlyAmount) * Number(sip.totalInstallments))]] },
        { title: 'Dates', rows: [['Next instalment', sip.status === 'ACTIVE' && sip.nextInstallmentDate ? `${sip.nextInstallmentDate} (${daysLeftText(sip.nextInstallmentDate)})` : '—'], ['Started on', fmtDate(sip.createdAt)]] },
        { title: 'Account', rows: [isStaff(user) && ['Customer', `${sip.customerName} (#${sip.customerId})`], ['Debit account', sip.linkedAccountNumber]] }
      ]}
      actions={(
        <>
          {sip.status === 'ACTIVE' && <Action customerOnly run={run} notify={notify} label="Invest instalment now" tone="success" call={() => send(`/api/sips/${sip.sipNumber}/installment`)} done="Instalment invested" after={onMoney} />}
          <PlanStatusButtons run={run} notify={notify} url={`/api/sips/${sip.sipNumber}/status`} status={sip.status} after={onMoney} />
        </>
      )}
      onClose={onClose}
    />
  );
}

function SwpDetail({ swp, user, run, notify, onMoney, onClose }) {
  const withdrawn = Number(swp.initialCorpus) - Number(swp.remainingCorpus);
  const payoutsLeft = Number(swp.withdrawalAmount) > 0 ? Math.floor(Number(swp.remainingCorpus) / Number(swp.withdrawalAmount)) : 0;
  return (
    <DetailDrawer
      title={swp.fundName}
      subtitle={`SWP ${swp.swpNumber}${isStaff(user) ? ` · ${swp.customerName}` : ''}`}
      status={swp.status}
      highlight={[['Corpus left', fmt(swp.remainingCorpus)], ['Paid out so far', fmt(withdrawn)], ['Each payout', `${fmt(swp.withdrawalAmount)} ${humanize(swp.frequency).toLowerCase()}`]]}
      progress={{ label: 'Corpus used', value: pct(withdrawn, swp.initialCorpus), caption: `About ${payoutsLeft} payout${payoutsLeft === 1 ? '' : 's'} left` }}
      sections={[
        { title: 'Plan', rows: [['SWP number', <code>{swp.swpNumber}</code>], ['Fund', swp.fundName], ['Starting corpus', fmt(swp.initialCorpus)], ['Frequency', humanize(swp.frequency)], ['Payouts completed', swp.payoutsCompleted]] },
        { title: 'Dates', rows: [['Next payout', swp.status === 'ACTIVE' && swp.nextPayoutDate ? `${swp.nextPayoutDate} (${daysLeftText(swp.nextPayoutDate)})` : '—'], ['Started on', fmtDate(swp.createdAt)]] },
        { title: 'Account', rows: [isStaff(user) && ['Customer', `${swp.customerName} (#${swp.customerId})`], ['Payouts go to', swp.linkedAccountNumber]] }
      ]}
      actions={(
        <>
          {swp.status === 'ACTIVE' && (!swp.nextPayoutDate || swp.nextPayoutDate <= new Date().toISOString().slice(0, 10)) && <Action customerOnly run={run} notify={notify} label="Run payout now" tone="success" call={() => send(`/api/swps/${swp.swpNumber}/payout`)} done="Payout credited" after={onMoney} />}
          <PlanStatusButtons run={run} notify={notify} url={`/api/swps/${swp.swpNumber}/status`} status={swp.status} after={onMoney} />
        </>
      )}
      onClose={onClose}
    />
  );
}

function FdTab({ user, run, notify, onMoney, onOpen, version }) {
  const list = useInvList(run, '/api/fds', version);
  return (
    <>
      <Panel title="Fixed deposits" subtitle="Click any deposit to see its full details.">
        <DataTable
          pager={list}
          rows={list.items}
          empty="No fixed deposits yet. Open one below."
          onRowClick={(f) => onOpen('fd', f)}
          columns={[
            { label: 'FD #', render: (f) => <code>{f.fdNumber}</code> },
            ...(isStaff(user) ? [{ label: 'Customer', key: 'customerName' }] : []),
            { label: 'Principal', render: (f) => fmt(f.principalAmount) },
            { label: 'Rate', render: (f) => `${f.interestRate}%` },
            { label: 'Tenure', render: (f) => `${f.tenureMonths} mo` },
            { label: 'Maturity', render: (f) => <>{fmt(f.maturityAmount)}<div className="muted">{f.maturityDate}</div></> },
            { label: 'Status', render: (f) => <Status value={f.status} /> },
            { label: '', render: (f) => <button type="button" className="btn ghost sm" onClick={() => onOpen('fd', f)}>Details ›</button> }
          ]}
        />
      </Panel>
      <Panel title="Open a fixed deposit" customerOnly>
        <RatesLine codes={['FD_UNDER_1Y', 'FD_1Y_TO_2Y', 'FD_2Y_PLUS']} labels={['Under 1 year', '1 to 2 years', '2 years or more']} />
        <Form
          submitLabel="Open FD"
          tone="success"
          fields={[
            { name: 'linkedAccountNumber', label: 'Fund from account', list: 'inv-accts', required: true },
            { name: 'principalAmount', label: 'Amount (₹)', type: 'number', min: 1000, required: true },
            { name: 'tenureMonths', label: 'Tenure (months)', type: 'number', min: 3, max: 120, required: true, default: '12' }
          ]}
          onSubmit={async (v) => {
            const res = await run(() => send('/api/fds', v));
            if (res) { notify(`FD ${res.fdNumber} opened at ${res.interestRate}%`); onMoney(); }
            return res;
          }}
        />
      </Panel>
    </>
  );
}

function RdTab({ user, run, notify, onMoney, onOpen, version }) {
  const list = useInvList(run, '/api/rds', version);
  return (
    <>
      <Panel title="Recurring deposits" subtitle="Click any deposit to see its full details.">
        <DataTable
          pager={list}
          rows={list.items}
          empty="No recurring deposits yet. Open one below."
          onRowClick={(r) => onOpen('rd', r)}
          columns={[
            { label: 'RD #', render: (r) => <code>{r.rdNumber}</code> },
            ...(isStaff(user) ? [{ label: 'Customer', key: 'customerName' }] : []),
            { label: 'Instalment', render: (r) => `${fmt(r.monthlyInstallment)}/mo` },
            { label: 'Paid', render: (r) => `${r.installmentsPaid}/${r.tenureMonths}` },
            { label: 'Deposited', render: (r) => fmt(r.totalDeposited) },
            { label: 'Maturity', render: (r) => <>{fmt(r.maturityAmount)}<div className="muted">{r.maturityDate}</div></> },
            { label: 'Status', render: (r) => <Status value={r.status} /> },
            { label: '', render: (r) => <button type="button" className="btn ghost sm" onClick={() => onOpen('rd', r)}>Details ›</button> }
          ]}
        />
      </Panel>
      <Panel title="Open a recurring deposit" customerOnly>
        <RatesLine codes={['RD_UNDER_1Y', 'RD_1Y_PLUS']} labels={['Under 1 year', '1 year or more']} />
        <Form
          submitLabel="Open RD"
          tone="success"
          fields={[
            { name: 'linkedAccountNumber', label: 'Debit account', list: 'inv-accts', required: true },
            { name: 'monthlyInstallment', label: 'Monthly instalment (₹)', type: 'number', min: 500, required: true },
            { name: 'tenureMonths', label: 'Tenure (months)', type: 'number', min: 1, max: 120, required: true, default: '12' }
          ]}
          onSubmit={async (v) => {
            const res = await run(() => send('/api/rds', v));
            if (res) { notify(`RD ${res.rdNumber} opened`); onMoney(); }
            return res;
          }}
        />
      </Panel>
    </>
  );
}

function PlanStatusButtons({ run, notify, url, status, after }) {
  const next = status === 'ACTIVE' ? [['PAUSED', 'Pause', 'warning'], ['CANCELLED', 'Cancel plan', 'danger']]
    : status === 'PAUSED' ? [['ACTIVE', 'Resume', 'success'], ['CANCELLED', 'Cancel plan', 'danger']] : [];
  return next.map(([s, label, tone]) => (
    <Action customerOnly key={s} run={run} notify={notify} label={label} tone={tone} confirm={s === 'CANCELLED' ? 'Cancel this plan? This cannot be undone.' : undefined}
      call={() => send(url, { status: s }, 'PATCH')} done={`Plan ${humanize(s).toLowerCase()}`} after={after} />
  ));
}

function SipTab({ user, run, notify, onMoney, onOpen, version }) {
  const list = useInvList(run, '/api/sips', version);
  return (
    <>
      <Panel title="SIP plans" subtitle="Click any plan to see its full details.">
        <DataTable
          pager={list}
          rows={list.items}
          empty="No SIPs yet. Start one below."
          onRowClick={(s) => onOpen('sip', s)}
          columns={[
            { label: 'SIP #', render: (s) => <code>{s.sipNumber}</code> },
            ...(isStaff(user) ? [{ label: 'Customer', key: 'customerName' }] : []),
            { label: 'Fund', key: 'fundName' },
            { label: 'Monthly', render: (s) => fmt(s.monthlyAmount) },
            { label: 'Paid', render: (s) => `${s.installmentsPaid}/${s.totalInstallments}` },
            { label: 'Invested / value', render: (s) => <>{fmt(s.totalInvested)}<div className="muted">≈ {fmt(s.estimatedValue)}</div></> },
            { label: 'Status', render: (s) => <Status value={s.status} /> },
            { label: '', render: (s) => <button type="button" className="btn ghost sm" onClick={() => onOpen('sip', s)}>Details ›</button> }
          ]}
        />
      </Panel>
      <Panel title="Start a SIP" customerOnly>
        <Form
          submitLabel="Start SIP"
          tone="success"
          fields={[
            { name: 'linkedAccountNumber', label: 'Debit account', list: 'inv-accts', required: true },
            { name: 'fundName', label: 'Mutual fund', placeholder: 'Pick or type a fund', required: true, suggest: FUNDS },
            { name: 'monthlyAmount', label: 'Monthly amount (₹)', type: 'number', min: 100, required: true },
            { name: 'totalInstallments', label: 'Number of instalments', type: 'number', min: 1, max: 360, required: true, default: '12' }
          ]}
          onSubmit={async (v) => {
            const res = await run(() => send('/api/sips', v));
            if (res) { notify(`SIP ${res.sipNumber} started`); onMoney(); }
            return res;
          }}
        />
      </Panel>
    </>
  );
}

function SwpTab({ user, run, notify, onMoney, onOpen, version }) {
  const list = useInvList(run, '/api/swps', version);
  return (
    <>
      <Panel title="SWP plans" subtitle="Click any plan to see its full details.">
        <DataTable
          pager={list}
          rows={list.items}
          empty="No SWPs yet. Start one below."
          onRowClick={(s) => onOpen('swp', s)}
          columns={[
            { label: 'SWP #', render: (s) => <code>{s.swpNumber}</code> },
            ...(isStaff(user) ? [{ label: 'Customer', key: 'customerName' }] : []),
            { label: 'Fund', key: 'fundName' },
            { label: 'Corpus left', render: (s) => <>{fmt(s.remainingCorpus)}<div className="muted">of {fmt(s.initialCorpus)}</div></> },
            { label: 'Payout', render: (s) => `${fmt(s.withdrawalAmount)} ${humanize(s.frequency).toLowerCase()}` },
            { label: 'Status', render: (s) => <Status value={s.status} /> },
            { label: '', render: (s) => <button type="button" className="btn ghost sm" onClick={() => onOpen('swp', s)}>Details ›</button> }
          ]}
        />
      </Panel>
      <Panel customerOnly title="Start a systematic withdrawal plan" subtitle="Move a lump sum into a fund and get a fixed amount paid back to your account regularly.">
        <Form
          submitLabel="Start SWP"
          tone="success"
          fields={[
            { name: 'linkedAccountNumber', label: 'Account (funds corpus, receives payouts)', list: 'inv-accts', required: true },
            { name: 'fundName', label: 'Fund', placeholder: 'Pick or type a fund', required: true, suggest: FUNDS },
            { name: 'initialCorpus', label: 'Initial corpus (₹)', type: 'number', min: 5000, required: true },
            { name: 'withdrawalAmount', label: 'Payout per period (₹)', type: 'number', min: 100, required: true },
            { name: 'frequency', label: 'Frequency', type: 'select', options: ['MONTHLY', 'QUARTERLY'], required: true, default: 'MONTHLY' }
          ]}
          onSubmit={async (v) => {
            const res = await run(() => send('/api/swps', v));
            if (res) { notify(`SWP ${res.swpNumber} started`); onMoney(); }
            return res;
          }}
        />
      </Panel>
    </>
  );
}

/* ---------------------------- Insurance ---------------------------- */

export function InsurancePage({ user, run, notify }) {
  const [accounts, reloadAccounts] = useAccounts();
  const policies = usePaged(run, '/api/insurance/policies', 10);
  const claims = usePaged(run, '/api/insurance/claims', 10);
  const [claimFor, setClaimFor] = useState(null);
  const [reviewing, setReviewing] = useState(null);
  const canReview = hasPerm(user, 'MANAGE_INSURANCE');

  return (
    <div>
      <AccountsList accounts={accounts} id="ins-accts" />
      <Tabs
        tabs={[
          {
            key: 'policies', label: 'Policies', render: () => (
              <>
                <Panel>
                  <DataTable
                    pager={policies}
                    rows={policies.items}
                    columns={[
                      { label: 'Policy #', render: (p) => <code>{p.policyNumber}</code> },
                      ...(isStaff(user) ? [{ label: 'Customer', key: 'customerName' }] : []),
                      { label: 'Type', key: 'insuranceType' },
                      { label: 'Cover', render: (p) => fmt(p.coverageAmount) },
                      { label: 'Premium', render: (p) => <>{fmt(p.premiumAmount)}<div className="muted">next {p.nextPremiumDate}</div></> },
                      { label: 'Term', render: (p) => `${p.startDate} → ${p.endDate}` },
                      { label: 'Status', render: (p) => <Status value={p.status} /> },
                      {
                        label: 'Actions', render: (p) => (
                          <div className="row">
                            {p.status !== 'CANCELLED' && <Action customerOnly run={run} notify={notify} label="Pay premium" tone="success" call={() => send(`/api/insurance/policies/${p.policyNumber}/pay-premium`)} done="Premium paid" after={() => { policies.reload(); reloadAccounts(); }} />}
                            {p.status === 'ACTIVE' && !isStaff(user) && <button className="btn ghost sm" onClick={() => setClaimFor(p)}>File claim</button>}
                          </div>
                        )
                      }
                    ]}
                  />
                </Panel>
                {claimFor && (
                  <Panel title={`File a claim on ${claimFor.policyNumber}`} actions={<button className="btn ghost sm" onClick={() => setClaimFor(null)}>Cancel</button>}>
                    <Form
                      key={claimFor.id}
                      submitLabel="Submit claim"
                      fields={[
                        { name: 'claimAmount', label: 'Claim amount (₹)', type: 'number', min: 100, required: true },
                        { name: 'reason', label: 'What happened?', type: 'textarea', required: true }
                      ]}
                      onSubmit={async (v) => {
                        const res = await run(() => send(`/api/insurance/policies/${claimFor.policyNumber}/claims`, v));
                        if (res) { notify(`Claim ${res.claimNumber} submitted`); setClaimFor(null); claims.reload(); }
                        return res;
                      }}
                    />
                  </Panel>
                )}
              </>
            )
          },
          {
            key: 'buy', label: 'Buy a policy', show: !isStaff(user), render: () => (
              <Panel title="Buy an insurance policy">
                <Form
                  submitLabel="Buy policy"
                  tone="success"
                  fields={[
                    { name: 'linkedAccountNumber', label: 'Pay premiums from', list: 'ins-accts', required: true },
                    { name: 'insuranceType', label: 'Type', type: 'select', options: INSURANCE_TYPES, required: true, default: 'HEALTH' },
                    { name: 'coverageAmount', label: 'Cover amount (₹)', type: 'number', min: 10000, required: true },
                    { name: 'tenureYears', label: 'Term (years)', type: 'number', min: 1, max: 40, required: true, default: '10' }
                  ]}
                  onSubmit={async (v) => {
                    const res = await run(() => send('/api/insurance/policies', v));
                    if (res) { notify(`Policy ${res.policyNumber} issued. Premium ${fmt(res.premiumAmount)}`); policies.reload(); reloadAccounts(); }
                    return res;
                  }}
                />
              </Panel>
            )
          },
          {
            key: 'claims', label: 'Claims', render: () => (
              <>
                <Panel>
                  <DataTable
                    pager={claims}
                    rows={claims.items}
                    columns={[
                      { label: 'Claim #', render: (c) => <code>{c.claimNumber}</code> },
                      { label: 'Policy', key: 'policyNumber' },
                      ...(isStaff(user) ? [{ label: 'Customer', key: 'customerName' }] : []),
                      { label: 'Claimed', render: (c) => fmt(c.claimAmount) },
                      { label: 'Approved', render: (c) => (c.approvedAmount != null ? fmt(c.approvedAmount) : '—') },
                      { label: 'Reason', key: 'reason' },
                      { label: 'Filed', render: (c) => fmtDate(c.createdAt) },
                      { label: 'Status', render: (c) => <Status value={c.status} /> },
                      { label: '', render: (c) => c.status === 'SUBMITTED' && canReview && <button className="btn sm" onClick={() => setReviewing(c)}>Review</button> }
                    ]}
                  />
                </Panel>
                {reviewing && (
                  <Panel title={`Review claim ${reviewing.claimNumber}`} actions={<button className="btn ghost sm" onClick={() => setReviewing(null)}>Cancel</button>}>
                    <p className="muted" style={{ marginBottom: '0.75rem' }}>{reviewing.reason}</p>
                    {approvalLimit(user, 'claim') != null && (
                      <p className={aboveLimit(user, 'claim', reviewing.claimAmount) ? 'panel notice' : 'muted'} style={{ marginBottom: '0.75rem' }}>
                        You can approve payouts up to {fmtWhole(approvalLimit(user, 'claim'))}. A bigger payout needs the Branch Manager.
                      </p>
                    )}
                    <Form
                      key={reviewing.id}
                      submitLabel="Save decision"
                      fields={[
                        { name: 'approve', label: 'Decision', type: 'select', options: [['true', 'Approve and pay out'], ['false', 'Reject']], required: true, default: 'true' },
                        { name: 'approvedAmount', label: 'Approved amount (₹)', type: 'number', min: 0, default: String(reviewing.claimAmount) }
                      ]}
                      onSubmit={async (v) => {
                        const body = { approve: v.approve === 'true', approvedAmount: v.approve === 'true' ? v.approvedAmount : null };
                        const res = await run(() => send(`/api/insurance/claims/${reviewing.claimNumber}/review`, body, 'PATCH'));
                        if (res) { notify(`Claim ${res.status.toLowerCase()}`); setReviewing(null); claims.reload(); }
                        return res;
                      }}
                    />
                  </Panel>
                )}
              </>
            )
          }
        ]}
      />
    </div>
  );
}
