import React, { createContext, useCallback, useContext, useEffect, useRef, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { apiFetch, dataChanged, fmt, getAuth, onDataChange } from './api.js';

// Returns the response body, or true when the server sent no body (e.g. 204 No Content).
export const send = (url, body, method = 'POST') =>
  apiFetch(url, { method, body: body === undefined ? undefined : JSON.stringify(body) }).then((d) => d ?? true);

export const isStaff = (user) => user && user.role !== 'CUSTOMER';

/** Admins and employees run the bank; only customers use self-service (paying, investing, applying, etc.). */
export const isAdmin = (user) => Boolean(user && user.role === 'ADMIN');

export const fmtDate = (v) => (v ? String(v).replace('T', ' ').slice(0, 16) : '—');

const ACRONYMS = new Set(['UPI', 'NEFT', 'RTGS', 'IMPS', 'SWIFT', 'FD', 'RD', 'SIP', 'SWP', 'EMI', 'DTH', 'OTP', 'ATM', 'INR', 'TDS', 'KYC', 'PAN', 'ID', 'VPA', 'IFSC', 'PDF', 'CSV', '2FA']);

/** Turns codes such as CREDIT_CARD or IN_PROGRESS into "Credit card" / "In progress". Leaves other text alone. */
export const humanize = (v) => {
  if (v === null || v === undefined) return '';
  const s = String(v);
  if (!/^[A-Z_]+$/.test(s) || ACRONYMS.has(s)) return s;
  return s.split('_').filter(Boolean).map((w, i) => {
    if (ACRONYMS.has(w)) return w;
    const lw = w.toLowerCase();
    return i === 0 ? lw.charAt(0).toUpperCase() + lw.slice(1) : lw;
  }).join(' ');
};

/** The signed-in user, so shared widgets can adapt to customers vs. staff. */
export const UserContext = createContext(null);
export const useUser = () => useContext(UserContext);

/* ------------------------------------------------------------------ */
/* Live data                                                           */
/* ------------------------------------------------------------------ */

/** Calls `fn` whenever data on the server has changed, so the screen can reload quietly. */
export function useLive(fn) {
  const latest = useRef(fn);
  latest.current = fn;
  useEffect(() => onDataChange(() => latest.current()), []);
}

const REFRESH_MS = 10000;

/**
 * Reloads whatever is on screen, so changes made by someone else (an approval, a rejection, a deposit) show up
 * without a page refresh. It runs on a timer while the tab is visible, and straight away when the user comes back to it.
 */
export function useAutoRefresh(user) {
  const email = user?.email;
  useEffect(() => {
    if (!email) return undefined;
    let last = Date.now();
    const refresh = () => {
      // Another tab may have signed in as someone else; never load their data into this screen.
      if (document.hidden || getAuth().user?.email !== email) return;
      // Coming back to a tab can fire both events below; one reload is enough.
      if (Date.now() - last < 1000) return;
      last = Date.now();
      dataChanged();
    };
    const timer = setInterval(refresh, REFRESH_MS);
    window.addEventListener('focus', refresh);
    document.addEventListener('visibilitychange', refresh);
    return () => {
      clearInterval(timer);
      window.removeEventListener('focus', refresh);
      document.removeEventListener('visibilitychange', refresh);
    };
  }, [email]);
}

/* ------------------------------------------------------------------ */
/* Shared data stores (loaded once, reloaded when data changes)        */
/* ------------------------------------------------------------------ */

function createStore(url) {
  const store = { token: null, data: [], loaded: false, failed: false, promise: null, listeners: new Set() };
  const emit = () => store.listeners.forEach((l) => l());
  const load = (force = false) => {
    const { token } = getAuth();
    if (store.token !== token) {
      Object.assign(store, { token, data: [], loaded: false, failed: false, promise: null });
    }
    if (!token) return Promise.resolve([]);
    if (store.promise && !force) return store.promise;
    store.promise = apiFetch(url)
      .then((d) => { store.data = d?.content || []; store.failed = false; })
      // If a reload fails, keep showing what was already loaded.
      .catch(() => { if (!store.loaded) { store.data = []; store.failed = true; } })
      .then(() => { store.loaded = true; emit(); return store.data; });
    return store.promise;
  };
  // Reload now if a screen is using this list; otherwise the next screen that needs it fetches it again.
  onDataChange(() => { if (store.listeners.size) load(true); else store.promise = null; });
  return function useStore() {
    const [, tick] = useState(0);
    useEffect(() => {
      const l = () => tick((n) => n + 1);
      store.listeners.add(l);
      load();
      return () => { store.listeners.delete(l); };
    }, []);
    const reload = useCallback(() => load(true), []);
    const current = store.token === getAuth().token;
    return { items: current ? store.data : [], loaded: current && store.loaded, failed: store.failed, reload };
  };
}

const useAccountStore = createStore('/api/accounts?page=0&size=200');
const useCustomerStore = createStore('/api/customers?page=0&size=200&sortBy=fullName&sortDir=asc');

/** Loads the accounts the current user can see, without raising an error toast if not allowed. Returns [accounts, reload, ready]. */
export function useAccounts() {
  const { items, reload, loaded, failed } = useAccountStore();
  return [items, reload, loaded && !failed];
}

/** Kept for older screens. Account pickers fetch their own list now, so this renders a harmless datalist. */
export function AccountsList({ accounts, id = 'acct-list' }) {
  return (
    <datalist id={id}>
      {accounts.map((a) => (
        <option key={a.id} value={a.accountNumber}>{a.customerName} · {humanize(a.accountType)} · {fmt(a.balance)}</option>
      ))}
    </datalist>
  );
}

const accountLabel = (a, showOwner) =>
  `${humanize(a.accountType)} ••${String(a.accountNumber).slice(-4)} · ${fmt(a.balance)}${showOwner ? ` · ${a.customerName}` : ''}${a.status !== 'ACTIVE' ? ` (${humanize(a.status)})` : ''}`;

const isDestinationField = (name) => /^(to|target|destination)/i.test(name);

/**
 * Picks an account. Customers choose from their own accounts in a dropdown (and can type
 * someone else's number for "to" fields). Staff search all accounts or type a number.
 * `ownOnly` limits a "to" field to the customer's own active accounts, leaving out the one in `excluded`.
 */
function AccountInput({ field, value, onChange, excluded }) {
  const user = useUser();
  const { items: accounts } = useAccountStore();
  const staff = isStaff(user);
  const destination = isDestinationField(field.name);
  const [typing, setTyping] = useState(false);
  const ownOnly = Boolean(field.ownOnly);
  const usable = accounts.filter((a) => (ownOnly ? a.status === 'ACTIVE' && a.accountNumber !== excluded : !['CLOSED', 'PENDING', 'REJECTED'].includes(a.status)));
  const firstActive = usable.find((a) => a.status === 'ACTIVE')?.accountNumber;

  // Customers: pre-select their first active account for "from" fields so there's one less step.
  useEffect(() => {
    if (!staff && !destination && value === '' && !typing && firstActive) onChange(firstActive);
  }, [staff, destination, value, typing, firstActive]);

  // Own-account transfers: never keep the "from" account as the destination, and pick the other one if there is only one.
  const onlyChoice = usable.length === 1 ? usable[0].accountNumber : '';
  useEffect(() => {
    if (!ownOnly) return;
    if (value !== '' && value === excluded) onChange('');
    else if (value === '' && excluded && onlyChoice) onChange(onlyChoice);
  }, [ownOnly, value, excluded, onlyChoice]);

  if (staff || usable.length === 0 || typing) {
    const listId = `accts-${field.name}`;
    return (
      <div className="stack-tight">
        <input
          list={listId}
          inputMode="numeric"
          placeholder={field.placeholder || (staff ? 'Start typing an account number' : 'Account number')}
          value={value}
          onChange={(e) => onChange(e.target.value.trim())}
          required={field.required}
          autoComplete="off"
        />
        <datalist id={listId}>
          {usable.map((a) => <option key={a.id} value={a.accountNumber}>{accountLabel(a, staff)}</option>)}
        </datalist>
        {typing && (
          <button type="button" className="link-btn" onClick={() => { setTyping(false); onChange(''); }}>
            ← Pick one of my accounts instead
          </button>
        )}
      </div>
    );
  }

  return (
    <select
      value={value}
      required={field.required}
      onChange={(e) => {
        if (e.target.value === '__other') { setTyping(true); onChange(''); }
        else onChange(e.target.value);
      }}
    >
      {value === '' && <option value="" disabled>Choose an account…</option>}
      {usable.map((a) => (
        <option key={a.id} value={a.accountNumber} disabled={a.status !== 'ACTIVE' && !destination}>
          {accountLabel(a, false)}
        </option>
      ))}
      {destination && !ownOnly && <option value="__other">Someone else's account (type the number)…</option>}
    </select>
  );
}

/** Staff pick a customer by name instead of remembering a numeric ID. Falls back to a number box. */
function CustomerInput({ field, value, onChange }) {
  const { items: customers, loaded, failed } = useCustomerStore();
  if (!loaded || failed || customers.length === 0) {
    return (
      <input type="number" min={1} placeholder={loaded ? 'Customer ID' : 'Loading customers…'}
        value={value} onChange={(e) => onChange(e.target.value)} required={field.required} />
    );
  }
  return (
    <select value={value} onChange={(e) => onChange(e.target.value)} required={field.required}>
      <option value="" disabled={field.required}>Choose a customer…</option>
      {customers.map((c) => (
        <option key={c.id} value={c.id}>{c.fullName} · #{c.id} · {c.email}</option>
      ))}
    </select>
  );
}

/* ------------------------------------------------------------------ */
/* Layout pieces                                                       */
/* ------------------------------------------------------------------ */

export function Panel({ title, subtitle, actions, children, customerOnly }) {
  const user = useUser();
  if (customerOnly && isStaff(user)) return null;
  return (
    <section className="panel">
      {(title || actions) && (
        <div className="panel-head">
          <div>
            {title && <h3>{title}</h3>}
            {subtitle && <p className="muted">{subtitle}</p>}
          </div>
          {actions && <div className="row">{actions}</div>}
        </div>
      )}
      {children}
    </section>
  );
}

/** Tabs remember the open tab in the address bar (?tab=…), so refresh and links land in the right place. */
export function Tabs({ tabs }) {
  const visible = tabs.filter((t) => t.show !== false);
  const [params, setParams] = useSearchParams();
  const active = params.get('tab');
  const current = visible.find((t) => t.key === active) || visible[0];
  const choose = (key) => {
    const next = new URLSearchParams(params);
    next.set('tab', key);
    next.delete('to'); // Send money asks again who the money is for
    setParams(next, { replace: true });
  };
  if (!current) return null;
  if (visible.length === 1) return <div>{current.render()}</div>;
  return (
    <div>
      <div className="tabs" role="tablist">
        {visible.map((t) => (
          <button key={t.key} type="button" role="tab" aria-selected={current.key === t.key}
            className={`tab ${current.key === t.key ? 'active' : ''}`} onClick={() => choose(t.key)}>
            {t.label}
          </button>
        ))}
      </div>
      <div key={current.key} role="tabpanel">{current.render()}</div>
    </div>
  );
}

/**
 * Customers first see every feature as an explained card, then open one (?tab=...).
 * Staff get plain tabs, or the same cards when staffCards is set; staffAbout says what staff do there.
 * Each tab needs icon and about, plus title when the heading differs from its label.
 * landing replaces the cards; footer goes under them.
 */
export function FeatureTabs({ tabs, back, landing, footer, staffCards }) {
  const user = useUser();
  const [params, setParams] = useSearchParams();
  const staff = isStaff(user);
  if (staff && !staffCards) return <Tabs tabs={tabs} />;
  const aboutFor = (t) => (staff && t.staffAbout) || t.about;
  const visible = tabs.filter((t) => t.show !== false);
  const current = visible.find((t) => t.key === params.get('tab'));

  if (!current) {
    return landing || (
      <Panel title="What do you want to do?">
        <div className="choices">
          {visible.map((t) => (
            <button key={t.key} type="button" className="choice" onClick={() => setParams({ tab: t.key })}>
              <span className="choice-icon" aria-hidden="true">{t.icon}</span>
              <span><strong>{t.title || t.label}</strong><span className="muted">{aboutFor(t)}</span></span>
            </button>
          ))}
        </div>
        {footer}
      </Panel>
    );
  }

  return (
    <>
      <div className="panel-head">
        <div>
          <h2>{current.title || current.label}</h2>
          <p className="muted">{aboutFor(current)}</p>
        </div>
        <button type="button" className="btn ghost sm" onClick={() => setParams({})}>← {back}</button>
      </div>
      <div key={current.key}>{current.render()}</div>
    </>
  );
}

const STATUS_TONE = {
  ACTIVE: 'ok', SUCCESS: 'ok', APPROVED: 'ok', SETTLED: 'ok', CLEARED: 'ok', RESOLVED: 'ok', MATURED: 'ok', COMPLETED: 'ok', OCCUPIED: 'ok', UNUSED: 'ok', UP: 'ok',
  PENDING: 'warn', SURRENDER_PENDING: 'warn', SUBMITTED: 'warn', INITIATED: 'warn', OPEN: 'warn', IN_PROGRESS: 'warn', PAUSED: 'warn', LAPSED: 'warn', CHECKING: 'warn',
  FROZEN: 'bad', CLOSED: 'bad', BLOCKED: 'bad', REJECTED: 'bad', FAILED: 'bad', BROKEN: 'bad', STOPPED: 'bad', BOUNCED: 'bad', CANCELLED: 'bad', SURRENDERED: 'bad', DOWN: 'bad', INACTIVE: 'bad'
};

export function Status({ value }) {
  if (value === true) value = 'ACTIVE';
  if (value === false) value = 'INACTIVE';
  const tone = STATUS_TONE[value] || '';
  return <span className={`badge ${tone}`}>{humanize(value)}</span>;
}

/** Loads a paged list endpoint and exposes paging controls. */
export function usePaged(run, url, size = 10) {
  const [page, setPage] = useState(0);
  const [data, setData] = useState({ content: [], totalPages: 0 });
  const [loading, setLoading] = useState(Boolean(url));
  const sep = url && url.includes('?') ? '&' : '?';
  const requests = useRef({ sent: 0, shown: 0 });
  // Replies can arrive out of order; an older one never replaces a newer one.
  const nextResult = () => {
    const id = ++requests.current.sent;
    return (d) => {
      if (!d || id < requests.current.shown) return;
      requests.current.shown = id;
      setData(d);
    };
  };
  const reload = useCallback(() => {
    if (!url) { setLoading(false); return Promise.resolve(); }
    setLoading(true);
    const show = nextResult();
    return run(() => apiFetch(`${url}${sep}page=${page}&size=${size}`))
      .then(show)
      .finally(() => setLoading(false));
  }, [url, page, size]);
  useEffect(() => { reload(); }, [reload]);
  // Background reload: no loading bar, and no error message if it fails.
  useLive(() => { if (url) apiFetch(`${url}${sep}page=${page}&size=${size}`).then(nextResult()).catch(() => {}); });
  return { items: data.content || [], page, totalPages: data.totalPages || 0, totalElements: data.totalElements, setPage, reload, loading };
}

/** columns: [{ label, key } | { label, render: (row) => node }]. Becomes stacked cards on small screens. */
export function DataTable({ columns, rows, empty = 'Nothing here yet.', pager, loading, onRowClick, rowHint = 'View details' }) {
  const isLoading = loading ?? pager?.loading;
  return (
    <div className="table-wrap">
      <table className="data-table">
        <thead><tr>{columns.map((c, i) => <th key={i}>{c.label}</th>)}</tr></thead>
        <tbody>
          {rows.length === 0 && (
            <tr className="empty-row">
              <td colSpan={columns.length}>
                <div className="empty">{isLoading ? <><span className="spinner" /> Loading…</> : empty}</div>
              </td>
            </tr>
          )}
          {rows.map((r, i) => (
            <tr
              key={r.id ?? i}
              className={onRowClick ? 'clickable' : undefined}
              title={onRowClick ? rowHint : undefined}
              tabIndex={onRowClick ? 0 : undefined}
              onClick={onRowClick ? (e) => { if (!e.target.closest('button, a, input, select')) onRowClick(r); } : undefined}
              onKeyDown={onRowClick ? (e) => { if (e.key === 'Enter' && e.target === e.currentTarget) onRowClick(r); } : undefined}
            >
              {columns.map((c, j) => {
                const raw = c.render ? c.render(r) : r[c.key];
                const shown = raw === null || raw === undefined || raw === '' ? '—' : (!c.render && typeof raw === 'string' ? humanize(raw) : raw);
                return <td key={j} data-label={c.label}>{shown}</td>;
              })}
            </tr>
          ))}
        </tbody>
      </table>
      {pager && pager.totalPages > 1 && (
        <div className="pager">
          <button className="btn ghost sm" disabled={pager.page === 0} onClick={() => pager.setPage(pager.page - 1)}>‹ Previous</button>
          <span className="muted">Page {pager.page + 1} of {pager.totalPages}</span>
          <button className="btn ghost sm" disabled={pager.page + 1 >= pager.totalPages} onClick={() => pager.setPage(pager.page + 1)}>Next ›</button>
        </div>
      )}
    </div>
  );
}

/* ------------------------------------------------------------------ */
/* Forms                                                               */
/* ------------------------------------------------------------------ */

const initialValues = (fields) =>
  Object.fromEntries(fields.map((f) => [f.name, f.default ?? (f.type === 'checkbox' ? false : f.type === 'multi' ? [] : '')]));

const isMoneyField = (f) => f.type === 'number' && /₹/.test(f.label || '');

/**
 * Generic form. fields: [{ name, label, type, options, required, default, list, suggest, min, max, step, placeholder, help }]
 * `suggest` turns a text box into a dropdown of suggestions that still accepts typed values.
 * onSubmit(values) should return a truthy value on success; the form then resets.
 * Fields with `list` become account pickers (`ownOnly` and `differentFrom: '<field>'` narrow a "to" picker); a numeric `customerId` field becomes a customer picker for staff.
 */
export function Form({ fields, onSubmit, submitLabel = 'Submit', tone = '', inline = false, extra }) {
  const user = useUser();
  const [values, setValues] = useState(() => initialValues(fields));
  const [busy, setBusy] = useState(false);
  const mounted = useRef(true);
  useEffect(() => { mounted.current = true; return () => { mounted.current = false; }; }, []);
  const set = (name, v) => setValues((s) => ({ ...s, [name]: v }));

  const submit = async (e) => {
    e.preventDefault();
    if (busy) return;
    const out = {};
    fields.forEach((f) => {
      let v = values[f.name];
      if (f.type === 'number') v = v === '' ? null : Number(v);
      else if (f.type === 'date' || f.type === 'select') v = v === '' ? null : v;
      else if (typeof v === 'string' && v === '' && !f.required) v = null;
      out[f.name] = v;
    });
    setBusy(true);
    try {
      const ok = await onSubmit(out);
      if (ok && mounted.current) setValues(initialValues(fields));
    } finally {
      if (mounted.current) setBusy(false);
    }
  };

  const renderInput = (f) => {
    const v = values[f.name];
    if (f.list) return <AccountInput field={f} value={v} onChange={(x) => set(f.name, x)} excluded={f.differentFrom ? values[f.differentFrom] : undefined} />;
    if (f.name === 'customerId' && f.type === 'number' && isStaff(user)) return <CustomerInput field={f} value={v} onChange={(x) => set(f.name, x)} />;
    if (f.type === 'select') {
      return (
        <select value={v} onChange={(e) => set(f.name, e.target.value)} required={f.required}>
          {!f.required && <option value="">— None —</option>}
          {f.required && v === '' && <option value="" disabled>Choose…</option>}
          {f.options.map((o) => {
            const [ov, ol] = Array.isArray(o) ? o : [o, humanize(o)];
            return <option key={ov} value={ov}>{ol}</option>;
          })}
        </select>
      );
    }
    if (f.type === 'textarea') {
      return <textarea rows={3} value={v} onChange={(e) => set(f.name, e.target.value)} required={f.required} placeholder={f.placeholder} />;
    }
    if (f.type === 'checkbox') {
      return (
        <label className="check-row">
          <input type="checkbox" className="check" checked={v} onChange={(e) => set(f.name, e.target.checked)} />
          <span>{f.checkLabel || 'Yes'}</span>
        </label>
      );
    }
    if (f.type === 'multi') {
      return (
        <div className="chips">
          {f.options.map((opt) => {
            const [o, label] = Array.isArray(opt) ? opt : [opt, humanize(opt)];
            return (
              <label key={o} className={`chip ${v.includes(o) ? 'on' : ''}`}>
                <input type="checkbox" className="check" checked={v.includes(o)}
                  onChange={(e) => set(f.name, e.target.checked ? [...v, o] : v.filter((x) => x !== o))} />
                {label}
              </label>
            );
          })}
        </div>
      );
    }
    const money = isMoneyField(f);
    const input = (
      <input
        type={f.type || 'text'}
        inputMode={f.type === 'number' ? 'decimal' : undefined}
        min={f.min}
        max={f.max}
        step={f.step ?? (f.type === 'number' ? 'any' : undefined)}
        pattern={f.pattern}
        placeholder={f.placeholder || (money ? '0' : undefined)}
        value={v}
        onChange={(e) => set(f.name, e.target.value)}
        required={f.required}
        list={f.suggest ? `suggest-${f.name}` : undefined}
        autoComplete={f.suggest ? 'off' : undefined}
      />
    );
    if (f.suggest) {
      return (
        <>
          {input}
          <datalist id={`suggest-${f.name}`}>
            {f.suggest.map((o) => <option key={o} value={o} />)}
          </datalist>
        </>
      );
    }
    return money ? <div className="money-input"><span className="money-prefix">₹</span>{input}</div> : input;
  };

  return (
    <form onSubmit={submit} className={inline ? 'form-inline' : 'form-grid'}>
      {fields.map((f) => {
        const v = values[f.name];
        const showWords = isMoneyField(f) && v !== '' && !Number.isNaN(Number(v)) && Number(v) >= 1000;
        const Wrapper = f.type === 'multi' || f.type === 'checkbox' || f.list ? 'div' : 'label';
        return (
          <Wrapper key={f.name} className={`field ${f.type === 'textarea' || f.type === 'multi' || f.wide ? 'wide' : ''}`}>
            <span className="field-label">
              {(f.name === 'customerId' && f.type === 'number' && isStaff(user) ? f.label.replace(/\s*ID\b/, '') : f.label).replace(/\s*\(₹\)/, '')}
              {f.required ? <span className="req" aria-hidden="true"> *</span> : <span className="optional">optional</span>}
            </span>
            {renderInput(f)}
            {showWords && <small className="hint">{fmt(v)}</small>}
            {f.help && <small className="hint">{f.help}</small>}
          </Wrapper>
        );
      })}
      <div className="form-actions">
        <button className={`btn ${tone}`} type="submit" disabled={busy}>
          {busy ? <><span className="spinner" /> Please wait…</> : submitLabel}
        </button>
        {extra}
      </div>
    </form>
  );
}

/* ------------------------------------------------------------------ */
/* Confirmation dialog (replaces the browser's confirm box)            */
/* ------------------------------------------------------------------ */

let openConfirm = null;

/** Shows an in-app confirmation and resolves to true or false. */
export function askConfirm(message, { confirmLabel = 'Yes, continue', tone = 'danger' } = {}) {
  if (!openConfirm) return Promise.resolve(window.confirm(message));
  return new Promise((resolve) => openConfirm({ message, confirmLabel, tone, resolve }));
}

export function ConfirmHost() {
  const [req, setReq] = useState(null);
  const okRef = useRef(null);
  useEffect(() => {
    openConfirm = setReq;
    return () => { openConfirm = null; };
  }, []);
  const close = (answer) => { req?.resolve(answer); setReq(null); };
  useEffect(() => {
    if (!req) return undefined;
    okRef.current?.focus();
    const onKey = (e) => { if (e.key === 'Escape') { req.resolve(false); setReq(null); } };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [req]);
  if (!req) return null;
  return (
    <div className="modal-backdrop" onClick={() => close(false)}>
      <div className="modal" role="alertdialog" aria-modal="true" aria-labelledby="confirm-title" onClick={(e) => e.stopPropagation()}>
        <h3 id="confirm-title">Are you sure?</h3>
        <p>{req.message}</p>
        <div className="row" style={{ justifyContent: 'flex-end', marginTop: '1.25rem' }}>
          <button className="btn ghost" onClick={() => close(false)}>Cancel</button>
          <button ref={okRef} className={`btn ${req.tone}`} onClick={() => close(true)}>{req.confirmLabel}</button>
        </div>
      </div>
    </div>
  );
}

/** A small button that runs an API call and reports the outcome. */
export function Action({ run, notify, label, call, done, tone = 'ghost', confirm: confirmText, after, customerOnly }) {
  const [busy, setBusy] = useState(false);
  const user = useUser();
  if (customerOnly && isStaff(user)) return null;
  return (
    <button
      className={`btn sm ${tone}`}
      disabled={busy}
      onClick={async () => {
        if (confirmText && !(await askConfirm(confirmText, { confirmLabel: label, tone: tone === 'ghost' ? '' : tone }))) return;
        setBusy(true);
        try {
          const res = await run(call);
          if (res !== null) {
            if (done) notify(typeof done === 'function' ? done(res) : done);
            after && after(res);
          }
        } finally {
          setBusy(false);
        }
      }}
    >
      {busy ? 'Working…' : label}
    </button>
  );
}

/** Sends an OTP to the signed-in user for the given purpose and hands back the code when the server returns it. */
export async function requestOtp(run, notify, user, purpose, onCode) {
  const res = await run(() => send('/api/otp/send', { email: user.email, purpose, channel: 'EMAIL' }));
  if (res) {
    notify(res.message || 'OTP sent');
    if (res.demoOtp && onCode) onCode(res.demoOtp);
  }
}

/**
 * Optional one-time code box for payments. The bank asks for a code once a payment
 * (or today's payments together) reaches ₹50,000.
 */
export function useHighValueOtp(run, notify, user) {
  const [code, setCode] = useState('');
  const field = (
    <div className="otp-inline">
      <span className="muted small">Paying ₹50,000 or more today?</span>
      <input inputMode="numeric" autoComplete="one-time-code" placeholder="Security code" aria-label="Security code for high-value payment" value={code} onChange={(e) => setCode(e.target.value)} />
      <button type="button" className="btn ghost sm" onClick={() => requestOtp(run, notify, user, 'HIGH_VALUE_TRANSFER', setCode)}>Email me a code</button>
    </div>
  );
  return { code: code || null, clear: () => setCode(''), field };
}

const labelFromKey = (k) => humanize(k.replace(/([a-z])([A-Z])/g, '$1_$2').toUpperCase());

/** Shows an API response as readable label/value pairs instead of raw JSON. */
export function Result({ data, onClose, title = 'Result' }) {
  if (!data) return null;
  const entries = typeof data === 'object' && !Array.isArray(data) ? Object.entries(data) : null;
  const show = (k, v) => {
    if (v === null || v === undefined || v === '') return '—';
    if (typeof v === 'boolean') return v ? 'Yes' : 'No';
    if (typeof v === 'number' && /amount|balance|fee|limit|premium|value/i.test(k)) return fmt(v);
    if (typeof v === 'object') return JSON.stringify(v);
    return humanize(v);
  };
  return (
    <div className="panel result">
      <div className="panel-head">
        <h3>{title}</h3>
        <button className="btn ghost sm" onClick={onClose}>Close</button>
      </div>
      {entries ? (
        <dl className="kv">
          {entries.map(([k, v]) => (
            <React.Fragment key={k}><dt>{labelFromKey(k)}</dt><dd>{show(k, v)}</dd></React.Fragment>
          ))}
        </dl>
      ) : (
        <pre>{JSON.stringify(data, null, 2)}</pre>
      )}
    </div>
  );
}

/**
 * A side panel with the full details of one item.
 * sections: [{ title, rows: [[label, value], ...] }]; progress: { label, value (0-100), caption }.
 */
export function DetailDrawer({ title, subtitle, status, highlight, progress, sections = [], actions, onClose }) {
  useEffect(() => {
    const onKey = (e) => { if (e.key === 'Escape') onClose(); };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [onClose]);
  return (
    <div className="drawer-backdrop" onClick={onClose}>
      <aside className="drawer" role="dialog" aria-modal="true" aria-label={title} onClick={(e) => e.stopPropagation()}>
        <div className="drawer-head">
          <div>
            <h2>{title}</h2>
            {subtitle && <p className="muted">{subtitle}</p>}
          </div>
          <button className="icon-btn" aria-label="Close details" onClick={onClose} autoFocus>×</button>
        </div>
        {status && <div style={{ marginBottom: '1rem' }}><Status value={status} /></div>}
        {highlight && (
          <div className="drawer-highlight">
            {highlight.map(([label, value]) => (
              <div key={label}><span className="muted">{label}</span><strong>{value}</strong></div>
            ))}
          </div>
        )}
        {progress && (
          <div className="drawer-progress">
            <div className="row" style={{ justifyContent: 'space-between' }}>
              <span className="muted">{progress.label}</span>
              <span className="muted">{progress.caption}</span>
            </div>
            <div className="meter"><div style={{ width: `${Math.max(0, Math.min(100, progress.value))}%` }} /></div>
          </div>
        )}
        {sections.map((sec) => (
          <section key={sec.title} className="drawer-section">
            <h4>{sec.title}</h4>
            <dl className="kv">
              {sec.rows.filter(Boolean).map(([label, value]) => (
                <React.Fragment key={label}><dt>{label}</dt><dd>{value === null || value === undefined || value === '' ? '—' : value}</dd></React.Fragment>
              ))}
            </dl>
          </section>
        ))}
        {actions && <div className="drawer-actions">{actions}</div>}
      </aside>
    </div>
  );
}

/* ----------------------------- Interest rates ----------------------------- */

let ratesCache = null;
let ratesPromise = null;

/** Today's published rates (public endpoint), loaded once and shared. Call with fresh=true after a change. */
export function useCurrentRates() {
  const [rates, setRates] = useState(ratesCache || []);
  const load = useCallback((fresh = false) => {
    if (!fresh && ratesCache) { setRates(ratesCache); return; }
    if (fresh || !ratesPromise) {
      ratesPromise = apiFetch('/api/rates/current').then((d) => { ratesCache = d || []; return ratesCache; }).catch(() => ratesCache || []);
    }
    ratesPromise.then((d) => setRates(d));
  }, []);
  useEffect(() => { load(); }, [load]);
  useLive(() => load(true));
  return [rates, load];
}

/** "6.5%" style text for one rate code, or '' while loading. */
export const pct = (v) => (v == null ? '' : `${Number(v).toLocaleString('en-IN', { maximumFractionDigits: 2 })}%`);

/** One line such as "Under 1 year 6.5% · 1 to 2 years 7%" for the given codes. */
export function RatesLine({ codes, labels }) {
  const [rates] = useCurrentRates();
  const shown = codes.map((c, i) => {
    const r = rates.find((x) => x.rateCode === c);
    return r ? `${labels[i]} ${pct(r.annualRate)}` : null;
  }).filter(Boolean);
  if (!shown.length) return null;
  return <p className="rates-line"><strong>Today's rates:</strong> {shown.join(' · ')}<span className="muted"> (per year, fixed when you open it)</span></p>;
}
