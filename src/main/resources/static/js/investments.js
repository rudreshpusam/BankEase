let fdPage = 0, fdTotalPages = 1;
let rdPage = 0, rdTotalPages = 1;
let sipPage = 0, sipTotalPages = 1;
let swpPage = 0, swpTotalPages = 1;

if (initProtectedPage('investments', 'MANAGE_INVESTMENTS')) {
    attachAccountSuggestions(['fd-account', 'rd-account', 'sip-account', 'swp-account']);
    loadFds();
    loadRds();
    loadSips();
    loadSwps();
}

function downloadTaxCert() {
    const cid = state.user.customerId || prompt('Enter Customer ID for Tax Certificate:', '1');
    if (!cid) return;
    downloadProtectedFile(`/api/statements/tax-certificate/${cid}/pdf`, `tax-certificate-${cid}.pdf`);
}

async function loadFds() {
    try {
        const data = await apiFetch(`/api/fds?page=${fdPage}&size=5`, {}, 'Loading FDs...');
        if (!data) return;
        fdTotalPages = Math.max(1, data.totalPages || 1);
        document.getElementById('fd-page-info').textContent = `Page ${data.page + 1} of ${fdTotalPages}`;

        const rows = (data.content || []).map(fd => `
            <tr>
                <td><code>${fd.fdNumber}</code></td>
                <td>${fd.customerName} (${fd.linkedAccountNumber})</td>
                <td>${formatCurrency(fd.principalAmount)}</td>
                <td>${fd.interestRate}% (${fd.tenureMonths}m)</td>
                <td><strong>${formatCurrency(fd.maturityAmount)}</strong></td>
                <td>${fd.maturityDate}</td>
                <td><span class="badge ${fd.status.toLowerCase()}">${fd.status}</span></td>
                <td>${fd.status === 'ACTIVE' ? `<button class="btn btn-warning btn-sm" onclick="withdrawFd('${fd.fdNumber}')">Withdraw</button>` : '-'}</td>
            </tr>
        `).join('');

        document.getElementById('fd-table').innerHTML = rows ? `
            <table>
                <thead><tr><th>FD #</th><th>Customer / Account</th><th>Principal</th><th>Rate / Tenure</th><th>Maturity Value</th><th>Maturity Date</th><th>Status</th><th>Action</th></tr></thead>
                <tbody>${rows}</tbody>
            </table>` : '<p class="muted">No Fixed Deposits found.</p>';
    } catch (err) {
        toast(err.message, 'error');
    }
}

async function loadSips() {
    try {
        const data = await apiFetch(`/api/sips?page=${sipPage}&size=5`, {}, 'Loading SIPs...');
        if (!data) return;
        sipTotalPages = Math.max(1, data.totalPages || 1);
        document.getElementById('sip-page-info').textContent = `Page ${data.page + 1} of ${sipTotalPages}`;

        const rows = (data.content || []).map(s => {
            let actions = '';
            if (s.status === 'ACTIVE') {
                actions += `<button class="btn btn-success btn-sm" onclick="executeSip('${s.sipNumber}')">Pay Installment</button> `;
                actions += `<button class="btn btn-ghost btn-sm" onclick="setSipStatus('${s.sipNumber}', 'PAUSED')">Pause</button>`;
            } else if (s.status === 'PAUSED') {
                actions += `<button class="btn btn-primary btn-sm" onclick="setSipStatus('${s.sipNumber}', 'ACTIVE')">Resume</button>`;
            }
            return `
                <tr>
                    <td><code>${s.sipNumber}</code></td>
                    <td><strong>${s.fundName}</strong><br><small class="muted">${s.linkedAccountNumber}</small></td>
                    <td>${formatCurrency(s.monthlyAmount)}</td>
                    <td>${s.installmentsPaid} / ${s.totalInstallments}</td>
                    <td>${formatCurrency(s.totalInvested)}</td>
                    <td><strong>${formatCurrency(s.estimatedValue)}</strong></td>
                    <td><span class="badge ${s.status.toLowerCase()}">${s.status}</span></td>
                    <td>${actions || '-'}</td>
                </tr>
            `;
        }).join('');

        document.getElementById('sip-table').innerHTML = rows ? `
            <table>
                <thead><tr><th>SIP #</th><th>Fund / Account</th><th>Monthly</th><th>Installments</th><th>Invested</th><th>Est. Value</th><th>Status</th><th>Actions</th></tr></thead>
                <tbody>${rows}</tbody>
            </table>` : '<p class="muted">No SIP plans found.</p>';
    } catch (err) {
        toast(err.message, 'error');
    }
}

async function loadSwps() {
    try {
        const data = await apiFetch(`/api/swps?page=${swpPage}&size=5`, {}, 'Loading SWPs...');
        if (!data) return;
        swpTotalPages = Math.max(1, data.totalPages || 1);
        document.getElementById('swp-page-info').textContent = `Page ${data.page + 1} of ${swpTotalPages}`;

        const rows = (data.content || []).map(w => {
            let actions = '';
            if (w.status === 'ACTIVE') {
                actions += `<button class="btn btn-warning btn-sm" onclick="executeSwp('${w.swpNumber}')">Execute Payout</button> `;
                actions += `<button class="btn btn-ghost btn-sm" onclick="setSwpStatus('${w.swpNumber}', 'PAUSED')">Pause</button>`;
            } else if (w.status === 'PAUSED') {
                actions += `<button class="btn btn-primary btn-sm" onclick="setSwpStatus('${w.swpNumber}', 'ACTIVE')">Resume</button>`;
            }
            return `
                <tr>
                    <td><code>${w.swpNumber}</code></td>
                    <td><strong>${w.fundName}</strong><br><small class="muted">${w.linkedAccountNumber}</small></td>
                    <td>${formatCurrency(w.initialCorpus)}</td>
                    <td><strong>${formatCurrency(w.remainingCorpus)}</strong></td>
                    <td>${formatCurrency(w.withdrawalAmount)} (${w.frequency})</td>
                    <td>${w.payoutsCompleted}</td>
                    <td><span class="badge ${w.status.toLowerCase()}">${w.status}</span></td>
                    <td>${actions || '-'}</td>
                </tr>
            `;
        }).join('');

        document.getElementById('swp-table').innerHTML = rows ? `
            <table>
                <thead><tr><th>SWP #</th><th>Fund / Account</th><th>Initial Corpus</th><th>Remaining Corpus</th><th>Payout</th><th>Payouts Done</th><th>Status</th><th>Actions</th></tr></thead>
                <tbody>${rows}</tbody>
            </table>` : '<p class="muted">No SWP plans found.</p>';
    } catch (err) {
        toast(err.message, 'error');
    }
}

function changeFdPage(d) { const n = fdPage + d; if (n >= 0 && n < fdTotalPages) { fdPage = n; loadFds(); } }
function changeRdPage(d) { const n = rdPage + d; if (n >= 0 && n < rdTotalPages) { rdPage = n; loadRds(); } }
function changeSipPage(d) { const n = sipPage + d; if (n >= 0 && n < sipTotalPages) { sipPage = n; loadSips(); } }
function changeSwpPage(d) { const n = swpPage + d; if (n >= 0 && n < swpTotalPages) { swpPage = n; loadSwps(); } }

async function loadRds() {
    try {
        const data = await apiFetch(`/api/rds?page=${rdPage}&size=5`, {}, 'Loading RDs...');
        if (!data) return;
        rdTotalPages = Math.max(1, data.totalPages || 1);
        document.getElementById('rd-page-info').textContent = `Page ${data.page + 1} of ${rdTotalPages}`;

        const rows = (data.content || []).map(r => `
            <tr>
                <td><code>${r.rdNumber}</code></td>
                <td>${r.customerName} (${r.linkedAccountNumber})</td>
                <td>${formatCurrency(r.monthlyInstallment)}</td>
                <td>${r.installmentsPaid} / ${r.tenureMonths}</td>
                <td>${formatCurrency(r.totalDeposited)}</td>
                <td><strong>${formatCurrency(r.maturityAmount)}</strong></td>
                <td><span class="badge ${r.status.toLowerCase()}">${r.status}</span></td>
                <td>${r.status === 'ACTIVE' ? `
                    <button class="btn btn-primary btn-sm" onclick="payRd('${r.rdNumber}')">Pay Installment</button>
                    <button class="btn btn-warning btn-sm" onclick="withdrawRd('${r.rdNumber}')">Withdraw</button>
                ` : '-'}</td>
            </tr>
        `).join('');

        document.getElementById('rd-table').innerHTML = rows ? `
            <table>
                <thead><tr><th>RD #</th><th>Customer / Account</th><th>Monthly</th><th>Paid / Tenure</th><th>Deposited</th><th>Maturity</th><th>Status</th><th>Actions</th></tr></thead>
                <tbody>${rows}</tbody>
            </table>` : '<p class="muted">No Recurring Deposits found.</p>';
    } catch (err) { toast(err.message, 'error'); }
}

document.getElementById('rd-form').addEventListener('submit', async (e) => {
    e.preventDefault();
    try {
        await apiFetch('/api/rds', {
            method: 'POST',
            body: JSON.stringify({
                linkedAccountNumber: document.getElementById('rd-account').value.trim(),
                monthlyInstallment: Number(document.getElementById('rd-amount').value),
                tenureMonths: Number(document.getElementById('rd-tenure').value)
            })
        }, 'Opening Recurring Deposit...');
        toast('Recurring Deposit opened!');
        e.target.reset();
        loadRds();
    } catch (err) { toast(err.message, 'error'); }
});

async function payRd(rdNumber) {
    try {
        await apiFetch(`/api/rds/${rdNumber}/installment`, { method: 'POST' }, 'Paying RD installment...');
        toast(`RD installment paid for ${rdNumber}!`);
        loadRds();
    } catch (err) { toast(err.message, 'error'); }
}

async function withdrawRd(rdNumber) {
    try {
        await apiFetch(`/api/rds/${rdNumber}/withdraw`, { method: 'POST' }, 'Withdrawing RD...');
        toast(`RD ${rdNumber} withdrawn!`);
        loadRds();
    } catch (err) { toast(err.message, 'error'); }
}

document.getElementById('fd-form').addEventListener('submit', async (e) => {
    e.preventDefault();
    try {
        await apiFetch('/api/fds', {
            method: 'POST',
            body: JSON.stringify({
                linkedAccountNumber: document.getElementById('fd-account').value.trim(),
                principalAmount: Number(document.getElementById('fd-amount').value),
                tenureMonths: Number(document.getElementById('fd-tenure').value)
            })
        }, 'Booking Fixed Deposit...');
        toast('Fixed Deposit booked!');
        e.target.reset();
        loadFds();
    } catch (err) { toast(err.message, 'error'); }
});

document.getElementById('sip-form').addEventListener('submit', async (e) => {
    e.preventDefault();
    try {
        await apiFetch('/api/sips', {
            method: 'POST',
            body: JSON.stringify({
                linkedAccountNumber: document.getElementById('sip-account').value.trim(),
                fundName: document.getElementById('sip-fund').value.trim(),
                monthlyAmount: Number(document.getElementById('sip-amount').value),
                totalInstallments: Number(document.getElementById('sip-installments').value)
            })
        }, 'Starting SIP plan...');
        toast('SIP started and 1st installment invested!');
        e.target.reset();
        loadSips();
    } catch (err) { toast(err.message, 'error'); }
});

document.getElementById('swp-form').addEventListener('submit', async (e) => {
    e.preventDefault();
    try {
        await apiFetch('/api/swps', {
            method: 'POST',
            body: JSON.stringify({
                linkedAccountNumber: document.getElementById('swp-account').value.trim(),
                fundName: document.getElementById('swp-fund').value.trim(),
                initialCorpus: Number(document.getElementById('swp-corpus').value),
                withdrawalAmount: Number(document.getElementById('swp-withdraw').value),
                frequency: document.getElementById('swp-freq').value
            })
        }, 'Starting SWP plan...');
        toast('SWP plan created!');
        e.target.reset();
        loadSwps();
    } catch (err) { toast(err.message, 'error'); }
});

async function withdrawFd(fdNumber) {
    try {
        await apiFetch(`/api/fds/${fdNumber}/withdraw`, { method: 'POST' }, 'Withdrawing FD...');
        toast(`FD ${fdNumber} withdrawn to linked account!`);
        loadFds();
    } catch (err) { toast(err.message, 'error'); }
}

async function executeSip(sipNumber) {
    try {
        await apiFetch(`/api/sips/${sipNumber}/installment`, { method: 'POST' }, 'Processing SIP installment...');
        toast(`Installment paid for ${sipNumber}!`);
        loadSips();
    } catch (err) { toast(err.message, 'error'); }
}

async function setSipStatus(sipNumber, status) {
    try {
        await apiFetch(`/api/sips/${sipNumber}/status`, { method: 'PATCH', body: JSON.stringify({ status }) }, 'Updating SIP...');
        toast(`SIP ${sipNumber} marked ${status}`);
        loadSips();
    } catch (err) { toast(err.message, 'error'); }
}

async function executeSwp(swpNumber) {
    try {
        await apiFetch(`/api/swps/${swpNumber}/payout`, { method: 'POST' }, 'Processing SWP payout...');
        toast(`SWP payout credited for ${swpNumber}!`);
        loadSwps();
    } catch (err) { toast(err.message, 'error'); }
}

async function setSwpStatus(swpNumber, status) {
    try {
        await apiFetch(`/api/swps/${swpNumber}/status`, { method: 'PATCH', body: JSON.stringify({ status }) }, 'Updating SWP...');
        toast(`SWP ${swpNumber} marked ${status}`);
        loadSwps();
    } catch (err) { toast(err.message, 'error'); }
}
