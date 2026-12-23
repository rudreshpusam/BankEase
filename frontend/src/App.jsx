import React, { useCallback, useEffect, useRef, useState } from 'react';
import { Navigate, NavLink, Route, Routes, useLocation, useNavigate } from 'react-router-dom';
import { apiFetch, canUse, clearAuth, fmt, getAuth, hasPerm, onSessionEnded, setAuth } from './api.js';
import { AccountsPage, CustomersPage, DashboardPage, ProfilePage, TransactionsPage } from './pages/Banking.jsx';
import { BranchesPage } from './pages/Branches.jsx';
import { EmployeesPage } from './pages/Employees.jsx';
import { PayeesPage, PaymentsPage } from './pages/Payments.jsx';
import { CardsPage, InsurancePage, InvestmentsPage, LoansPage } from './pages/Products.jsx';
import { RatesPage } from './pages/Rates.jsx';
import { AlertsPage, ApprovalsPage, ChequesLockersPage, ForexPage, SupportPage } from './pages/Services.jsx';
import { ConfirmHost, UserContext, useAutoRefresh, useLive } from './ui.jsx';

/**
 * Sidebar entries, grouped so related things sit together. `show` decides who sees each one,
 * mirroring the backend's role and permission checks. `hint` is the one-line explainer under the page title.
 */
const NAV = [
  { group: 'Overview', to: '/dashboard', label: 'Home', icon: '⌂', show: () => true, page: DashboardPage },
  { group: 'Overview', to: '/profile', label: 'My profile', icon: '☺', hint: 'Your personal details and tax certificate.', show: (u) => u.role === 'CUSTOMER', page: ProfilePage },

  { group: 'Money', to: '/accounts', label: 'Accounts', icon: '▤', hint: 'See balances, download statements, and open new accounts.', show: (u) => canUse(u, 'MANAGE_ACCOUNTS'), page: AccountsPage },
  { group: 'Money', to: '/transactions', label: 'Send money', staffLabel: 'Transactions', icon: '⇄', hint: 'Move money between NovaBank accounts and see your history.', show: (u) => canUse(u, 'PROCESS_TRANSACTIONS'), page: TransactionsPage },
  { group: 'Money', to: '/payments', label: 'Pay & bills', staffLabel: 'Customer payments', icon: '₹', hint: 'Pay by UPI, send to other banks (NEFT, RTGS, IMPS, SWIFT), pay bills, and set up repeat payments.', staffHint: "Monitor customers' UPI IDs, other-bank transfers, bill payments and repeat payments. Staff can settle transfers but can't make payments.", show: (u) => canUse(u, 'PROCESS_TRANSACTIONS'), page: PaymentsPage },
  { group: 'Money', to: '/payees', label: 'Payees & nominees', icon: '👥', hint: 'Save people you pay often, and choose who inherits your accounts.', staffHint: "See customers' saved payees and nominees. Only customers can add or remove them.", show: (u) => canUse(u, 'PROCESS_TRANSACTIONS') || canUse(u, 'MANAGE_ACCOUNTS'), page: PayeesPage },
  { group: 'Money', to: '/forex', label: 'Foreign currency', icon: '$', hint: 'Hold and convert foreign currency in forex wallets.', staffHint: "Today's rates and customers' forex wallets. Only customers can buy or sell currency.", show: (u) => canUse(u, 'PROCESS_TRANSACTIONS'), page: ForexPage },

  { group: 'Products', to: '/cards', label: 'Cards', icon: '▭', hint: 'Debit and credit cards: request, block, set limits, and pay bills.', show: (u) => canUse(u, 'MANAGE_CARDS'), page: CardsPage },
  { group: 'Products', to: '/loans', label: 'Loans', icon: '%', hint: 'Apply for a loan, track EMIs, and download repayment schedules.', show: (u) => canUse(u, 'MANAGE_LOANS'), page: LoansPage },
  { group: 'Products', to: '/investments', label: 'Savings & investments', icon: '↗', hint: 'Fixed deposits (FD), recurring deposits (RD), SIPs and SWPs.', show: (u) => canUse(u, 'MANAGE_INVESTMENTS'), page: InvestmentsPage },
  { group: 'Products', to: '/insurance', label: 'Insurance', icon: '☂', hint: 'Buy cover, see your policies, and make claims.', show: (u) => canUse(u, 'MANAGE_INSURANCE'), page: InsurancePage },
  { group: 'Products', to: '/rates', label: 'Interest rates', icon: '٪', hint: "Today's rates for savings, deposits and loans.", staffHint: 'Publish interest rates. Treasury proposes a change and the Branch Manager approves it; existing deposits and loans keep their rate.', show: (u) => u.role === 'CUSTOMER' || hasPerm(u, 'PROPOSE_RATES') || hasPerm(u, 'APPROVE_RATES'), page: RatesPage },
  { group: 'Products', to: '/cheques-lockers', label: 'Cheques & lockers', icon: '✎', hint: 'Order cheque books, stop cheques, and rent a safe deposit locker.', show: (u) => canUse(u, 'MANAGE_ACCOUNTS'), page: ChequesLockersPage },

  { group: 'Bank operations', to: '/customers', label: 'Customers', icon: '☺', hint: 'Find, add and edit customer profiles.', show: (u) => hasPerm(u, 'MANAGE_CUSTOMERS'), page: CustomersPage },
  { group: 'Bank operations', to: '/approvals', label: 'Approvals', adminLabel: 'Batch jobs', adminHint: 'Run the daily and monthly jobs (interest, SIPs, standing instructions) right now instead of waiting for the schedule.', icon: '✓', hint: 'Approve new accounts and locker surrenders, review requests that need a second person, settle transfers to other banks, and run batch jobs.', show: (u) => u.role !== 'CUSTOMER', page: ApprovalsPage },
  { group: 'Bank operations', to: '/branches', label: 'Branches', icon: '▦', hint: 'Add branches and see who works in each one. Customer requests go only to the employees of the customer\'s branch.', show: (u) => u.role === 'ADMIN', page: BranchesPage },
  { group: 'Bank operations', to: '/employees', label: 'Employees & permissions', icon: '★', hint: 'Add staff and choose which jobs each person can do. Employees do the bank work; you decide who does what.', show: (u) => u.role === 'ADMIN', page: EmployeesPage },

  { group: 'Help & settings', to: '/support', label: 'Help & disputes', icon: '?', hint: 'Raise a support ticket or dispute a transaction.', show: (u) => u.role === 'CUSTOMER' || hasPerm(u, 'MANAGE_SUPPORT'), page: SupportPage },
  { group: 'Help & settings', to: '/alerts', label: 'Alerts & security', icon: '🔔', hint: 'Your notifications, and two-step sign-in (2FA).', show: () => true, page: AlertsPage }
];

const ROLE_LABEL = { CUSTOMER: 'Customer', EMPLOYEE: 'Staff', ADMIN: 'Administrator' };
const initials = (name = '') => name.split(/\s+/).filter(Boolean).slice(0, 2).map((w) => w[0].toUpperCase()).join('') || '?';

export default function App() {
  const [user, setUser] = useState(() => getAuth().user);
  const [loading, setLoading] = useState(0);
  const [toasts, setToasts] = useState([]);
  const [unread, setUnread] = useState(0);
  const [menuOpen, setMenuOpen] = useState(false);
  const toastId = useRef(0);
  const [sessionEnded, setSessionEnded] = useState(false);
  const sessionEndedRef = useRef(false);
  const navigate = useNavigate();
  const location = useLocation();

  const dismiss = useCallback((id) => setToasts((t) => t.filter((x) => x.id !== id)), []);
  const notify = useCallback((msg, error = false) => {
    // The sign-in popup already explains why requests are failing.
    if (error && sessionEndedRef.current) return;
    const id = ++toastId.current;
    setToasts((t) => [...t.slice(-2), { id, msg, error }]);
    // Errors stay longer so there's time to read them.
    setTimeout(() => dismiss(id), error ? 8000 : 4500);
  }, [dismiss]);

  const run = useCallback(async (fn) => {
    setLoading((n) => n + 1);
    try {
      return await fn();
    } catch (err) {
      notify(friendlyError(err), true);
      return null;
    } finally {
      setLoading((n) => n - 1);
    }
  }, [notify]);

  const loadUnread = useCallback(() => {
    if (!getAuth().token) return;
    apiFetch('/api/notifications/unread-count').then((d) => setUnread(d?.unreadCount ?? 0)).catch(() => {});
  }, []);
  useEffect(() => { if (user) loadUnread(); }, [user, loadUnread]);
  useAutoRefresh(sessionEnded ? null : user);
  useLive(loadUnread);

  // Close the mobile menu and go back to the top whenever the page changes.
  useEffect(() => { setMenuOpen(false); window.scrollTo(0, 0); }, [location.pathname]);

  const onLogin = (authData) => {
    const u = setAuth(authData);
    setUser(u);
    notify(`Welcome, ${u.fullName}`);
    navigate('/dashboard');
  };

  const onLogout = () => {
    clearAuth();
    setUser(null);
    navigate('/');
  };

  // On the public home page an ended session just signs out quietly; anywhere else a popup asks for a new sign-in.
  useEffect(() => onSessionEnded(() => {
    if (!user || sessionEndedRef.current) return;
    if (location.pathname === '/') {
      clearAuth();
      setUser(null);
      return;
    }
    sessionEndedRef.current = true;
    setToasts((t) => t.filter((x) => !x.error));
    setSessionEnded(true);
  }), [user, location.pathname]);

  const signInAgain = () => {
    const stored = getAuth().user;
    // Another tab may have signed in as someone else meanwhile; leave that sign-in alone.
    if (!stored || stored.email === user.email) clearAuth();
    sessionEndedRef.current = false;
    setSessionEnded(false);
    setUser(null);
    navigate(user.role === 'CUSTOMER' ? '/login' : '/staff/login');
  };

  const pageProps = { user, setUser, run, notify, onUnreadChange: loadUnread };
  const nav = user ? NAV.filter((n) => n.show(user)) : [];
  const groups = [...new Set(nav.map((n) => n.group))];
  const current = nav.find((n) => location.pathname.startsWith(n.to));
  const labelFor = (n) => (user && user.role === 'ADMIN' && n.adminLabel) || (user && user.role !== 'CUSTOMER' && n.staffLabel) || n.label;
  const hintFor = (n) => (user && user.role === 'ADMIN' && n.adminHint) || (user && user.role !== 'CUSTOMER' && n.staffHint) || n.hint;

  return (
    <UserContext.Provider value={user}>
      {loading > 0 && <div className="loader-bar" role="progressbar" aria-label="Loading" />}
      <div className="toasts" aria-live="polite">
        {toasts.map((t) => (
          <div key={t.id} className={`toast ${t.error ? 'error' : ''}`} role={t.error ? 'alert' : 'status'}>
            <span className="toast-icon">{t.error ? '!' : '✓'}</span>
            <span className="toast-msg">{t.msg}</span>
            <button className="toast-x" aria-label="Dismiss" onClick={() => dismiss(t.id)}>×</button>
          </div>
        ))}
      </div>
      <ConfirmHost />
      {sessionEnded && <SessionEndedDialog staff={user?.role !== 'CUSTOMER'} onSignIn={signInAgain} />}
      <Routes>
        <Route path="/" element={<HomePage user={user} onLogout={onLogout} run={run} notify={notify} />} />
        {!user ? (
          <>
            <Route path="/login" element={<LoginPage portal="customer" onLogin={onLogin} run={run} notify={notify} />} />
            <Route path="/staff/login" element={<LoginPage portal="staff" onLogin={onLogin} run={run} notify={notify} />} />
            <Route path="/staff" element={<Navigate to="/staff/login" replace />} />
            <Route path="/register" element={<RegisterPage onLogin={onLogin} run={run} notify={notify} />} />
            <Route path="*" element={<Navigate to="/" replace />} />
          </>
        ) : (
          <Route
            path="/*"
            element={
              <div className={`shell ${menuOpen ? 'menu-open' : ''}`}>
                <header className="topbar">
                  <button className="icon-btn" aria-label="Open menu" aria-expanded={menuOpen} onClick={() => setMenuOpen(!menuOpen)}>☰</button>
                  <NavLink to="/dashboard" className="brand compact"><div className="logo">NB</div><strong>NovaBank</strong></NavLink>
                  <NavLink to="/alerts" className="icon-btn" aria-label="Alerts">🔔{unread > 0 && <span className="count">{unread}</span>}</NavLink>
                </header>
                <div className="scrim" onClick={() => setMenuOpen(false)} />
                <aside className="sidebar" aria-label="Main menu">
                  <NavLink to="/dashboard" className="brand">
                    <div className="logo">NB</div>
                    <div>
                      <strong>NovaBank</strong>
                      <div className="muted small">Online banking</div>
                    </div>
                  </NavLink>
                  <nav className="nav">
                    {groups.map((g) => (
                      <div key={g} className="nav-group">
                        {g !== 'Overview' && <div className="nav-group-title">{g}</div>}
                        {nav.filter((n) => n.group === g).map((n) => (
                          <NavLink key={n.to} to={n.to}>
                            <span className="nav-icon" aria-hidden="true">{n.icon}</span>
                            <span className="nav-label">{labelFor(n)}</span>
                            {n.to === '/alerts' && unread > 0 && <span className="count">{unread}</span>}
                          </NavLink>
                        ))}
                      </div>
                    ))}
                  </nav>
                  <div className="me">
                    <div className="avatar">{initials(user.fullName)}</div>
                    <div className="me-text">
                      <strong>{user.fullName}</strong>
                      <span className="muted small">{(user.role === 'EMPLOYEE' && user.designation?.label) || ROLE_LABEL[user.role] || user.role} · {user.branchName || user.email}</span>
                    </div>
                  </div>
                  <div className="row">
                    <NavLink to="/" className="btn ghost sm grow">Bank website</NavLink>
                    <button className="btn ghost sm grow" onClick={onLogout}>Sign out</button>
                  </div>
                </aside>
                <main className="main">
                  {current && current.to !== '/dashboard' && (
                    <div className="page-head">
                      <h1>{labelFor(current)}</h1>
                      {hintFor(current) && <p className="muted">{hintFor(current)}</p>}
                    </div>
                  )}
                  <Routes>
                    {nav.map((n) => {
                      const Page = n.page;
                      return <Route key={n.to} path={n.to} element={<Page {...pageProps} />} />;
                    })}
                    <Route path="*" element={<Navigate to="/dashboard" replace />} />
                  </Routes>
                </main>
              </div>
            }
          />
        )}
      </Routes>
    </UserContext.Provider>
  );
}

/** Shown once when the sign-in has expired. Nothing works until the person signs in, so it can't be dismissed. */
function SessionEndedDialog({ staff, onSignIn }) {
  const buttonRef = useRef(null);
  useEffect(() => { buttonRef.current?.focus(); }, []);
  return (
    <div className="modal-backdrop">
      <div className="modal" role="alertdialog" aria-modal="true" aria-labelledby="session-title" aria-describedby="session-text"
        onKeyDown={(e) => { if (e.key === 'Tab') e.preventDefault(); }}>
        <h3 id="session-title">Your session has ended</h3>
        <p id="session-text">For your security, you've been signed out. Your last action may not have gone through. Please sign in again to continue.</p>
        <div className="row" style={{ justifyContent: 'flex-end', marginTop: '1.25rem' }}>
          <button ref={buttonRef} className="btn" onClick={onSignIn}>{staff ? 'Go to employee sign-in' : 'Go to sign-in'}</button>
        </div>
      </div>
    </div>
  );
}

/** Makes server and network errors readable for people who aren't developers. */
function friendlyError(err) {
  const msg = err?.message || '';
  if (/Failed to fetch|NetworkError|Load failed/i.test(msg)) return "Can't reach the bank server. Check your connection and try again.";
  if (/\(401\)|\(403\)/.test(msg)) return "That didn't go through. Please try again.";
  if (/\(5\d\d\)/.test(msg)) return 'Something went wrong on the server. Please try again in a moment.';
  if (/Unexpected token|JSON/i.test(msg)) return 'The server sent an unexpected reply. Please try again.';
  return msg || 'Something went wrong. Please try again.';
}

function HomePage({ user, onLogout, run, notify }) {
  const navigate = useNavigate();
  const [loanPrincipal, setLoanPrincipal] = useState(500000);
  const [loanRate, setLoanRate] = useState(8.5);
  const [loanMonths, setLoanMonths] = useState(60);
  const [fdAmount, setFdAmount] = useState(100000);
  const [fdRate, setFdRate] = useState(7.2);
  const [fdMonths, setFdMonths] = useState(24);
  const [contact, setContact] = useState({ name: '', email: '', subject: '', message: '' });
  const [inquiryRef, setInquiryRef] = useState(null);

  const monthlyRate = Number(loanRate) / 12 / 100;
  const n = Math.max(Number(loanMonths) || 1, 1);
  const emi = monthlyRate === 0
    ? Number(loanPrincipal) / n
    : (Number(loanPrincipal) * monthlyRate * Math.pow(1 + monthlyRate, n)) / (Math.pow(1 + monthlyRate, n) - 1);
  const totalPayable = emi * n;
  const totalInterest = Math.max(0, totalPayable - Number(loanPrincipal));

  const fdMaturity = Number(fdAmount) * Math.pow(1 + Number(fdRate) / 100 / 4, 4 * (Number(fdMonths) / 12));
  const fdInterest = Math.max(0, fdMaturity - Number(fdAmount));

  const submitContact = async (e) => {
    e.preventDefault();
    const res = await run(() =>
      apiFetch('/api/public/contact', {
        method: 'POST',
        body: JSON.stringify(contact)
      })
    );
    if (res) {
      setInquiryRef(res);
      notify(`Inquiry received (${res.referenceNumber})`);
      setContact({ name: '', email: '', subject: '', message: '' });
    }
  };

  return (
    <div>
      <header className="site-header">
        <div className="site-container nav-row">
          <NavLink to="/" className="row" style={{ textDecoration: 'none', color: 'inherit', gap: '0.75rem' }}>
            <div className="logo">NB</div>
            <div>
              <strong>NovaBank</strong>
              <div className="muted" style={{ fontSize: '0.75rem' }}>Trusted Core Banking</div>
            </div>
          </NavLink>
          <nav className="top-nav">
            <a href="#about">About Bank</a>
            <a href="#services">Services &amp; Rates</a>
            <a href="#calculators">Calculators</a>
            <a href="#contact">Contact Us</a>
          </nav>
          <div className="row">
            {user ? (
              <>
                <span className="muted">Hi, <strong>{user.fullName}</strong></span>
                <button className="btn sm" onClick={() => navigate('/dashboard')}>Go to Dashboard</button>
                <button className="btn ghost sm" onClick={onLogout}>Sign Out</button>
              </>
            ) : (
              <>
                <button className="btn ghost sm" onClick={() => navigate('/login')}>Customer Login</button>
                <button className="btn sm" onClick={() => navigate('/register')}>Open Account</button>
                <NavLink to="/staff/login" className="link small">Employee login</NavLink>
              </>
            )}
          </div>
        </div>
      </header>

      <section className="hero-section">
        <div className="site-container hero-grid">
          <div>
            <span className="hero-pill">2FA Protected · Maker-Checker Dual Control · 24×7 Instant Payments</span>
            <h1 style={{ fontSize: 'clamp(1.9rem, 3.2vw, 2.7rem)', lineHeight: 1.18, marginBottom: '1rem' }}>
              Smart, Secure Banking Built for Everyday Life &amp; Long-Term Wealth.
            </h1>
            <p className="muted" style={{ fontSize: '1rem', marginBottom: '1.5rem' }}>
              Open Savings, Current &amp; Joint accounts, pay via UPI QR or NEFT/RTGS/SWIFT, grow wealth with FD, RD, SIP &amp; SWP, manage Loans, Credit Cards &amp; Insurance, and download PDF statements &amp; tax certificates.
            </p>
            <div className="row" style={{ marginBottom: '1.5rem' }}>
              <button className="btn" onClick={() => navigate(user ? '/dashboard' : '/register')}>
                {user ? 'Open Banking Dashboard' : 'Open a Free Account'}
              </button>
              {!user && <button className="btn ghost" onClick={() => navigate('/login')}>Customer Login</button>}
              <a href="#calculators" className="btn ghost" style={{ textDecoration: 'none' }}>Try Calculators</a>
            </div>
            <div className="grid-4" style={{ marginBottom: 0 }}>
              <div className="stat"><span className="muted">Fixed Deposits</span><strong>Up to 7.50%</strong></div>
              <div className="stat"><span className="muted">Loans From</span><strong>8.50% p.a.</strong></div>
              <div className="stat"><span className="muted">UPI &amp; IMPS</span><strong>Zero Fee</strong></div>
              <div className="stat"><span className="muted">Support</span><strong>24×7 Help</strong></div>
            </div>
          </div>

          <div className="panel">
            <h3>Portal Access &amp; Roles</h3>
            <p className="muted" style={{ marginBottom: '0.75rem' }}>Explore customer self-service, employee workflows, and admin governance:</p>
            <div className="stack">
              <div className="stat"><strong>Personal &amp; Joint Customers</strong><span className="muted">Accounts, UPI QR, NEFT/RTGS, Cards, Investments, Insurance &amp; Statements.</span></div>
              <div className="stat"><strong>Bank Employees (RBAC)</strong><span className="muted">Role &amp; permission-scoped Teller, Loan, Wealth &amp; Checker queues.</span></div>
              <div className="stat"><strong>Bank Administrators</strong><span className="muted">Staff provisioning, audit trails &amp; scheduled batch triggers.</span></div>
            </div>
            <div className="row" style={{ marginTop: '1rem' }}>
              <button className="btn" style={{ flex: 1 }} onClick={() => navigate(user ? '/dashboard' : '/login')}>
                {user ? 'Go to Dashboard' : 'Customer Login'}
              </button>
              <a href="#contact" className="btn ghost" style={{ flex: 1, textAlign: 'center', textDecoration: 'none' }}>Contact Us</a>
            </div>
          </div>
        </div>
      </section>

      <section id="about" className="home-section">
        <div className="site-container">
          <h2 style={{ marginBottom: '0.35rem' }}>Why Choose NovaBank?</h2>
          <p className="muted" style={{ marginBottom: '1.25rem' }}>Enterprise-grade security and clear financial visibility from day one.</p>
          <div className="grid-3">
            <div className="panel"><h3>2FA &amp; OTP Protection</h3><p className="muted">Protect logins, password resets, and high-value transfers with OTP checks and rate limiting.</p></div>
            <div className="panel"><h3>Dual-Control Governance</h3><p className="muted">Separate Maker and Checker authorizations prevent unauthorized high-value disbursements.</p></div>
            <div className="panel"><h3>Audit-Ready Reports</h3><p className="muted">Instant CSV/PDF account statements, loan amortization schedules, and annual TDS tax certificates.</p></div>
          </div>
        </div>
      </section>

      <section id="services" className="home-section home-section-alt">
        <div className="site-container">
          <h2 style={{ marginBottom: '0.35rem' }}>Banking Products &amp; Services</h2>
          <p className="muted" style={{ marginBottom: '1.25rem' }}>Comprehensive retail, business, and wealth solutions.</p>
          <div className="grid-3">
            <div className="panel"><span className="badge">Accounts</span><h3 style={{ marginTop: 8 }}>Savings, Current &amp; Joint</h3><p className="muted">Joint holders, nominees, and multi-currency forex wallets.</p></div>
            <div className="panel"><span className="badge">Payments</span><h3 style={{ marginTop: 8 }}>UPI QR, NEFT, RTGS &amp; SWIFT</h3><p className="muted">VPA handles, scannable UPI QR payments, utility bills &amp; Standing Instructions.</p></div>
            <div className="panel"><span className="badge">Lending &amp; Wealth</span><h3 style={{ marginTop: 8 }}>Loans, FD, RD, SIP &amp; SWP</h3><p className="muted">Transparent EMI schedules, automated SIP/SWP payouts, and high-yield deposits.</p></div>
          </div>
        </div>
      </section>

      <section id="calculators" className="home-section">
        <div className="site-container">
          <h2 style={{ marginBottom: '0.35rem' }}>Loan EMI &amp; FD Maturity Calculators</h2>
          <p className="muted" style={{ marginBottom: '1.25rem' }}>Estimate installments and returns instantly.</p>
          <div className="grid-2">
            <div className="panel stack">
              <h3>Loan EMI Calculator</h3>
              <label className="muted">Loan Principal (₹)</label>
              <input type="number" min="10000" step="10000" value={loanPrincipal} onChange={(e) => setLoanPrincipal(e.target.value)} />
              <div className="grid-2">
                <div>
                  <label className="muted">Rate (% p.a.)</label>
                  <input type="number" step="0.1" value={loanRate} onChange={(e) => setLoanRate(e.target.value)} />
                </div>
                <div>
                  <label className="muted">Tenure (Months)</label>
                  <input type="number" min="1" value={loanMonths} onChange={(e) => setLoanMonths(e.target.value)} />
                </div>
              </div>
              <div className="calc-box">
                <div><span className="muted">Monthly EMI</span><strong>{fmt(emi)}</strong></div>
                <div><span className="muted">Total Interest</span><strong>{fmt(totalInterest)}</strong></div>
                <div><span className="muted">Total Payable</span><strong>{fmt(totalPayable)}</strong></div>
              </div>
            </div>

            <div className="panel stack">
              <h3>Fixed Deposit Calculator</h3>
              <label className="muted">Deposit Amount (₹)</label>
              <input type="number" min="1000" step="5000" value={fdAmount} onChange={(e) => setFdAmount(e.target.value)} />
              <div className="grid-2">
                <div>
                  <label className="muted">FD Rate (% p.a.)</label>
                  <input type="number" step="0.1" value={fdRate} onChange={(e) => setFdRate(e.target.value)} />
                </div>
                <div>
                  <label className="muted">Tenure (Months)</label>
                  <input type="number" min="1" value={fdMonths} onChange={(e) => setFdMonths(e.target.value)} />
                </div>
              </div>
              <div className="calc-box">
                <div><span className="muted">Estimated Maturity</span><strong>{fmt(fdMaturity)}</strong></div>
                <div><span className="muted">Interest Earned</span><strong>{fmt(fdInterest)}</strong></div>
                <div><span className="muted">Compounding</span><strong>Quarterly</strong></div>
              </div>
            </div>
          </div>
        </div>
      </section>

      <section id="contact" className="home-section home-section-alt">
        <div className="site-container">
          <h2 style={{ marginBottom: '0.35rem' }}>Contact NovaBank &amp; Customer Care</h2>
          <p className="muted" style={{ marginBottom: '1.25rem' }}>Send an inquiry to our customer support team or reach our Mumbai Head Office.</p>
          <div className="grid-2">
            <div className="panel">
              <h3 style={{ marginBottom: '0.75rem' }}>Send an Inquiry</h3>
              <form onSubmit={submitContact} className="stack">
                <input placeholder="Your Full Name" value={contact.name} onChange={(e) => setContact({ ...contact, name: e.target.value })} required />
                <input type="email" placeholder="Email Address" value={contact.email} onChange={(e) => setContact({ ...contact, email: e.target.value })} required />
                <input placeholder="Topic / Subject" value={contact.subject} onChange={(e) => setContact({ ...contact, subject: e.target.value })} required />
                <textarea rows="4" placeholder="How can NovaBank help you?" value={contact.message} onChange={(e) => setContact({ ...contact, message: e.target.value })} required />
                <button className="btn" type="submit">Send Message</button>
              </form>
              {inquiryRef && (
                <div className="panel" style={{ marginTop: '0.9rem', marginBottom: 0 }}>
                  <strong>Thank you!</strong> Ref: <code>{inquiryRef.referenceNumber}</code> — {inquiryRef.message}
                </div>
              )}
            </div>
            <div className="panel stack">
              <h3>Head Office &amp; Support Channels</h3>
              <div><strong>Corporate Headquarters</strong><p className="muted">NovaBank Tower, 42 Residency Financial District, Mumbai 400001</p></div>
              <div><strong>24×7 Toll-Free Helpline</strong><p className="muted">1800-209-6682 (Domestic) · +91-22-4890-1100 (Global)</p></div>
              <div><strong>Support Email</strong><p className="muted">support@novabank.example · grievance@novabank.example</p></div>
              <div><strong>Branch Hours</strong><p className="muted">Mon – Sat: 9:30 AM – 4:30 PM</p></div>
            </div>
          </div>
        </div>
      </section>

      <footer className="site-footer">
        <div className="site-container row" style={{ justifyContent: 'space-between' }}>
          <span><strong>NovaBank Digital Core</strong> <span className="muted">· Secure Online Banking</span></span>
          <div className="row">
            <a href="#about" className="link">About</a>
            <a href="#services" className="link">Services</a>
            <a href="#calculators" className="link">Calculators</a>
            <a href="#contact" className="link">Contact</a>
          </div>
        </div>
      </footer>
    </div>
  );
}


function Field({ label, hint, optional, children }) {
  return (
    <label className="field">
      <span className="field-label">{label}{optional && <span className="optional">optional</span>}</span>
      {children}
      {hint && <small className="hint">{hint}</small>}
    </label>
  );
}

function PasswordInput({ value, onChange, placeholder, minLength, autoComplete, pattern, title }) {
  const [show, setShow] = useState(false);
  return (
    <div className="pw-input">
      <input type={show ? 'text' : 'password'} value={value} onChange={onChange} placeholder={placeholder}
        minLength={minLength} pattern={pattern} title={title} autoComplete={autoComplete} required />
      <button type="button" className="pw-toggle" onClick={() => setShow(!show)} aria-label={show ? 'Hide password' : 'Show password'}>
        {show ? 'Hide' : 'Show'}
      </button>
    </div>
  );
}

function SubmitButton({ busy, children, tone = '' }) {
  return (
    <button type="submit" className={`btn ${tone} block`} disabled={busy}>
      {busy ? <><span className="spinner" /> Please wait…</> : children}
    </button>
  );
}

function AuthLayout({ title, subtitle, children, switchTo, staff = false }) {
  return (
    <div className={`auth-wrap ${staff ? 'staff' : ''}`}>
      <div className="auth-box">
        <div className="row" style={{ justifyContent: 'space-between', marginBottom: '1.25rem' }}>
          <NavLink to="/" className="brand compact"><div className="logo">NB</div><strong>NovaBank</strong></NavLink>
          {switchTo}
        </div>
        <h1 className="auth-title">{title}</h1>
        <p className="muted" style={{ marginBottom: '1.25rem' }}>{subtitle}</p>
        {children}
      </div>
    </div>
  );
}

function RegisterPage({ onLogin, run }) {
  const [form, setForm] = useState({ fullName: '', email: '', password: '', phone: '', panNumber: '', address: '', dateOfBirth: '', branchId: '' });
  const [busy, setBusy] = useState(false);
  const [branches, setBranches] = useState([]);
  const set = (k) => (e) => setForm({ ...form, [k]: e.target.value });

  useEffect(() => {
    run(() => apiFetch('/api/public/branches')).then((list) => {
      if (!list) return;
      setBranches(list);
      if (list.length === 1) setForm((f) => ({ ...f, branchId: String(list[0].id) }));
    });
  }, []);

  const submit = async (e) => {
    e.preventDefault();
    setBusy(true);
    const data = await run(() =>
      apiFetch('/api/auth/register', {
        method: 'POST',
        body: JSON.stringify({ ...form, panNumber: form.panNumber.toUpperCase(), dateOfBirth: form.dateOfBirth || null, branchId: Number(form.branchId) || null })
      })
    );
    setBusy(false);
    if (data) onLogin(data);
  };

  return (
    <AuthLayout
      title="Open your NovaBank account"
      subtitle="Takes about a minute. You'll be signed in straight away."
      switchTo={<span className="muted">Already a customer? <NavLink to="/login" className="link">Sign in</NavLink></span>}
    >
      <form onSubmit={submit} className="stack">
        <Field label="Full name"><input value={form.fullName} onChange={set('fullName')} autoComplete="name" required /></Field>
        <Field label="Email"><input type="email" value={form.email} onChange={set('email')} autoComplete="email" required /></Field>
        <Field label="Password" hint="At least 8 characters, with a letter and a number.">
          <PasswordInput value={form.password} onChange={set('password')} minLength={8} pattern="(?=.*[A-Za-z])(?=.*[0-9]).{8,}" title="At least 8 characters, with a letter and a number" autoComplete="new-password" />
        </Field>
        <div className="grid-2 tight">
          <Field label="Mobile number" hint="10 digits, no country code.">
            <input inputMode="numeric" pattern="[0-9]{10}" maxLength={10} value={form.phone} onChange={(e) => setForm({ ...form, phone: e.target.value.replace(/\D/g, '') })} autoComplete="tel-national" required />
          </Field>
          <Field label="PAN" hint="As printed on your PAN card, e.g. ABCDE1234F.">
            <input value={form.panNumber} onChange={(e) => setForm({ ...form, panNumber: e.target.value.toUpperCase() })} maxLength={10} pattern="[A-Z]{5}[0-9]{4}[A-Z]" title="5 letters, 4 digits, 1 letter, e.g. ABCDE1234F" style={{ textTransform: 'uppercase' }} required />
          </Field>
        </div>
        <Field label="Address"><input value={form.address} onChange={set('address')} autoComplete="street-address" required /></Field>
        <Field label="Home branch" hint="This branch looks after your accounts and requests. You can still send money to any branch.">
          <select value={form.branchId} onChange={set('branchId')} required>
            <option value="" disabled>Choose a branch…</option>
            {branches.map((b) => <option key={b.id} value={b.id}>{b.name} · {b.city}</option>)}
          </select>
        </Field>
        <Field label="Date of birth" optional><input type="date" value={form.dateOfBirth} onChange={set('dateOfBirth')} /></Field>
        <SubmitButton busy={busy} tone="success">Create my account</SubmitButton>
        <p className="muted small">Next, apply for a Savings or Current account from the Accounts page. A bank employee approves it before you can use it.</p>
      </form>
    </AuthLayout>
  );
}

const CUSTOMER_DEMO_USERS = [
  { label: 'Alice Sharma', email: 'alice@bank.com', password: 'Customer@123' },
  { label: 'Bob Verma', email: 'bob@bank.com', password: 'Customer@123' }
];

const STAFF_DEMO_USERS = [
  { label: 'Branch manager', email: 'branch.manager@bank.com', password: 'Emp@123' },
  { label: 'Operations manager', email: 'ops.manager@bank.com', password: 'Emp@123' },
  { label: 'Loan officer', email: 'loan.officer@bank.com', password: 'Emp@123' },
  { label: 'Relationship manager', email: 'wealth.officer@bank.com', password: 'Emp@123' },
  { label: 'Customer service', email: 'cso@bank.com', password: 'Emp@123' },
  { label: 'Treasury', email: 'treasury@bank.com', password: 'Emp@123' },
  { label: 'Teller', email: 'teller@bank.com', password: 'Emp@123' },
  { label: 'Admin (IT)', email: 'admin@bank.com', password: 'Admin@123' }
];

/** What differs between the customer login (/login) and the staff portal (/staff/login). */
const PORTALS = {
  customer: {
    endpoint: '/api/auth/login',
    title: 'Sign in to NetBanking',
    subtitle: 'Welcome to NovaBank NetBanking. Sign in to manage your money.',
    demoUsers: CUSTOMER_DEMO_USERS,
    demoText: 'Just exploring? Fill in a demo customer:'
  },
  staff: {
    endpoint: '/api/auth/staff/login',
    title: 'Staff sign-in',
    subtitle: 'For NovaBank employees and IT administrators only. Use your work email.',
    demoUsers: STAFF_DEMO_USERS,
    demoText: 'Demo staff accounts:'
  }
};

function LoginPage({ portal = 'customer', onLogin, run, notify }) {
  const cfg = PORTALS[portal];
  const isStaffPortal = portal === 'staff';
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [otpCode, setOtpCode] = useState('');
  const [needsOtp, setNeedsOtp] = useState(false);
  const [resetting, setResetting] = useState(false);
  const [reset, setReset] = useState({ otpCode: '', newPassword: '' });
  const [busy, setBusy] = useState(false);

  const sendResetOtp = async () => {
    const res = await run(() =>
      apiFetch('/api/auth/otp/send', { method: 'POST', body: JSON.stringify({ email, purpose: 'PASSWORD_RESET', channel: 'EMAIL' }) })
    );
    if (res) {
      notify(res.message || 'We emailed you a code');
      if (res.demoOtp) setReset((r) => ({ ...r, otpCode: res.demoOtp }));
    }
  };

  const submitReset = async (e) => {
    e.preventDefault();
    setBusy(true);
    const res = await run(() =>
      apiFetch('/api/auth/password-reset', { method: 'POST', body: JSON.stringify({ email, ...reset }) })
    );
    setBusy(false);
    if (res) {
      notify(res.message || 'Password changed. Sign in with your new password.');
      setPassword('');
      setReset({ otpCode: '', newPassword: '' });
      setResetting(false);
    }
  };

  const submit = async (e) => {
    e.preventDefault();
    setBusy(true);
    let failure = null;
    const data = await run(() =>
      apiFetch(cfg.endpoint, {
        method: 'POST',
        body: JSON.stringify({ email, password, otpCode: otpCode || null })
      }).catch((err) => { failure = err; throw err; })
    );
    setBusy(false);
    if (data) onLogin(data);
    // If the account has 2FA, show the code box instead of leaving people guessing.
    else if (failure && /otp|2fa|two.?factor/i.test(failure.message)) setNeedsOtp(true);
  };

  const sendOtp = async () => {
    const res = await run(() =>
      apiFetch('/api/auth/otp/send', {
        method: 'POST',
        body: JSON.stringify({ email, purpose: 'LOGIN', channel: 'EMAIL' })
      })
    );
    if (res) {
      if (res.demoOtp) setOtpCode(res.demoOtp);
      notify(res.message || 'We emailed you a code');
    }
  };

  if (resetting) {
    return (
      <AuthLayout staff={isStaffPortal} title="Reset your password" subtitle="We'll email you a one-time code to confirm it's you."
        switchTo={<button type="button" className="link-btn" onClick={() => setResetting(false)}>← Back to sign in</button>}>
        <form onSubmit={submitReset} className="stack">
          <Field label="Email"><input type="email" value={email} onChange={(e) => setEmail(e.target.value)} autoComplete="email" required /></Field>
          <Field label="One-time code" hint="Press “Email me a code”, then type the code here.">
            <div className="row nowrap">
              <input className="grow" inputMode="numeric" value={reset.otpCode} onChange={(e) => setReset({ ...reset, otpCode: e.target.value })} required />
              <button type="button" className="btn ghost" onClick={sendResetOtp} disabled={!email}>Email me a code</button>
            </div>
          </Field>
          <Field label="New password" hint="At least 8 characters.">
            <PasswordInput value={reset.newPassword} onChange={(e) => setReset({ ...reset, newPassword: e.target.value })} minLength={8} autoComplete="new-password" />
          </Field>
          <SubmitButton busy={busy}>Set new password</SubmitButton>
        </form>
      </AuthLayout>
    );
  }

  return (
    <AuthLayout
      staff={isStaffPortal}
      title={cfg.title}
      subtitle={cfg.subtitle}
      switchTo={isStaffPortal
        ? <span className="portal-tag">Staff portal · Internal use</span>
        : <span className="muted">New here? <NavLink to="/register" className="link">Open an account</NavLink></span>}
    >
      <form onSubmit={submit} className="stack">
        <Field label="Email"><input type="email" value={email} onChange={(e) => setEmail(e.target.value)} autoComplete="username" autoFocus required /></Field>
        <Field label="Password">
          <PasswordInput value={password} onChange={(e) => setPassword(e.target.value)} autoComplete="current-password" />
        </Field>
        <div className="row" style={{ justifyContent: 'space-between' }}>
          <label className="check-row">
            <input type="checkbox" className="check" checked={needsOtp} onChange={(e) => setNeedsOtp(e.target.checked)} />
            <span className="small">I use two-step sign-in (2FA)</span>
          </label>
          <button type="button" className="link-btn" onClick={() => setResetting(true)}>Forgot password?</button>
        </div>
        {needsOtp && (
          <Field label="Sign-in code" hint="We'll email a 6-digit code to the address above.">
            <div className="row nowrap">
              <input className="grow" inputMode="numeric" autoComplete="one-time-code" value={otpCode} onChange={(e) => setOtpCode(e.target.value)} />
              <button type="button" className="btn ghost" onClick={sendOtp} disabled={!email}>Email me a code</button>
            </div>
          </Field>
        )}
        <SubmitButton busy={busy}>Sign in</SubmitButton>
      </form>
      <div className="demo-box">
        <div className="muted small" style={{ marginBottom: '0.5rem' }}>{cfg.demoText}</div>
        <div className="chips">
          {cfg.demoUsers.map((d) => (
            <button key={d.email} type="button" className={`chip ${email === d.email ? 'on' : ''}`} onClick={() => { setEmail(d.email); setPassword(d.password); }}>
              {d.label}
            </button>
          ))}
        </div>
      </div>
      <p className="portal-switch">
        {isStaffPortal
          ? <>Not bank staff? <NavLink to="/login" className="link">Go to customer NetBanking</NavLink></>
          : <>Bank staff? <NavLink to="/staff/login" className="link">Sign in here</NavLink></>}
      </p>
    </AuthLayout>
  );
}
