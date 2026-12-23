export function getAuth() {
  const token = localStorage.getItem('bank_token');
  const user = JSON.parse(localStorage.getItem('bank_user') || 'null');
  return { token, user };
}

export function setAuth(authData) {
  const user = {
    email: authData.email,
    role: authData.role,
    customerId: authData.customerId,
    fullName: authData.fullName,
    permissions: authData.permissions || [],
    twoFactorEnabled: Boolean(authData.twoFactorEnabled),
    designation: authData.designation || null,
    branchName: authData.branchName || null
  };
  localStorage.setItem('bank_token', authData.token);
  localStorage.setItem('bank_user', JSON.stringify(user));
  return user;
}

export function clearAuth() {
  localStorage.removeItem('bank_token');
  localStorage.removeItem('bank_user');
}

/** The admin only manages employees, batch jobs and reports; day-to-day work needs an employee's permission. */
export const ADMIN_PERMISSIONS = ['VIEW_REPORTS'];

export function hasPerm(user, perm) {
  if (!user) return false;
  if (user.role === 'ADMIN') return ADMIN_PERMISSIONS.includes(perm);
  return user.role === 'EMPLOYEE' && (user.permissions || []).includes(perm);
}

/**
 * The most this employee may approve: kind is 'loan', 'claim' or 'checker'.
 * Returns null when there is no limit (Branch Manager, or an employee without a role).
 */
export function approvalLimit(user, kind) {
  const d = user && user.role === 'EMPLOYEE' ? user.designation : null;
  if (!d) return null;
  const v = { loan: d.loanApprovalLimit, claim: d.claimApprovalLimit, checker: d.checkerApprovalLimit }[kind];
  return v == null ? null : Number(v);
}

/** True when the amount is above this employee's approval limit. */
export function aboveLimit(user, kind, amount) {
  const limit = approvalLimit(user, kind);
  return limit != null && Number(amount) > limit;
}

/** Whole rupees with Indian grouping, e.g. ₹5,00,000. */
export const fmtWhole = (v) => '₹' + Number(v || 0).toLocaleString('en-IN', { maximumFractionDigits: 0 });

export function canUse(user, perm) {
  if (!user) return false;
  return user.role === 'CUSTOMER' || hasPerm(user, perm);
}

/* Screens showing balances subscribe here, so they reload when money moves instead of waiting for a page refresh. */
const dataListeners = new Set();

export function onDataChange(fn) {
  dataListeners.add(fn);
  return () => { dataListeners.delete(fn); };
}

export const dataChanged = () => [...dataListeners].forEach((fn) => fn());

/** Saving anything except sign-in, security codes and alerts can change a balance or a list. */
const changesData = (url, method = 'GET') => method !== 'GET' && !/^\/api\/(auth|otp|notifications)\b/.test(url);

/* The app listens here so it can ask for a new sign-in when the server stops accepting the current one. */
let sessionEndedListener = null;

export function onSessionEnded(fn) {
  sessionEndedListener = fn;
  return () => { if (sessionEndedListener === fn) sessionEndedListener = null; };
}

/** These work without signing in, so an error from them never means the session ended (a wrong password is a 401 too). */
const PUBLIC_API = /^\/api\/(public\/|rates\/current|auth\/(login|staff\/login|register|otp\/send|password-reset))/;

/**
 * An expired or invalid sign-in gets a 401, or a 403 with no message. When someone is signed in but
 * not allowed to do something, the server always says why, so a 403 with a message is not a session problem.
 */
function isSessionEnded(url, status, data, text) {
  if (PUBLIC_API.test(url)) return false;
  return status === 401 || (status === 403 && !data?.message && !/Invalid CORS request/i.test(text));
}

/** Tells the app the session ended, unless someone has signed in again since the request was sent. */
function reportSessionEnded(token) {
  const now = getAuth().token;
  if (!now || now === token) sessionEndedListener?.();
}

export async function apiFetch(url, options = {}) {
  const { token } = getAuth();
  const headers = { 'Content-Type': 'application/json', ...(options.headers || {}) };
  if (token) headers.Authorization = `Bearer ${token}`;

  const res = await fetch(url, { ...options, headers });
  const text = await res.text();
  let data = null;
  try { data = text ? JSON.parse(text) : null; } catch { data = null; }
  if (!res.ok) {
    if (isSessionEnded(url, res.status, data, text)) reportSessionEnded(token);
    let msg;
    if (data?.message) msg = typeof data.message === 'object' ? Object.values(data.message).join(', ') : data.message;
    else if (/Invalid CORS request/i.test(text)) msg = `The server refused this page's address (${window.location.origin}). Open the app at http://localhost:5173, or restart the backend after updating SecurityConfig.`;
    else if (res.status === 502 || res.status === 503 || res.status === 504 || (res.status === 500 && !text)) msg = "Can't reach the bank server. Make sure the Spring Boot backend is running on port 8080.";
    else msg = `Request failed (${res.status})`;
    throw Object.assign(new Error(msg), { status: res.status });
  }
  if (changesData(url, options.method)) dataChanged();
  if (text && data === null) throw new Error('The server sent an unexpected reply. Please try again.');
  return data;
}

export async function downloadPdfOrCsv(url, filename) {
  const { token } = getAuth();
  const res = await fetch(url, { headers: token ? { Authorization: `Bearer ${token}` } : {} });
  if (!res.ok) {
    const text = await res.text();
    let data = null;
    try { data = JSON.parse(text); } catch { data = null; }
    if (isSessionEnded(url, res.status, data, text)) reportSessionEnded(token);
    throw new Error(typeof data?.message === 'string' ? data.message : `Download failed (${res.status})`);
  }
  const blob = await res.blob();
  const link = document.createElement('a');
  link.href = URL.createObjectURL(blob);
  link.download = filename;
  link.click();
  URL.revokeObjectURL(link.href);
}

export const fmt = (v) =>
  '₹' + Number(v || 0).toLocaleString('en-IN', { minimumFractionDigits: 2, maximumFractionDigits: 2 });
