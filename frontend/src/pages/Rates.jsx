import React from 'react';
import { hasPerm } from '../api.js';
import { Action, DataTable, Form, Panel, Status, Tabs, fmtDate, pct, send, useCurrentRates, usePaged } from '../ui.jsx';

const GROUPS = ['Savings', 'Fixed deposits', 'Recurring deposits', 'Loans'];

const change = (from, to) => {
  if (from == null || to == null) return '';
  const diff = Number(to) - Number(from);
  const bps = Math.round(diff * 100);
  return `${diff > 0 ? '▲' : '▼'} ${Math.abs(bps)} bps`;
};

/** Published rates, grouped by product. */
function CurrentRates({ rates }) {
  return GROUPS.map((g) => {
    const rows = rates.filter((r) => r.group === g);
    if (!rows.length) return null;
    return (
      <Panel key={g} title={g}>
        <DataTable
          rows={rows.map((r) => ({ ...r, id: r.rateCode }))}
          columns={[
            { label: 'Product', render: (r) => <><strong>{r.label}</strong><div className="muted small">{r.detail}</div></> },
            { label: 'Rate per year', render: (r) => <strong className="rate-big">{pct(r.annualRate)}</strong> },
            { label: 'Since', render: (r) => (r.effectiveFrom && r.effectiveFrom > '2000-01-01' ? fmtDate(r.effectiveFrom) : 'Opening rate') },
            { label: 'Coming up', render: (r) => (r.upcomingRate != null
              ? <span className="badge warn">{pct(r.upcomingRate)} from {fmtDate(r.upcomingFrom)}</span>
              : <span className="muted">No change planned</span>) }
          ]}
        />
      </Panel>
    );
  });
}

function ChangeTable({ pager, rows, actions, empty }) {
  return (
    <DataTable
      pager={pager}
      rows={rows}
      empty={empty}
      columns={[
        { label: 'Product', render: (c) => <><strong>{c.label}</strong><div className="muted small">{c.group}</div></> },
        { label: 'Change', render: (c) => <>{pct(c.previousRate)} → <strong>{pct(c.annualRate)}</strong><div className="muted small">{change(c.previousRate, c.annualRate)}</div></> },
        { label: 'From', render: (c) => fmtDate(c.effectiveFrom) },
        { label: 'Reason', key: 'reason' },
        { label: 'Proposed by', render: (c) => <>{c.proposedBy}<div className="muted small">{fmtDate(c.proposedAt)}</div></> },
        { label: 'Status', render: (c) => <><Status value={c.status} />{c.reviewedBy && c.reviewedBy !== 'SYSTEM' && <div className="muted small">by {c.reviewedBy}</div>}{c.remarks && <div className="muted small">{c.remarks}</div>}</> },
        ...(actions ? [{ label: '', render: actions }] : [])
      ]}
    />
  );
}

/**
 * Interest rates. Everyone sees today's rates. A Treasury Officer proposes changes and the
 * Branch Manager approves them. Existing deposits and loans keep the rate they were opened at.
 */
export function RatesPage({ user, run, notify }) {
  const [rates, reloadRates] = useCurrentRates();
  const canPropose = hasPerm(user, 'PROPOSE_RATES');
  const canApprove = hasPerm(user, 'APPROVE_RATES');
  const staff = canPropose || canApprove;
  const pending = usePaged(run, staff ? '/api/rates/history?status=PENDING' : null, 20);
  const history = usePaged(run, staff ? '/api/rates/history' : null, 20);
  const refresh = () => { pending.reload(); history.reload(); reloadRates(true); };

  const today = new Date().toISOString().slice(0, 10);

  return (
    <div>
      <Tabs
        tabs={[
          {
            key: 'current', label: "Today's rates", render: () => (
              <>
                <p className="muted" style={{ marginBottom: '1rem' }}>
                  Fixed deposits, recurring deposits and loans keep the rate they were opened at, even if the rate changes later.
                  Savings interest is credited monthly at the rate in force on the day it is paid.
                </p>
                <CurrentRates rates={rates} />
              </>
            )
          },
          {
            key: 'propose', label: 'Propose a change', show: canPropose, render: () => (
              <Panel title="Propose a rate change" subtitle="Your change goes to the Branch Manager. It takes effect only after they approve it.">
                <Form
                  submitLabel="Send for approval"
                  tone="success"
                  fields={[
                    { name: 'rateCode', label: 'Rate to change', type: 'select', required: true, options: rates.map((r) => [r.rateCode, `${r.label} (now ${pct(r.annualRate)})`]) },
                    { name: 'annualRate', label: 'New rate (% per year)', type: 'number', min: 0.01, max: 30, step: 0.01, required: true },
                    { name: 'effectiveFrom', label: 'Starts on', type: 'date', min: today, help: 'Leave empty to start on the day it is approved.' },
                    { name: 'reason', label: 'Reason', type: 'textarea', required: true, placeholder: 'e.g. RBI raised the repo rate by 25 bps' }
                  ]}
                  onSubmit={async (v) => {
                    const res = await run(() => send('/api/rates/proposals', v));
                    if (res) { notify(`${res.label}: ${pct(res.previousRate)} → ${pct(res.annualRate)} sent to the Branch Manager`); refresh(); }
                    return res;
                  }}
                />
              </Panel>
            )
          },
          {
            key: 'pending', label: `Waiting for approval${pending.items.length ? ` (${pending.items.length})` : ''}`, show: staff, render: () => (
              <Panel subtitle={canApprove ? 'Approve to publish the new rate from its start date. You cannot approve a change you proposed yourself.' : 'These changes are waiting for the Branch Manager.'}>
                <ChangeTable
                  pager={pending}
                  rows={pending.items}
                  empty="Nothing is waiting for approval."
                  actions={(c) => canApprove && (c.proposedBy !== user.email ? (
                    <div className="row">
                      <Action run={run} notify={notify} label="Approve" tone="success"
                        confirm={`Publish the ${c.label} rate of ${pct(c.annualRate)} from ${fmtDate(c.effectiveFrom)}? New ${c.group.toLowerCase()} will use it; existing ones keep their rate.`}
                        call={() => send(`/api/rates/proposals/${c.id}/review`, { approve: true, remarks: 'Approved' }, 'PATCH')}
                        done={(r) => `${r.label} is now ${pct(r.annualRate)} from ${fmtDate(r.effectiveFrom)}`} after={refresh} />
                      <Action run={run} notify={notify} label="Reject" tone="danger"
                        call={() => send(`/api/rates/proposals/${c.id}/review`, { approve: false, remarks: 'Rejected' }, 'PATCH')}
                        done="Rate change rejected" after={refresh} />
                    </div>
                  ) : <span className="muted">Needs someone else to approve</span>)}
                />
              </Panel>
            )
          },
          {
            key: 'history', label: 'History', show: staff, render: () => (
              <Panel subtitle="Every rate change, who proposed it and who approved it.">
                <ChangeTable pager={history} rows={history.items} empty="No changes yet." />
              </Panel>
            )
          }
        ]}
      />
    </div>
  );
}
