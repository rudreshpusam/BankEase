const state = {
    token: localStorage.getItem('bank_token') || null,
    user: JSON.parse(localStorage.getItem('bank_user') || 'null')
};

let activeLoaders = 0;

function ensureChrome() {
    if (!document.getElementById('global-loader')) {
        const loader = document.createElement('div');
        loader.id = 'global-loader';
        loader.className = 'loader-overlay hidden';
        loader.setAttribute('aria-hidden', 'true');
        loader.innerHTML = `
            <div class="loader-card">
                <div class="spinner"></div>
                <p id="loader-text">Processing request...</p>
            </div>`;
        document.body.prepend(loader);
    }

    if (!document.getElementById('toast-container')) {
        const toasts = document.createElement('div');
        toasts.id = 'toast-container';
        toasts.className = 'toast-container';
        document.body.prepend(toasts);
    }
}

function showLoader(text = 'Loading...') {
    ensureChrome();
    activeLoaders++;
    document.getElementById('loader-text').textContent = text;
    document.getElementById('global-loader').classList.remove('hidden');
}

function hideLoader() {
    activeLoaders = Math.max(0, activeLoaders - 1);
    if (activeLoaders === 0) {
        const loader = document.getElementById('global-loader');
        if (loader) loader.classList.add('hidden');
    }
}

function toast(message, type = 'success') {
    ensureChrome();
    const container = document.getElementById('toast-container');
    const el = document.createElement('div');
    el.className = `toast ${type}`;
    el.textContent = message;
    container.appendChild(el);
    setTimeout(() => el.remove(), 4500);
}

async function apiFetch(url, options = {}, loaderText = 'Processing...') {
    showLoader(loaderText);
    try {
        const headers = { 'Content-Type': 'application/json', ...(options.headers || {}) };
        if (state.token) {
            headers['Authorization'] = `Bearer ${state.token}`;
        }
        const res = await fetch(url, { ...options, headers });
        const text = await res.text();
        const data = text ? JSON.parse(text) : null;

        if (!res.ok) {
            if (res.status === 401 && !url.startsWith('/api/auth/')) {
                logout(false);
                return null;
            }
            const msg = data?.message
                ? (typeof data.message === 'object' ? Object.values(data.message).join(', ') : data.message)
                : `Request failed (${res.status})`;
            throw new Error(msg);
        }
        return data;
    } finally {
        hideLoader();
    }
}

async function downloadProtectedFile(url, filename) {
    showLoader('Generating document...');
    try {
        const headers = {};
        if (state.token) headers['Authorization'] = `Bearer ${state.token}`;
        const res = await fetch(url, { headers });
        if (!res.ok) throw new Error(`Download failed (${res.status})`);
        const blob = await res.blob();
        const link = document.createElement('a');
        link.href = URL.createObjectURL(blob);
        link.download = filename;
        document.body.appendChild(link);
        link.click();
        link.remove();
        URL.revokeObjectURL(link.href);
        toast(`Downloaded ${filename}`);
    } catch (err) {
        toast(err.message, 'error');
    } finally {
        hideLoader();
    }
}

function formatCurrency(val) {
    return '₹' + Number(val || 0).toLocaleString('en-IN', { minimumFractionDigits: 2, maximumFractionDigits: 2 });
}

function saveAuth(authData) {
    state.token = authData.token;
    state.user = {
        email: authData.email,
        role: authData.role,
        customerId: authData.customerId,
        fullName: authData.fullName,
        permissions: authData.permissions || [],
        twoFactorEnabled: Boolean(authData.twoFactorEnabled)
    };
    localStorage.setItem('bank_token', state.token);
    localStorage.setItem('bank_user', JSON.stringify(state.user));
}

function hasPermission(permission) {
    if (!state.user) return false;
    if (state.user.role === 'ADMIN') return true;
    return state.user.role === 'EMPLOYEE' && (state.user.permissions || []).includes(permission);
}

function isStaff() {
    return state.user && (state.user.role === 'ADMIN' || state.user.role === 'EMPLOYEE');
}

function canUseModule(permission) {
    if (!state.user) return false;
    if (state.user.role === 'CUSTOMER') return true;
    return hasPermission(permission);
}

function logout(redirect = true) {
    state.token = null;
    state.user = null;
    localStorage.removeItem('bank_token');
    localStorage.removeItem('bank_user');
    if (redirect) {
        window.location.href = '/login.html';
    }
}

function initProtectedPage(activePage, requiredPermission = null, adminOnly = false) {
    ensureChrome();
    if (!state.token || !state.user) {
        window.location.href = '/login.html';
        return false;
    }
    if (adminOnly && state.user.role !== 'ADMIN') {
        window.location.href = '/dashboard.html';
        return false;
    }
    if (requiredPermission && state.user.role === 'EMPLOYEE' && !hasPermission(requiredPermission)) {
        window.location.href = '/dashboard.html';
        return false;
    }
    if (requiredPermission && state.user.role === 'CUSTOMER' && requiredPermission === 'MANAGE_CUSTOMERS') {
        window.location.href = '/dashboard.html';
        return false;
    }

    const isAdmin = state.user.role === 'ADMIN';
    const sidebar = document.getElementById('sidebar');
    if (sidebar) {
        const navItems = [
            { id: 'dashboard', href: '/dashboard.html', label: 'Dashboard', show: true },
            { id: 'accounts', href: '/accounts.html', label: 'Bank Accounts & Joint', show: canUseModule('MANAGE_ACCOUNTS') },
            { id: 'transactions', href: '/transactions.html', label: 'Transfers & Statements', show: canUseModule('PROCESS_TRANSACTIONS') },
            { id: 'payments', href: '/payments.html', label: 'UPI / NEFT / Bills / SI', show: canUseModule('PROCESS_TRANSACTIONS') },
            { id: 'loans', href: '/loans.html', label: 'Loans & EMI', show: canUseModule('MANAGE_LOANS') },
            { id: 'investments', href: '/investments.html', label: 'FD / RD / SIP / SWP', show: canUseModule('MANAGE_INVESTMENTS') },
            { id: 'insurance', href: '/insurance.html', label: 'Insurance & Claims', show: canUseModule('MANAGE_INSURANCE') },
            { id: 'cards', href: '/cards-beneficiaries.html', label: 'Debit/Credit Cards & Payees', show: canUseModule('MANAGE_CARDS') || canUseModule('PROCESS_TRANSACTIONS') },
            { id: 'services', href: '/services.html', label: 'Cheque / Locker / FX / Help', show: true },
            { id: 'approvals', href: '/approvals.html', label: 'Maker-Checker & Batch', show: isStaff() },
            { id: 'notifications', href: '/notifications.html', label: 'Alerts & 2FA Settings <span id="nav-unread" class="badge"></span>', show: true },
            { id: 'customers', href: '/customers.html', label: 'Customers', show: isAdmin || hasPermission('MANAGE_CUSTOMERS') },
            { id: 'employees', href: '/employees.html', label: 'Employees & Permissions', show: isAdmin }
        ];

        const navHtml = navItems
            .filter(item => item.show)
            .map(item => `<a class="nav-btn ${activePage === item.id ? 'active' : ''}" href="${item.href}">${item.label}</a>`)
            .join('');

        sidebar.innerHTML = `
            <div>
                <div class="brand-header sidebar-brand">
                    <div class="brand-logo">NB</div>
                    <div>
                        <h2>NovaBank</h2>
                        <span class="badge">${state.user.role}</span>
                    </div>
                </div>
                <nav class="nav-links">
                    ${navHtml}
                    <a class="nav-link-ext" href="/index.html">← Bank Home Page</a>
                    <a class="nav-link-ext" href="/swagger-ui.html" target="_blank">Swagger API Docs ↗</a>
                </nav>
            </div>
            <div class="sidebar-footer">
                <div class="user-chip">
                    <strong>${state.user.fullName}</strong>
                    <small>${state.user.email}</small>
                </div>
                <button id="logout-btn" class="btn btn-ghost btn-sm" style="width:100%;">Sign Out</button>
            </div>
        `;
        document.getElementById('logout-btn').addEventListener('click', () => logout(true));
        refreshUnreadBadge();
    }
    return true;
}

async function refreshUnreadBadge() {
    try {
        const res = await fetch('/api/notifications/unread-count', {
            headers: { 'Authorization': `Bearer ${state.token}` }
        });
        if (!res.ok) return;
        const data = await res.json();
        const badge = document.getElementById('nav-unread');
        if (badge) {
            badge.textContent = data.unreadCount > 0 ? data.unreadCount : '';
        }
    } catch (_) {}
}

function renderTransactionTable(containerId, items) {
    const rows = items.map(tx => `
        <tr>
            <td><code>${tx.referenceNumber}</code></td>
            <td><span class="badge ${tx.type.toLowerCase()}">${tx.type}</span></td>
            <td>${tx.sourceAccountNumber || '-'}</td>
            <td>${tx.targetAccountNumber || '-'}</td>
            <td><strong>${formatCurrency(tx.amount)}</strong></td>
            <td>${tx.balanceAfter == null ? '—' : formatCurrency(tx.balanceAfter)}</td>
            <td>${tx.description || '-'}</td>
            <td>${new Date(tx.createdAt).toLocaleString()}</td>
        </tr>
    `).join('');

    document.getElementById(containerId).innerHTML = rows ? `
        <table>
            <thead>
                <tr>
                    <th>Reference</th><th>Type</th><th>From</th><th>To</th>
                    <th>Amount</th><th>Balance After</th><th>Description</th><th>Time</th>
                </tr>
            </thead>
            <tbody>${rows}</tbody>
        </table>` : '<p class="muted">No transactions found.</p>';
}

async function attachAccountSuggestions(inputIds = []) {
    if (!state.token || !inputIds.length) return;
    try {
        const res = await fetch('/api/accounts?page=0&size=50', {
            headers: { 'Authorization': `Bearer ${state.token}` }
        });
        if (!res.ok) return;
        const pageData = await res.json();
        const accounts = pageData.content || [];
        if (!accounts.length) return;

        let datalist = document.getElementById('my-accounts-list');
        if (!datalist) {
            datalist = document.createElement('datalist');
            datalist.id = 'my-accounts-list';
            document.body.appendChild(datalist);
        }
        datalist.innerHTML = accounts
            .map(a => `<option value="${a.accountNumber}">${a.accountNumber} — ${a.customerName} (${a.accountType}: ${formatCurrency(a.balance)})</option>`)
            .join('');

        inputIds.forEach(id => {
            const input = document.getElementById(id);
            if (input) {
                input.setAttribute('list', 'my-accounts-list');
                input.setAttribute('autocomplete', 'off');
            }
        });
    } catch (_) {}
}
