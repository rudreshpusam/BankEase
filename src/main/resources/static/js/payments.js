if (initProtectedPage('payments', 'PROCESS_TRANSACTIONS')) {
    attachAccountSuggestions(['upi-acc', 'upip-from', 'ext-from', 'bill-acc', 'si-from', 'si-to']);
    loadUpi();
    loadExternal();
    loadStandings();
    loadBills();
}

async function loadUpi() {
    try {
        const data = await apiFetch('/api/upi?page=0&size=10', {}, 'Loading UPI IDs...');
        if (!data) return;
        const rows = (data.content || []).map(u => `
            <tr>
                <td><strong>${u.vpa}</strong></td>
                <td>${u.accountNumber}</td>
                <td><code>${u.qrPayload}</code></td>
                <td><span class="badge ${u.active ? 'active' : 'closed'}">${u.active ? 'ACTIVE' : 'INACTIVE'}</span></td>
                <td><button class="btn btn-ghost btn-sm" onclick="showUpiQr('${u.vpa}', '${u.qrPayload}')">Show QR</button></td>
            </tr>
        `).join('');
        document.getElementById('upi-table').innerHTML = rows ? `
            <table><thead><tr><th>VPA</th><th>Linked Account</th><th>QR Payment URI</th><th>Status</th><th>QR</th></tr></thead><tbody>${rows}</tbody></table>` : '<p class="muted">No UPI IDs found.</p>';

        if ((data.content || []).length > 0) {
            showUpiQr(data.content[0].vpa, data.content[0].qrPayload);
        }
    } catch (err) { toast(err.message, 'error'); }
}

function showUpiQr(vpa, payload) {
    const container = document.getElementById('upi-qr-preview');
    if (!container) return;
    container.innerHTML = `<div id="qr-canvas-box" style="background:#fff;padding:6px;border-radius:8px;"></div><div><strong>${vpa}</strong><br><small class="muted">Scan to Pay</small></div>`;
    if (typeof QRCode !== 'undefined') {
        new QRCode(document.getElementById('qr-canvas-box'), { text: payload, width: 88, height: 88 });
    } else {
        document.getElementById('qr-canvas-box').innerHTML = `<span style="color:#111;font-size:11px;">QR: ${vpa}</span>`;
    }
}

async function loadExternal() {
    try {
        const data = await apiFetch('/api/external-transfers?page=0&size=10', {}, 'Loading external transfers...');
        if (!data) return;
        const canSettle = hasPermission('PROCESS_TRANSACTIONS');
        const rows = (data.content || []).map(e => `
            <tr>
                <td><code>${e.referenceNumber}</code></td>
                <td>${e.rail} (${e.currency})</td>
                <td>${e.beneficiaryName}<br><small class="muted">${e.destinationBankName} / ${e.routingCode}</small></td>
                <td><strong>${formatCurrency(e.amount)}</strong> (fee ${formatCurrency(e.fee)})</td>
                <td><span class="badge ${e.clearingStatus.toLowerCase()}">${e.clearingStatus}</span></td>
                <td>${e.clearingStatus === 'INITIATED' && canSettle ? `<button class="btn btn-success btn-sm" onclick="settleExternal('${e.referenceNumber}')">Settle</button>` : '-'}</td>
            </tr>
        `).join('');
        document.getElementById('ext-table').innerHTML = rows ? `
            <table><thead><tr><th>Reference</th><th>Rail</th><th>Beneficiary / Bank</th><th>Amount</th><th>Status</th><th>Action</th></tr></thead><tbody>${rows}</tbody></table>` : '<p class="muted">No external transfers found.</p>';
    } catch (err) { toast(err.message, 'error'); }
}

async function loadStandings() {
    try {
        const data = await apiFetch('/api/standing-instructions?page=0&size=10', {}, 'Loading standing instructions...');
        if (!data) return;
        const rows = (data.content || []).map(s => `
            <tr>
                <td><code>${s.instructionNumber}</code></td>
                <td>${s.sourceAccountNumber} → ${s.targetAccountNumber}</td>
                <td><strong>${formatCurrency(s.amount)}</strong> (${s.frequency})</td>
                <td>${s.nextRunDate} (Runs: ${s.executionsCount})</td>
                <td><span class="badge ${s.active ? 'active' : 'paused'}">${s.active ? 'ACTIVE' : 'PAUSED'}</span></td>
                <td><button class="btn btn-ghost btn-sm" onclick="toggleStanding(${s.id})">${s.active ? 'Pause' : 'Resume'}</button></td>
            </tr>
        `).join('');
        document.getElementById('si-table').innerHTML = rows ? `
            <table><thead><tr><th>ID</th><th>Route</th><th>Amount / Freq</th><th>Next Run</th><th>Status</th><th>Action</th></tr></thead><tbody>${rows}</tbody></table>` : '<p class="muted">No standing instructions.</p>';
    } catch (err) { toast(err.message, 'error'); }
}

async function loadBills() {
    try {
        const data = await apiFetch('/api/bills?page=0&size=10', {}, 'Loading bills...');
        if (!data) return;
        const rows = (data.content || []).map(b => `
            <tr>
                <td><code>${b.receiptNumber}</code></td>
                <td>${b.category} — ${b.billerName}</td>
                <td>${b.consumerNumber}</td>
                <td><strong>${formatCurrency(b.amount)}</strong></td>
                <td>${new Date(b.paidAt).toLocaleString()}</td>
            </tr>
        `).join('');
        document.getElementById('bill-table').innerHTML = rows ? `
            <table><thead><tr><th>Receipt</th><th>Biller</th><th>Consumer #</th><th>Amount</th><th>Paid At</th></tr></thead><tbody>${rows}</tbody></table>` : '<p class="muted">No bill payments yet.</p>';
    } catch (err) { toast(err.message, 'error'); }
}

document.getElementById('upi-register-form').addEventListener('submit', async (e) => {
    e.preventDefault();
    try {
        await apiFetch('/api/upi/register', {
            method: 'POST',
            body: JSON.stringify({
                accountNumber: document.getElementById('upi-acc').value.trim(),
                handle: document.getElementById('upi-handle').value.trim()
            })
        }, 'Registering VPA...');
        toast('UPI ID registered!');
        e.target.reset();
        loadUpi();
    } catch (err) { toast(err.message, 'error'); }
});

document.getElementById('upi-pay-form').addEventListener('submit', async (e) => {
    e.preventDefault();
    try {
        await apiFetch('/api/upi/pay', {
            method: 'POST',
            body: JSON.stringify({
                fromAccountNumber: document.getElementById('upip-from').value.trim(),
                toVpa: document.getElementById('upip-to').value.trim(),
                amount: Number(document.getElementById('upip-amt').value)
            })
        }, 'Paying via UPI...');
        toast('UPI payment successful!');
        e.target.reset();
    } catch (err) { toast(err.message, 'error'); }
});

document.getElementById('ext-form').addEventListener('submit', async (e) => {
    e.preventDefault();
    try {
        await apiFetch('/api/external-transfers', {
            method: 'POST',
            body: JSON.stringify({
                sourceAccountNumber: document.getElementById('ext-from').value.trim(),
                rail: document.getElementById('ext-rail').value,
                beneficiaryName: document.getElementById('ext-ben').value.trim(),
                destinationAccountNumber: document.getElementById('ext-dest').value.trim(),
                destinationBankName: document.getElementById('ext-bank').value.trim(),
                routingCode: document.getElementById('ext-code').value.trim(),
                amount: Number(document.getElementById('ext-amt').value)
            })
        }, 'Initiating transfer...');
        toast('External transfer initiated!');
        e.target.reset();
        loadExternal();
    } catch (err) { toast(err.message, 'error'); }
});

document.getElementById('bill-form').addEventListener('submit', async (e) => {
    e.preventDefault();
    try {
        await apiFetch('/api/bills/pay', {
            method: 'POST',
            body: JSON.stringify({
                accountNumber: document.getElementById('bill-acc').value.trim(),
                category: document.getElementById('bill-cat').value,
                billerName: document.getElementById('bill-name').value.trim(),
                consumerNumber: document.getElementById('bill-cons').value.trim(),
                amount: Number(document.getElementById('bill-amt').value)
            })
        }, 'Paying bill...');
        toast('Bill payment completed!');
        e.target.reset();
        loadBills();
    } catch (err) { toast(err.message, 'error'); }
});

document.getElementById('si-form').addEventListener('submit', async (e) => {
    e.preventDefault();
    try {
        await apiFetch('/api/standing-instructions', {
            method: 'POST',
            body: JSON.stringify({
                sourceAccountNumber: document.getElementById('si-from').value.trim(),
                targetAccountNumber: document.getElementById('si-to').value.trim(),
                amount: Number(document.getElementById('si-amt').value),
                frequency: document.getElementById('si-freq').value,
                description: document.getElementById('si-desc').value.trim()
            })
        }, 'Creating standing instruction...');
        toast('Standing instruction scheduled!');
        e.target.reset();
        loadStandings();
    } catch (err) { toast(err.message, 'error'); }
});

async function settleExternal(ref) {
    try {
        await apiFetch(`/api/external-transfers/${ref}/settle`, { method: 'PATCH' }, 'Settling transfer...');
        toast(`${ref} settled!`);
        loadExternal();
    } catch (err) { toast(err.message, 'error'); }
}

async function toggleStanding(id) {
    try {
        await apiFetch(`/api/standing-instructions/${id}/toggle`, { method: 'PATCH' }, 'Updating instruction...');
        toast('Standing instruction updated');
        loadStandings();
    } catch (err) { toast(err.message, 'error'); }
}
