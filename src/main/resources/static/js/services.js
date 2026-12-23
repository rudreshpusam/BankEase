if (initProtectedPage('services')) {
    attachAccountSuggestions(['chq-acc', 'lkr-acc', 'fx-acc']);
    loadFxRates();
    if (canUseModule('MANAGE_ACCOUNTS')) {
        loadChequeBooks();
        loadLockers();
        loadNominees();
    }
    if (canUseModule('PROCESS_TRANSACTIONS')) loadForexWallets();
    if (canUseModule('MANAGE_SUPPORT')) loadTickets();
}

async function loadFxRates() {
    try {
        const rates = await apiFetch('/api/forex/rates', {}, 'Loading FX rates...');
        if (rates) {
            document.getElementById('fx-rates-line').textContent =
                Object.entries(rates).map(([k, v]) => `1 ${k} = ₹${v}`).join(' | ');
        }
    } catch (_) {}
}

async function loadChequeBooks() {
    try {
        const data = await apiFetch('/api/cheques/books?page=0&size=8', {}, 'Loading cheque books...');
        if (!data) return;
        const rows = (data.content || []).map(b => `
            <tr>
                <td><code>${b.bookNumber}</code></td>
                <td>${b.accountNumber}</td>
                <td>${b.startLeafNumber} – ${b.endLeafNumber} (${b.totalLeaves} leaves)</td>
                <td><button class="btn btn-ghost btn-sm" onclick="viewLeaves(${b.id})">View Leaves</button></td>
            </tr>
        `).join('');
        document.getElementById('cheques-table').innerHTML = rows ? `
            <table><thead><tr><th>Book #</th><th>Account</th><th>Leaves Range</th><th>Action</th></tr></thead><tbody>${rows}</tbody></table>` : '<p class="muted">No cheque books issued.</p>';
    } catch (err) { toast(err.message, 'error'); }
}

async function viewLeaves(bookId) {
    try {
        const leaves = await apiFetch(`/api/cheques/books/${bookId}/leaves`, {}, 'Loading cheque leaves...');
        const rows = (leaves || []).map(l => `
            <tr>
                <td><code>${l.chequeNumber}</code></td>
                <td>${l.payeeName || '-'}</td>
                <td>${l.amount ? formatCurrency(l.amount) : '-'}</td>
                <td><span class="badge ${l.status === 'UNUSED' ? 'active' : 'closed'}">${l.status}</span></td>
                <td>${l.status === 'UNUSED' ? `<button class="btn btn-danger btn-sm" onclick="stopCheque('${l.chequeNumber}', ${bookId})">Stop Payment</button>` : '-'}</td>
            </tr>
        `).join('');
        document.getElementById('cheque-leaves-box').innerHTML = rows ? `
            <table><thead><tr><th>Cheque #</th><th>Payee</th><th>Amount</th><th>Status</th><th>Action</th></tr></thead><tbody>${rows}</tbody></table>` : '';
    } catch (err) { toast(err.message, 'error'); }
}

async function stopCheque(num, bookId) {
    try {
        await apiFetch(`/api/cheques/${num}/stop`, { method: 'POST' }, 'Stopping cheque...');
        toast(`Cheque ${num} stopped!`);
        viewLeaves(bookId);
    } catch (err) { toast(err.message, 'error'); }
}

async function loadLockers() {
    try {
        const data = await apiFetch('/api/lockers?page=0&size=8', {}, 'Loading lockers...');
        if (!data) return;
        const rows = (data.content || []).map(l => `
            <tr>
                <td><code>${l.lockerNumber}</code></td>
                <td>${l.customerName} (${l.linkedAccountNumber})</td>
                <td>${l.size} (${formatCurrency(l.annualRent)}/yr)</td>
                <td><span class="badge ${l.status === 'OCCUPIED' ? 'active' : l.status === 'SURRENDER_PENDING' ? 'pending' : 'closed'}">${l.status.replace('_', ' ')}</span></td>
                <td>${l.status === 'SURRENDERED' ? '-' : `
                    <button class="btn btn-ghost btn-sm" onclick="logLockerVisit('${l.lockerNumber}')">Log Visit</button>
                    ${l.status === 'OCCUPIED' ? `
                    <button class="btn btn-danger btn-sm" onclick="surrenderLocker('${l.lockerNumber}')">Surrender</button>
                    ` : hasPermission('MANAGE_ACCOUNTS') ? `
                    <button class="btn btn-ghost btn-sm" onclick="reviewSurrender('${l.lockerNumber}', true)">Approve</button>
                    <button class="btn btn-warning btn-sm" onclick="reviewSurrender('${l.lockerNumber}', false)">Reject</button>
                    ` : ''}`}</td>
            </tr>
        `).join('');
        document.getElementById('lockers-table').innerHTML = rows ? `
            <table><thead><tr><th>Locker #</th><th>Holder / Account</th><th>Size / Rent</th><th>Status</th><th>Actions</th></tr></thead><tbody>${rows}</tbody></table>` : '<p class="muted">No lockers allocated.</p>';
    } catch (err) { toast(err.message, 'error'); }
}

async function loadForexWallets() {
    try {
        const data = await apiFetch('/api/forex/wallets?page=0&size=8', {}, 'Loading forex wallets...');
        if (!data) return;
        const rows = (data.content || []).map(w => `
            <tr>
                <td><code>${w.walletNumber}</code></td>
                <td>${w.currency}</td>
                <td><strong>${w.balance} ${w.currency}</strong></td>
                <td>${w.linkedInrAccountNumber}</td>
            </tr>
        `).join('');
        document.getElementById('forex-table').innerHTML = rows ? `
            <table><thead><tr><th>Wallet #</th><th>Currency</th><th>Balance</th><th>Linked INR Account</th></tr></thead><tbody>${rows}</tbody></table>` : '<p class="muted">No forex wallets yet.</p>';
    } catch (err) { toast(err.message, 'error'); }
}

async function loadNominees() {
    try {
        const data = await apiFetch('/api/nominees?page=0&size=8', {}, 'Loading nominees...');
        if (!data) return;
        const rows = (data.content || []).map(n => `
            <tr>
                <td>${n.assetType} (${n.assetReference})</td>
                <td><strong>${n.nomineeName}</strong> (${n.relationship})</td>
                <td>${n.sharePercentage}%</td>
                <td><button class="btn btn-danger btn-sm" onclick="deleteNominee(${n.id})">Remove</button></td>
            </tr>
        `).join('');
        document.getElementById('nominees-table').innerHTML = rows ? `
            <table><thead><tr><th>Asset</th><th>Nominee</th><th>Share</th><th>Action</th></tr></thead><tbody>${rows}</tbody></table>` : '<p class="muted">No nominees registered.</p>';
    } catch (err) { toast(err.message, 'error'); }
}

async function loadTickets() {
    try {
        const data = await apiFetch('/api/support/tickets?page=0&size=8', {}, 'Loading support tickets...');
        if (!data) return;
        const canResolve = hasPermission('MANAGE_SUPPORT');
        const rows = (data.content || []).map(t => `
            <tr>
                <td><code>${t.ticketNumber}</code></td>
                <td>${t.category}</td>
                <td><strong>${t.subject}</strong><br><small class="muted">${t.description}</small></td>
                <td>${t.disputedAmount ? formatCurrency(t.disputedAmount) : '-'}</td>
                <td><span class="badge ${t.status === 'RESOLVED' ? 'active' : 'pending'}">${t.status}</span></td>
                <td>${(t.status === 'OPEN' || t.status === 'IN_PROGRESS') && canResolve ? `
                    <button class="btn btn-success btn-sm" onclick="resolveTicket('${t.ticketNumber}', 'RESOLVED', ${t.disputedAmount || 0})">Resolve</button>
                    <button class="btn btn-danger btn-sm" onclick="resolveTicket('${t.ticketNumber}', 'REJECTED', 0)">Reject</button>
                ` : (t.resolutionNotes || '-')}</td>
            </tr>
        `).join('');
        document.getElementById('tickets-table').innerHTML = rows ? `
            <table><thead><tr><th>Ticket #</th><th>Category</th><th>Details</th><th>Amount</th><th>Status</th><th>Action / Notes</th></tr></thead><tbody>${rows}</tbody></table>` : '<p class="muted">No support tickets.</p>';
    } catch (err) { toast(err.message, 'error'); }
}

document.getElementById('cheque-book-form').addEventListener('submit', async (e) => {
    e.preventDefault();
    try {
        await apiFetch('/api/cheques/books', {
            method: 'POST',
            body: JSON.stringify({
                accountNumber: document.getElementById('chq-acc').value.trim(),
                totalLeaves: Number(document.getElementById('chq-leaves').value)
            })
        }, 'Issuing cheque book...');
        toast('Cheque book issued!');
        loadChequeBooks();
    } catch (err) { toast(err.message, 'error'); }
});

document.getElementById('cheque-clear-form').addEventListener('submit', async (e) => {
    e.preventDefault();
    try {
        await apiFetch('/api/cheques/clear', {
            method: 'POST',
            body: JSON.stringify({
                chequeNumber: document.getElementById('chqc-num').value.trim(),
                payeeName: document.getElementById('chqc-payee').value.trim(),
                amount: Number(document.getElementById('chqc-amt').value)
            })
        }, 'Clearing cheque...');
        toast('Cheque cleared!');
        e.target.reset();
    } catch (err) { toast(err.message, 'error'); }
});

document.getElementById('locker-form').addEventListener('submit', async (e) => {
    e.preventDefault();
    try {
        await apiFetch('/api/lockers/allocate', {
            method: 'POST',
            body: JSON.stringify({
                linkedAccountNumber: document.getElementById('lkr-acc').value.trim(),
                size: document.getElementById('lkr-size').value
            })
        }, 'Allocating locker...');
        toast('Locker allocated!');
        loadLockers();
    } catch (err) { toast(err.message, 'error'); }
});

async function logLockerVisit(num) {
    try {
        await apiFetch(`/api/lockers/${num}/access`, { method: 'POST', body: JSON.stringify({ remarks: 'Vault visit' }) }, 'Logging visit...');
        toast(`Access logged for ${num}`);
    } catch (err) { toast(err.message, 'error'); }
}

async function surrenderLocker(num) {
    try {
        const res = await apiFetch(`/api/lockers/${num}/surrender`, { method: 'POST' }, 'Surrendering locker...');
        toast(res.status === 'SURRENDERED' ? `Locker ${num} surrendered` : 'Request sent. A bank employee will check it.');
        loadLockers();
    } catch (err) { toast(err.message, 'error'); }
}

async function reviewSurrender(num, approve) {
    const remarks = approve ? null : window.prompt('Reason for rejecting (the customer sees it):');
    if (!approve && !remarks) return;
    try {
        await apiFetch(`/api/lockers/${num}/surrender/review`, { method: 'PATCH', body: JSON.stringify({ approve, remarks }) }, 'Saving decision...');
        toast(approve ? `Locker ${num} surrendered` : 'Request rejected');
        loadLockers();
    } catch (err) { toast(err.message, 'error'); }
}

async function fxAction(op) {
    try {
        await apiFetch(`/api/forex/${op}`, {
            method: 'POST',
            body: JSON.stringify({
                linkedInrAccountNumber: document.getElementById('fx-acc').value.trim(),
                currency: document.getElementById('fx-curr').value,
                amount: Number(document.getElementById('fx-amt').value)
            })
        }, `Processing FX ${op}...`);
        toast(`Forex ${op} completed!`);
        loadForexWallets();
    } catch (err) { toast(err.message, 'error'); }
}

document.getElementById('nominee-form').addEventListener('submit', async (e) => {
    e.preventDefault();
    try {
        await apiFetch('/api/nominees', {
            method: 'POST',
            body: JSON.stringify({
                assetType: document.getElementById('nom-type').value,
                assetReference: document.getElementById('nom-ref').value.trim(),
                nomineeName: document.getElementById('nom-name').value.trim(),
                relationship: document.getElementById('nom-rel').value.trim(),
                sharePercentage: Number(document.getElementById('nom-share').value)
            })
        }, 'Saving nominee...');
        toast('Nominee saved!');
        e.target.reset();
        loadNominees();
    } catch (err) { toast(err.message, 'error'); }
});

async function deleteNominee(id) {
    try {
        await apiFetch(`/api/nominees/${id}`, { method: 'DELETE' }, 'Removing nominee...');
        toast('Nominee removed');
        loadNominees();
    } catch (err) { toast(err.message, 'error'); }
}

document.getElementById('ticket-form').addEventListener('submit', async (e) => {
    e.preventDefault();
    try {
        const amtVal = document.getElementById('tkt-amt').value;
        await apiFetch('/api/support/tickets', {
            method: 'POST',
            body: JSON.stringify({
                category: document.getElementById('tkt-cat').value,
                referenceNumber: document.getElementById('tkt-ref').value.trim() || null,
                disputedAmount: amtVal ? Number(amtVal) : null,
                subject: document.getElementById('tkt-subj').value.trim(),
                description: document.getElementById('tkt-desc').value.trim()
            })
        }, 'Submitting support ticket...');
        toast('Support ticket created!');
        e.target.reset();
        loadTickets();
    } catch (err) { toast(err.message, 'error'); }
});

async function resolveTicket(ticketNumber, status, defaultRefund) {
    const refund = status === 'RESOLVED' ? prompt('Refund amount (0 for no refund):', String(defaultRefund)) : '0';
    try {
        await apiFetch(`/api/support/tickets/${ticketNumber}/resolve`, {
            method: 'PATCH',
            body: JSON.stringify({
                status,
                resolutionNotes: status === 'RESOLVED' ? 'Resolved by staff' : 'Rejected after review',
                refundAmount: Number(refund || 0)
            })
        }, 'Updating ticket...');
        toast(`Ticket ${ticketNumber} ${status}`);
        loadTickets();
    } catch (err) { toast(err.message, 'error'); }
}
