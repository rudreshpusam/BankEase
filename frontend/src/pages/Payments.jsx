import React, { useState } from 'react';
import { QRCodeSVG } from 'qrcode.react';
import { useNavigate, useSearchParams } from 'react-router-dom';
import { UpiDirectory } from './Banking.jsx';
import { apiFetch, canUse, fmt, hasPerm } from '../api.js';
import { AccountsList, Action, DataTable, FeatureTabs, Form, Panel, Status, fmtDate, isStaff, requestOtp, send, useAccounts, useHighValueOtp, usePaged } from '../ui.jsx';

const RAILS = ['IMPS', 'NEFT', 'RTGS', 'SWIFT'];
const FREQUENCIES = ['DAILY', 'WEEKLY', 'MONTHLY'];
const CURRENCIES = [['INR', 'INR (Indian rupee)'], ['USD', 'USD (US dollar)'], ['EUR', 'EUR (Euro)'], ['GBP', 'GBP (British pound)'], ['AED', 'AED (UAE dirham)'], ['SGD', 'SGD (Singapore dollar)'], ['JPY', 'JPY (Japanese yen)']];
const BANKS = [
  'NovaBank', 'State Bank of India', 'HDFC Bank', 'ICICI Bank', 'Axis Bank', 'Kotak Mahindra Bank', 'Punjab National Bank',
  'Bank of Baroda', 'Canara Bank', 'Union Bank of India', 'IndusInd Bank', 'Yes Bank', 'IDFC FIRST Bank', 'Federal Bank'
];
/** Bill categories (keys match the server's BillerCategory) with the billers suggested for each. */
const BILL_CATEGORIES = [
  { key: 'ELECTRICITY', label: 'Electricity', icon: '💡', billers: ['Tata Power', 'Adani Electricity', 'BESCOM', 'MSEDCL'] },
  { key: 'MOBILE', label: 'Mobile', icon: '📱', billers: ['Jio', 'Airtel', 'Vi (Vodafone Idea)', 'BSNL'] },
  { key: 'BROADBAND', label: 'Broadband', icon: '🌐', billers: ['ACT Fibernet', 'Hathway', 'Jio', 'Airtel', 'BSNL'] },
  { key: 'DTH', label: 'DTH', icon: '📺', billers: ['Tata Play', 'Dish TV', 'Airtel Digital TV'] },
  { key: 'WATER', label: 'Water', icon: '💧', billers: ['BWSSB', 'Delhi Jal Board'] },
  { key: 'CREDIT_CARD', label: 'Credit card', icon: '💳', billers: ['SBI Card', 'HDFC Bank', 'ICICI Bank', 'Axis Bank', 'Kotak Mahindra Bank', 'IndusInd Bank', 'Yes Bank', 'IDFC FIRST Bank'] }
];
const RELATIONSHIPS = ['Spouse', 'Father', 'Mother', 'Son', 'Daughter', 'Brother', 'Sister', 'Grandparent', 'Grandchild', 'Other relative', 'Friend'];

export function PaymentsPage({ user, run, notify }) {
  const navigate = useNavigate();
  const [accounts, reloadAccounts] = useAccounts();
  const props = { user, run, notify, onPaid: reloadAccounts };
  const options = [
    { key: 'upi', label: 'UPI & QR', icon: '₹', title: 'UPI & QR codes', about: 'Pay a UPI ID, create your own, or show your QR code to get paid.', staffAbout: 'Look up who a UPI ID belongs to and see every registered UPI ID.', render: () => <UpiTab {...props} /> },
    { key: 'ext', label: 'Other banks & abroad', icon: '🏦', about: 'Send to an account at another bank by IMPS, NEFT or RTGS, or abroad by SWIFT.', staffAbout: 'See IMPS, NEFT, RTGS and SWIFT transfers, and settle the ones marked Initiated.', render: () => <ExternalTab {...props} /> },
    { key: 'bills', label: 'Bill payments', icon: '🧾', about: 'Electricity, mobile, broadband, DTH, water and credit card bills.', staffAbout: 'See the bills customers have paid, with receipt numbers.', render: () => <BillsTab {...props} /> },
    { key: 'si', label: 'Repeat payments', icon: '⟳', about: 'Send a fixed amount to a NovaBank account automatically, every day, week or month.', staffAbout: "See customers' repeat payments, when each runs next and whether it is paused.", render: () => <StandingTab {...props} /> }
  ];
  return (
    <div>
      <AccountsList accounts={accounts} id="pay-accts" />
      <FeatureTabs
        tabs={options}
        staffCards
        back="All payment options"
        footer={!isStaff(user) && <button type="button" className="link-btn" onClick={() => navigate('/transactions?tab=transfer')}>Sending to a NovaBank account just once? Use Send money →</button>}
      />
    </div>
  );
}

function UpiTab(props) {
  return isStaff(props.user) ? <UpiDirectory run={props.run} /> : <CustomerUpiTab {...props} />;
}

function CustomerUpiTab({ user, run, notify, onPaid }) {
  const upis = usePaged(run, '/api/upi', 12);
  const otp = useHighValueOtp(run, notify, user);
  const [resolved, setResolved] = useState(null);
  return (
    <>
      <div className="grid-2">
        <Panel title="Pay to a UPI ID" customerOnly>
          <Form
            submitLabel="Pay now"
            tone="success"
            fields={[
              { name: 'fromAccountNumber', label: 'From account', list: 'pay-accts', required: true },
              { name: 'toVpa', label: 'Receiver UPI ID', placeholder: 'name@novabank', required: true },
              { name: 'amount', label: 'Amount (₹)', type: 'number', min: 1, required: true },
              { name: 'note', label: 'Note' }
            ]}
            extra={otp.field}
            onSubmit={async (v) => {
              const res = await run(() => send('/api/upi/pay', { ...v, otpCode: otp.code }));
              if (res) { notify(`Paid ${fmt(res.amount)} (${res.referenceNumber})`); otp.clear(); onPaid(); }
              return res;
            }}
          />
        </Panel>
        <div>
          <Panel title="Create a UPI ID" customerOnly>
            <Form
              submitLabel="Register UPI ID"
              fields={[
                { name: 'accountNumber', label: 'Account', list: 'pay-accts', required: true },
                { name: 'handle', label: 'Handle', placeholder: 'e.g. alice.k', required: true, pattern: '[a-zA-Z0-9._\\-]{3,30}', help: 'Your ID becomes handle@novabank' }
              ]}
              onSubmit={async (v) => {
                const res = await run(() => send('/api/upi/register', v));
                if (res) { notify(`UPI ID ${res.vpa} created`); upis.reload(); }
                return res;
              }}
            />
          </Panel>
          <Panel title="Check a UPI ID">
            <Form
              inline
              submitLabel="Verify"
              fields={[{ name: 'vpa', label: 'UPI ID', placeholder: 'bob@novabank', required: true }]}
              onSubmit={async (v) => {
                const res = await run(() => apiFetch(`/api/upi/resolve?vpa=${encodeURIComponent(v.vpa)}`));
                setResolved(res);
                return false;
              }}
            />
            {resolved && <p style={{ marginTop: '0.6rem' }}><strong>{resolved.vpa}</strong> belongs to <strong>{resolved.customerName}</strong> <Status value={resolved.active} /></p>}
          </Panel>
        </div>
      </div>
      <Panel title={isStaff(user) ? 'Registered UPI IDs' : 'My UPI QR codes'}>
        <div className="row" style={{ gap: '1.25rem' }}>
          {upis.items.length === 0 && <span className="muted">No UPI IDs yet.</span>}
          {upis.items.map((u) => (
            <div key={u.id} className="qr-card">
              <QRCodeSVG value={u.qrPayload} size={110} />
              <div style={{ fontSize: 12, fontWeight: 700, marginTop: 4 }}>{u.vpa}</div>
              <div style={{ fontSize: 11 }}>{u.accountNumber}</div>
            </div>
          ))}
        </div>
      </Panel>
    </>
  );
}

/** settleOnly: just the history with Settle buttons (used on the Approvals page). */
export function ExternalTab({ user, run, notify, onPaid, settleOnly }) {
  const list = usePaged(run, '/api/external-transfers', 10);
  const otp = useHighValueOtp(run, notify, user);
  return (
    <>
      {!settleOnly && <Panel title="Send money to another bank" customerOnly>
        <Form
          submitLabel="Initiate transfer"
          tone="success"
          fields={[
            { name: 'sourceAccountNumber', label: 'From account', list: 'pay-accts', required: true },
            { name: 'rail', label: 'Transfer type', type: 'select', options: RAILS, required: true, default: 'NEFT' },
            { name: 'beneficiaryName', label: 'Beneficiary name', required: true },
            { name: 'destinationAccountNumber', label: 'Beneficiary account number', required: true },
            { name: 'destinationBankName', label: 'Beneficiary bank', required: true, suggest: BANKS, placeholder: 'Pick or type a bank' },
            { name: 'routingCode', label: 'IFSC (or SWIFT BIC)', required: true },
            { name: 'currency', label: 'Currency', type: 'select', options: CURRENCIES, required: true, default: 'INR', help: 'Use a foreign currency only with SWIFT' },
            { name: 'amount', label: 'Amount', type: 'number', min: 1, required: true },
            { name: 'remarks', label: 'Remarks' }
          ]}
          extra={otp.field}
          onSubmit={async (v) => {
            const res = await run(() => send('/api/external-transfers', { ...v, otpCode: otp.code }));
            if (res) { notify(`${res.rail} transfer ${res.referenceNumber} initiated (fee ${fmt(res.fee)})`); otp.clear(); list.reload(); onPaid(); }
            return res;
          }}
        />
      </Panel>}
      <Panel title={settleOnly ? 'Transfers to other banks' : 'Transfer history'} subtitle={settleOnly ? 'NEFT, RTGS, IMPS and SWIFT transfers. Settle the ones marked Initiated once the other bank confirms.' : undefined}>
        <DataTable
          pager={list}
          rows={list.items}
          columns={[
            { label: 'Reference', render: (t) => <code>{t.referenceNumber}</code> },
            { label: 'Date', render: (t) => fmtDate(t.createdAt) },
            { label: 'Rail', key: 'rail' },
            { label: 'From', key: 'sourceAccountNumber' },
            { label: 'To', render: (t) => <>{t.beneficiaryName}<div className="muted">{t.destinationAccountNumber} · {t.destinationBankName} · {t.routingCode}</div></> },
            { label: 'Amount', render: (t) => <strong>{t.currency !== 'INR' ? `${t.currency} ${t.amount}` : fmt(t.amount)}</strong> },
            { label: 'Fee', render: (t) => fmt(t.fee) },
            { label: 'Status', render: (t) => <Status value={t.clearingStatus} /> },
            {
              label: '', render: (t) => t.clearingStatus === 'INITIATED' && hasPerm(user, 'PROCESS_TRANSACTIONS') && (
                <Action run={run} notify={notify} label="Settle" tone="success"
                  call={() => send(`/api/external-transfers/${t.referenceNumber}/settle`, undefined, 'PATCH')} done="Transfer settled" after={list.reload} />
              )
            }
          ]}
        />
      </Panel>
    </>
  );
}

/** Customers pick a category block first (?tab=bills&category=...), then enter the bill details. */
function BillsTab({ user, run, notify, onPaid }) {
  const [params, setParams] = useSearchParams();
  const category = BILL_CATEGORIES.find((c) => c.key === params.get('category'));
  const list = usePaged(run, '/api/bills', 10);
  const otp = useHighValueOtp(run, notify, user);
  return (
    <>
      {!category && (
        <Panel title="Which bill do you want to pay?" customerOnly>
          <div className="choices">
            {BILL_CATEGORIES.map((c) => (
              <button key={c.key} type="button" className="choice" onClick={() => setParams({ tab: 'bills', category: c.key })}>
                <span className="choice-icon" aria-hidden="true">{c.icon}</span>
                <span><strong>{c.label}</strong><span className="muted">{c.billers.slice(0, 2).join(', ')}{c.billers.length > 2 && ' and more'}</span></span>
              </button>
            ))}
          </div>
        </Panel>
      )}
      {category && (
        <Panel
          title={`Pay a bill: ${category.label}`}
          customerOnly
          actions={<button type="button" className="btn ghost sm" onClick={() => setParams({ tab: 'bills' })}>← Change category</button>}
        >
          <Form
            key={category.key}
            submitLabel="Pay bill"
            tone="success"
            fields={[
              { name: 'accountNumber', label: 'From account', list: 'pay-accts', required: true },
              { name: 'billerName', label: 'Biller', placeholder: 'Pick or type a biller', required: true, suggest: category.billers },
              { name: 'consumerNumber', label: 'Consumer / mobile number', required: true },
              { name: 'amount', label: 'Amount (₹)', type: 'number', min: 1, required: true }
            ]}
            extra={otp.field}
            onSubmit={async (v) => {
              const res = await run(() => send('/api/bills/pay', { ...v, category: category.key, otpCode: otp.code }));
              if (res) { notify(`Bill paid. Receipt ${res.receiptNumber}`); otp.clear(); list.reload(); onPaid(); }
              return res;
            }}
          />
        </Panel>
      )}
      <Panel title="Bill payment history">
        <DataTable
          pager={list}
          rows={list.items}
          columns={[
            { label: 'Receipt', render: (b) => <code>{b.receiptNumber}</code> },
            { label: 'Paid on', render: (b) => fmtDate(b.paidAt) },
            { label: 'Category', key: 'category' },
            { label: 'Biller', render: (b) => b.billerName },
            { label: 'Consumer #', key: 'consumerNumber' },
            { label: 'Account', key: 'accountNumber' },
            { label: 'Amount', render: (b) => <strong>{fmt(b.amount)}</strong> }
          ]}
        />
      </Panel>
    </>
  );
}

function StandingTab({ user, run, notify }) {
  const list = usePaged(run, '/api/standing-instructions', 10);
  const otp = useHighValueOtp(run, notify, user);
  return (
    <>
      <Panel title="Set up a recurring transfer" customerOnly>
        <Form
          submitLabel="Create instruction"
          fields={[
            { name: 'sourceAccountNumber', label: 'From account', list: 'pay-accts', required: true },
            { name: 'targetAccountNumber', label: 'To NovaBank account', list: 'pay-accts', required: true },
            { name: 'amount', label: 'Amount (₹)', type: 'number', min: 1, required: true },
            { name: 'frequency', label: 'Frequency', type: 'select', options: FREQUENCIES, required: true, default: 'MONTHLY' },
            { name: 'description', label: 'Description' }
          ]}
          extra={otp.field}
          onSubmit={async (v) => {
            const res = await run(() => send('/api/standing-instructions', { ...v, otpCode: otp.code }));
            if (res) { notify(`Instruction ${res.instructionNumber} created`); otp.clear(); list.reload(); }
            return res;
          }}
        />
      </Panel>
      <Panel title="Standing instructions">
        <DataTable
          pager={list}
          rows={list.items}
          columns={[
            { label: 'Number', render: (s) => <code>{s.instructionNumber}</code> },
            { label: 'From → To', render: (s) => `${s.sourceAccountNumber} → ${s.targetAccountNumber}` },
            { label: 'Amount', render: (s) => fmt(s.amount) },
            { label: 'Frequency', key: 'frequency' },
            { label: 'Next run', key: 'nextRunDate' },
            { label: 'Runs', key: 'executionsCount' },
            { label: 'Status', render: (s) => <Status value={s.active ? 'ACTIVE' : 'PAUSED'} /> },
            {
              label: '', render: (s) => (
                <Action customerOnly run={run} notify={notify} label={s.active ? 'Pause' : 'Resume'} tone={s.active ? 'warning' : 'success'}
                  call={() => send(`/api/standing-instructions/${s.id}/toggle`, undefined, 'PATCH')} done="Instruction updated" after={list.reload} />
              )
            }
          ]}
        />
      </Panel>
    </>
  );
}

export function PayeesPage({ user, run, notify }) {
  const staff = isStaff(user);
  return (
    <div>
      <FeatureTabs
        back="Payees & nominees"
        tabs={[
          { key: 'ben', label: 'Payees (beneficiaries)', icon: '👥', title: 'Payees', about: 'Save the bank details of people you pay often, and remove old ones.', show: canUse(user, 'PROCESS_TRANSACTIONS'), render: () => <BeneficiariesTab user={user} staff={staff} run={run} notify={notify} /> },
          { key: 'nom', label: 'Nominees', icon: '♥', about: 'Choose who receives your account, fixed deposit or insurance money after you.', show: canUse(user, 'MANAGE_ACCOUNTS'), render: () => <NomineesTab user={user} run={run} notify={notify} /> }
        ]}
      />
    </div>
  );
}

function BeneficiariesTab({ user, staff, run, notify }) {
  const list = usePaged(run, '/api/beneficiaries', 10);
  const [otp, setOtp] = useState('');
  return (
    <>
      <Panel title="Add a payee" customerOnly>
        <p className="muted" style={{ marginBottom: '0.75rem' }}>If 2FA is on, adding a payee needs an OTP.</p>
        <Form
          submitLabel="Add payee"
          fields={[
            ...(staff ? [{ name: 'customerId', label: 'Customer ID', type: 'number', min: 1, required: true }] : []),
            { name: 'beneficiaryName', label: 'Payee name', required: true },
            { name: 'accountNumber', label: 'Account number', required: true },
            { name: 'bankName', label: 'Bank', required: true, suggest: BANKS, placeholder: 'Pick or type a bank' },
            { name: 'ifscCode', label: 'IFSC', required: true },
            { name: 'nickname', label: 'Nickname' }
          ]}
          extra={
            <div className="row">
              <input style={{ width: 140 }} placeholder="OTP" value={otp} onChange={(e) => setOtp(e.target.value)} />
              <button type="button" className="btn ghost sm" onClick={() => requestOtp(run, notify, user, 'ADD_BENEFICIARY', setOtp)}>Send OTP</button>
            </div>
          }
          onSubmit={async (v) => {
            const res = await run(() => send('/api/beneficiaries', { ...v, otpCode: otp || null }));
            if (res) { notify(`${res.beneficiaryName} added`); setOtp(''); list.reload(); }
            return res;
          }}
        />
      </Panel>
      <Panel title="Saved payees">
        <DataTable
          pager={list}
          rows={list.items}
          columns={[
            { label: 'Name', render: (b) => <><strong>{b.beneficiaryName}</strong>{b.nickname && <div className="muted">{b.nickname}</div>}</> },
            ...(staff ? [{ label: 'Customer', key: 'customerId' }] : []),
            { label: 'Account', key: 'accountNumber' },
            { label: 'Bank', key: 'bankName' },
            { label: 'IFSC', key: 'ifscCode' },
            {
              label: '', render: (b) => (
                <Action customerOnly run={run} notify={notify} label="Remove" tone="danger" confirm={`Remove ${b.beneficiaryName}?`}
                  call={() => send(`/api/beneficiaries/${b.id}`, undefined, 'DELETE')} done="Payee removed" after={list.reload} />
              )
            }
          ]}
        />
      </Panel>
    </>
  );
}

function NomineesTab({ run, notify }) {
  const list = usePaged(run, '/api/nominees', 10);
  return (
    <>
      <Panel title="Add a nominee" customerOnly>
        <Form
          submitLabel="Add nominee"
          fields={[
            { name: 'assetType', label: 'For', type: 'select', options: [['ACCOUNT', 'Bank account'], ['FIXED_DEPOSIT', 'Fixed deposit'], ['INSURANCE', 'Insurance policy']], required: true, default: 'ACCOUNT' },
            { name: 'assetReference', label: 'Account / FD / policy number', required: true },
            { name: 'nomineeName', label: 'Nominee name', required: true },
            { name: 'relationship', label: 'Relationship', type: 'select', options: RELATIONSHIPS.map((r) => [r, r]), required: true },
            { name: 'dateOfBirth', label: 'Date of birth', type: 'date' },
            { name: 'sharePercentage', label: 'Share (%)', type: 'number', min: 1, max: 100, required: true, default: '100' }
          ]}
          onSubmit={async (v) => {
            const res = await run(() => send('/api/nominees', v));
            if (res) { notify(`${res.nomineeName} added as nominee`); list.reload(); }
            return res;
          }}
        />
      </Panel>
      <Panel title="Nominees">
        <DataTable
          pager={list}
          rows={list.items}
          columns={[
            { label: 'Name', render: (n) => <strong>{n.nomineeName}</strong> },
            { label: 'Relationship', key: 'relationship' },
            { label: 'For', key: 'assetType' },
            { label: 'Reference', key: 'assetReference' },
            { label: 'Share', render: (n) => `${n.sharePercentage}%` },
            { label: 'DOB', key: 'dateOfBirth' },
            {
              label: '', render: (n) => (
                <Action customerOnly run={run} notify={notify} label="Remove" tone="danger" confirm={`Remove nominee ${n.nomineeName}?`}
                  call={() => send(`/api/nominees/${n.id}`, undefined, 'DELETE')} done="Nominee removed" after={list.reload} />
              )
            }
          ]}
        />
      </Panel>
    </>
  );
}
