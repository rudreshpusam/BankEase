let accountsPage = 0;
let accountsTotalPages = 1;

if (initProtectedPage('accounts', 'MANAGE_ACCOUNTS')) {
    const canManage = hasPermission('MANAGE_ACCOUNTS');
    document.getElementById('account-customer-id-wrap').classList.toggle('hidden', !canManage);
    attachAccountSuggestions(['jh-account']);
    loadAccounts();
}

async function loadAccounts() {
    try {
        const data = await apiFetch(`/api/accounts?page=${accountsPage}&size=5`, {}, 'Loading accounts...');
        if (!data) return;

        accountsTotalPages = Math.max(1, data.totalPages || 1);
        document.getElementById('accounts-page-info').textContent = `Page ${data.page + 1} of ${accountsTotalPages}`;

        const canManage = hasPermission('MANAGE_ACCOUNTS');
        const rows = (data.content || []).map(a => {
            const joints = (a.jointHolderNames || []).length ? `<br><small class="muted">Joint: ${a.jointHolderNames.join(', ')}</small>` : '';
            return `
            <tr>
                <td><strong>${a.accountNumber}</strong></td>
                <td>${a.accountType}</td>
                <td>${a.customerName} (#${a.customerId})${joints}</td>
                <td><strong>${formatCurrency(a.balance)}</strong></td>
                <td><span class="badge ${a.status.toLowerCase()}">${a.status}</span></td>
                <td>
                    <button class="btn btn-ghost btn-sm" onclick="downloadProtectedFile('/api/statements/account/${a.accountNumber}/pdf', 'statement-${a.accountNumber}.pdf')">PDF</button>
                    <button class="btn btn-ghost btn-sm" onclick="downloadProtectedFile('/api/statements/account/${a.accountNumber}/csv', 'statement-${a.accountNumber}.csv')">CSV</button>
                    ${canManage && a.status === 'PENDING' ? `
                    <button class="btn btn-ghost btn-sm" onclick="reviewAccount('${a.accountNumber}', true)">Approve</button>
                    <button class="btn btn-warning btn-sm" onclick="reviewAccount('${a.accountNumber}', false)">Reject</button>
                    ` : canManage && a.status !== 'REJECTED' ? `
                    <button class="btn btn-ghost btn-sm" onclick="setAccountStatus('${a.accountNumber}', 'ACTIVE')">Activate</button>
                    <button class="btn btn-warning btn-sm" onclick="setAccountStatus('${a.accountNumber}', 'FROZEN')">Freeze</button>
                    ` : ''}
                </td>
            </tr>`;
        }).join('');

        document.getElementById('accounts-table').innerHTML = rows ? `
            <table>
                <thead>
                    <tr>
                        <th>Account #</th><th>Type</th><th>Customer / Joint</th><th>Balance</th><th>Status</th><th>Actions &amp; Statements</th>
                    </tr>
                </thead>
                <tbody>${rows}</tbody>
            </table>` : '<p class="muted">No accounts found.</p>';
    } catch (err) {
        toast(err.message, 'error');
    }
}

function changeAccountsPage(delta) {
    const next = accountsPage + delta;
    if (next >= 0 && next < accountsTotalPages) {
        accountsPage = next;
        loadAccounts();
    }
}

document.getElementById('create-account-form').addEventListener('submit', async (e) => {
    e.preventDefault();
    try {
        const canManage = hasPermission('MANAGE_ACCOUNTS');
        const custIdVal = document.getElementById('acc-customer-id').value;
        const created = await apiFetch('/api/accounts', {
            method: 'POST',
            body: JSON.stringify({
                customerId: canManage ? Number(custIdVal) : state.user.customerId,
                accountType: document.getElementById('acc-type').value,
                initialDeposit: Number(document.getElementById('acc-deposit').value || 0)
            })
        }, 'Opening account...');
        toast(created?.status === 'PENDING' ? 'Application sent. A bank employee has to approve it.' : 'Bank account created!');
        loadAccounts();
    } catch (err) {
        toast(err.message, 'error');
    }
});

document.getElementById('joint-holder-form').addEventListener('submit', async (e) => {
    e.preventDefault();
    try {
        const accNum = document.getElementById('jh-account').value.trim();
        const custId = Number(document.getElementById('jh-customer-id').value);
        await apiFetch(`/api/accounts/${encodeURIComponent(accNum)}/joint-holders`, {
            method: 'POST',
            body: JSON.stringify({ customerId: custId })
        }, 'Adding joint holder...');
        toast('Joint holder added!');
        e.target.reset();
        loadAccounts();
    } catch (err) {
        toast(err.message, 'error');
    }
});

async function reviewAccount(accountNumber, approve) {
    const remarks = approve ? null : window.prompt('Reason for rejecting (the customer sees it):');
    if (!approve && !remarks) return;
    try {
        await apiFetch(`/api/accounts/${accountNumber}/review`, {
            method: 'PATCH',
            body: JSON.stringify({ approve, remarks })
        }, 'Saving decision...');
        toast(`Account ${accountNumber} ${approve ? 'approved' : 'rejected'}`);
        loadAccounts();
    } catch (err) {
        toast(err.message, 'error');
    }
}

async function setAccountStatus(accountNumber, status) {
    try {
        await apiFetch(`/api/accounts/${accountNumber}/status`, {
            method: 'PATCH',
            body: JSON.stringify({ status })
        }, 'Updating account status...');
        toast(`Account ${accountNumber} marked ${status}`);
        loadAccounts();
    } catch (err) {
        toast(err.message, 'error');
    }
}
