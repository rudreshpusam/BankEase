let cardPage = 0, cardTotalPages = 1;
let ccPage = 0, ccTotalPages = 1;
let benPage = 0, benTotalPages = 1;

if (initProtectedPage('cards')) {
    attachAccountSuggestions(['card-account', 'cc-account', 'ben-account']);
    if (isStaff()) {
        document.getElementById('ben-cust-wrap').classList.remove('hidden');
    }
    if (canUseModule('MANAGE_CARDS')) {
        loadCards();
        loadCreditCards();
    }
    if (canUseModule('PROCESS_TRANSACTIONS')) loadBeneficiaries();
}

async function loadCards() {
    try {
        const data = await apiFetch(`/api/cards?page=${cardPage}&size=5`, {}, 'Loading cards...');
        if (!data) return;
        cardTotalPages = Math.max(1, data.totalPages || 1);
        document.getElementById('card-page-info').textContent = `Page ${data.page + 1} of ${cardTotalPages}`;

        const rows = (data.content || []).map(c => `
            <tr>
                <td><code>${c.maskedCardNumber}</code></td>
                <td>${c.cardHolderName}</td>
                <td>${c.linkedAccountNumber}</td>
                <td>${c.expiryDate}</td>
                <td><strong>${formatCurrency(c.dailyLimit)}</strong></td>
                <td><span class="badge ${c.status.toLowerCase()}">${c.status}</span></td>
                <td>
                    <button class="btn btn-warning btn-sm" onclick="toggleCard(${c.id}, '${c.status === 'ACTIVE' ? 'BLOCKED' : 'ACTIVE'}')">
                        ${c.status === 'ACTIVE' ? 'Block' : 'Unblock'}
                    </button>
                    <button class="btn btn-ghost btn-sm" onclick="changeCardLimit(${c.id})">Set Limit</button>
                </td>
            </tr>
        `).join('');

        document.getElementById('cards-table').innerHTML = rows ? `
            <table>
                <thead><tr><th>Card Number</th><th>Holder</th><th>Account</th><th>Expiry</th><th>Daily Limit</th><th>Status</th><th>Actions</th></tr></thead>
                <tbody>${rows}</tbody>
            </table>` : '<p class="muted">No debit cards found.</p>';
    } catch (err) { toast(err.message, 'error'); }
}

async function loadBeneficiaries() {
    try {
        const data = await apiFetch(`/api/beneficiaries?page=${benPage}&size=5`, {}, 'Loading beneficiaries...');
        if (!data) return;
        benTotalPages = Math.max(1, data.totalPages || 1);
        document.getElementById('ben-page-info').textContent = `Page ${data.page + 1} of ${benTotalPages}`;

        const rows = (data.content || []).map(b => `
            <tr>
                <td><strong>${b.beneficiaryName}</strong> ${b.nickname ? `<small class="muted">(${b.nickname})</small>` : ''}</td>
                <td><code>${b.accountNumber}</code></td>
                <td>${b.bankName}</td>
                <td><code>${b.ifscCode}</code></td>
                <td>
                    <a class="btn btn-success btn-sm" style="text-decoration:none;" href="/transactions.html?to=${encodeURIComponent(b.accountNumber)}">Quick Transfer</a>
                    <button class="btn btn-danger btn-sm" onclick="deleteBeneficiary(${b.id})">Remove</button>
                </td>
            </tr>
        `).join('');

        document.getElementById('beneficiaries-table').innerHTML = rows ? `
            <table>
                <thead><tr><th>Name</th><th>Account #</th><th>Bank</th><th>IFSC</th><th>Actions</th></tr></thead>
                <tbody>${rows}</tbody>
            </table>` : '<p class="muted">No saved beneficiaries found.</p>';
    } catch (err) { toast(err.message, 'error'); }
}

function changeCardPage(d) { const n = cardPage + d; if (n >= 0 && n < cardTotalPages) { cardPage = n; loadCards(); } }
function changeCcPage(d) { const n = ccPage + d; if (n >= 0 && n < ccTotalPages) { ccPage = n; loadCreditCards(); } }
function changeBenPage(d) { const n = benPage + d; if (n >= 0 && n < benTotalPages) { benPage = n; loadBeneficiaries(); } }

async function loadCreditCards() {
    try {
        const data = await apiFetch(`/api/credit-cards?page=${ccPage}&size=5`, {}, 'Loading credit cards...');
        if (!data) return;
        ccTotalPages = Math.max(1, data.totalPages || 1);
        document.getElementById('cc-page-info').textContent = `Page ${data.page + 1} of ${ccTotalPages}`;

        const rows = (data.content || []).map(c => `
            <tr>
                <td><code>${c.maskedCardNumber}</code></td>
                <td>${c.linkedAccountNumber}</td>
                <td>${formatCurrency(c.creditLimit)}</td>
                <td>${formatCurrency(c.availableLimit)}</td>
                <td><strong>${formatCurrency(c.outstandingBalance)}</strong></td>
                <td>${c.rewardPoints} pts</td>
                <td><span class="badge ${c.status.toLowerCase()}">${c.status}</span></td>
                <td>
                    <button class="btn btn-primary btn-sm" onclick="ccSpend(${c.id})">Spend</button>
                    <button class="btn btn-ghost btn-sm" onclick="ccStatement(${c.id})">Gen Stmt</button>
                    <button class="btn btn-success btn-sm" onclick="ccPay(${c.id})">Pay Bill</button>
                </td>
            </tr>
        `).join('');

        document.getElementById('credit-cards-table').innerHTML = rows ? `
            <table>
                <thead><tr><th>Card #</th><th>Account</th><th>Limit</th><th>Available</th><th>Outstanding</th><th>Rewards</th><th>Status</th><th>Actions</th></tr></thead>
                <tbody>${rows}</tbody>
            </table>` : '<p class="muted">No credit cards found.</p>';
    } catch (err) { toast(err.message, 'error'); }
}

document.getElementById('credit-card-form').addEventListener('submit', async (e) => {
    e.preventDefault();
    try {
        await apiFetch('/api/credit-cards', {
            method: 'POST',
            body: JSON.stringify({
                linkedAccountNumber: document.getElementById('cc-account').value.trim(),
                creditLimit: Number(document.getElementById('cc-limit').value)
            })
        }, 'Issuing credit card...');
        toast('Credit card issued!');
        e.target.reset();
        loadCreditCards();
    } catch (err) { toast(err.message, 'error'); }
});

async function ccSpend(id) {
    const amt = prompt('Enter spend amount (INR):', '1500');
    if (!amt) return;
    const merchant = prompt('Merchant name:', 'Amazon India') || 'Merchant';
    try {
        await apiFetch(`/api/credit-cards/${id}/spend`, {
            method: 'POST',
            body: JSON.stringify({ amount: Number(amt), merchant })
        }, 'Processing card spend...');
        toast('Card charged & reward points earned!');
        loadCreditCards();
    } catch (err) { toast(err.message, 'error'); }
}

async function ccStatement(id) {
    try {
        const s = await apiFetch(`/api/credit-cards/${id}/generate-statement`, { method: 'POST' }, 'Generating statement...');
        toast(`Statement ${s.statementNumber}: Total Due ₹${s.totalDue}, Min Due ₹${s.minimumDue} (Due ${s.dueDate})`);
    } catch (err) { toast(err.message, 'error'); }
}

async function ccPay(id) {
    const amt = prompt('Enter payment amount (INR):', '1500');
    if (!amt) return;
    try {
        await apiFetch(`/api/credit-cards/${id}/pay`, {
            method: 'POST',
            body: JSON.stringify({ amount: Number(amt) })
        }, 'Paying credit card bill...');
        toast('Credit card payment successful!');
        loadCreditCards();
    } catch (err) { toast(err.message, 'error'); }
}

document.getElementById('card-form').addEventListener('submit', async (e) => {
    e.preventDefault();
    try {
        await apiFetch('/api/cards', {
            method: 'POST',
            body: JSON.stringify({
                linkedAccountNumber: document.getElementById('card-account').value.trim(),
                dailyLimit: Number(document.getElementById('card-limit').value)
            })
        }, 'Issuing debit card...');
        toast('Debit card issued!');
        e.target.reset();
        loadCards();
    } catch (err) { toast(err.message, 'error'); }
});

document.getElementById('beneficiary-form').addEventListener('submit', async (e) => {
    e.preventDefault();
    try {
        const custIdVal = document.getElementById('ben-cust-id').value;
        await apiFetch('/api/beneficiaries', {
            method: 'POST',
            body: JSON.stringify({
                customerId: isStaff() && custIdVal ? Number(custIdVal) : state.user.customerId,
                beneficiaryName: document.getElementById('ben-name').value.trim(),
                nickname: document.getElementById('ben-nick').value.trim(),
                accountNumber: document.getElementById('ben-account').value.trim(),
                ifscCode: document.getElementById('ben-ifsc').value.trim(),
                bankName: document.getElementById('ben-bank').value.trim()
            })
        }, 'Saving beneficiary...');
        toast('Beneficiary saved!');
        e.target.reset();
        loadBeneficiaries();
    } catch (err) { toast(err.message, 'error'); }
});

async function toggleCard(id, status) {
    try {
        await apiFetch(`/api/cards/${id}/status`, { method: 'PATCH', body: JSON.stringify({ status }) }, 'Updating card...');
        toast(`Card ${status === 'BLOCKED' ? 'blocked' : 'activated'}!`);
        loadCards();
    } catch (err) { toast(err.message, 'error'); }
}

async function changeCardLimit(id) {
    const val = prompt('Enter new daily spending limit (min 1000):', '75000');
    if (!val) return;
    try {
        await apiFetch(`/api/cards/${id}/limit`, {
            method: 'PATCH',
            body: JSON.stringify({ dailyLimit: Number(val) })
        }, 'Updating card limit...');
        toast('Card daily limit updated!');
        loadCards();
    } catch (err) { toast(err.message, 'error'); }
}

async function deleteBeneficiary(id) {
    if (!confirm('Remove this beneficiary?')) return;
    try {
        await apiFetch(`/api/beneficiaries/${id}`, { method: 'DELETE' }, 'Removing beneficiary...');
        toast('Beneficiary removed');
        loadBeneficiaries();
    } catch (err) { toast(err.message, 'error'); }
}
