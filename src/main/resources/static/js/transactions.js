let txPage = 0;
let txTotalPages = 1;
let txFilterAccount = '';

if (initProtectedPage('transactions', 'PROCESS_TRANSACTIONS')) {
    const params = new URLSearchParams(window.location.search);
    if (params.get('to')) {
        document.getElementById('tr-to').value = params.get('to');
    }
    attachAccountSuggestions(['dep-account', 'wd-account', 'tr-from', 'tr-to', 'tx-filter-account']);
    loadTransactions();
}

async function sendTransferOtp() {
    try {
        const res = await apiFetch('/api/otp/send', {
            method: 'POST',
            body: JSON.stringify({ email: state.user.email, purpose: 'HIGH_VALUE_TRANSFER', channel: 'SMS' })
        }, 'Sending transfer OTP...');
        document.getElementById('tr-otp').value = res.demoOtp;
        toast(`High-value transfer OTP sent via SMS — Demo OTP: ${res.demoOtp}`);
    } catch (err) {
        toast(err.message, 'error');
    }
}

function exportStatement(fmt) {
    const acc = document.getElementById('tx-filter-account').value.trim();
    if (!acc) return toast('Enter an account number in the filter box first', 'error');
    downloadProtectedFile(`/api/statements/account/${encodeURIComponent(acc)}/${fmt}`, `statement-${acc}.${fmt}`);
}

async function loadTransactions() {
    try {
        const base = txFilterAccount
            ? `/api/transactions/account/${encodeURIComponent(txFilterAccount)}`
            : '/api/transactions';
        const data = await apiFetch(`${base}?page=${txPage}&size=8`, {}, 'Loading transactions...');
        if (!data) return;

        txTotalPages = Math.max(1, data.totalPages || 1);
        document.getElementById('tx-page-info').textContent = `Page ${data.page + 1} of ${txTotalPages}`;
        renderTransactionTable('transactions-table', data.content || []);
    } catch (err) {
        toast(err.message, 'error');
    }
}

function changeTxPage(delta) {
    const next = txPage + delta;
    if (next >= 0 && next < txTotalPages) {
        txPage = next;
        loadTransactions();
    }
}

function applyTxFilter() {
    txFilterAccount = document.getElementById('tx-filter-account').value.trim();
    txPage = 0;
    loadTransactions();
}

function clearTxFilter() {
    document.getElementById('tx-filter-account').value = '';
    txFilterAccount = '';
    txPage = 0;
    loadTransactions();
}

document.getElementById('deposit-form').addEventListener('submit', async (e) => {
    e.preventDefault();
    try {
        await apiFetch('/api/transactions/deposit', {
            method: 'POST',
            body: JSON.stringify({
                accountNumber: document.getElementById('dep-account').value.trim(),
                amount: Number(document.getElementById('dep-amount').value),
                description: document.getElementById('dep-desc').value.trim()
            })
        }, 'Processing deposit...');
        toast('Deposit successful!');
        e.target.reset();
        loadTransactions();
    } catch (err) { toast(err.message, 'error'); }
});

document.getElementById('withdraw-form').addEventListener('submit', async (e) => {
    e.preventDefault();
    try {
        await apiFetch('/api/transactions/withdraw', {
            method: 'POST',
            body: JSON.stringify({
                accountNumber: document.getElementById('wd-account').value.trim(),
                amount: Number(document.getElementById('wd-amount').value),
                description: document.getElementById('wd-desc').value.trim()
            })
        }, 'Processing withdrawal...');
        toast('Withdrawal successful!');
        e.target.reset();
        loadTransactions();
    } catch (err) { toast(err.message, 'error'); }
});

document.getElementById('transfer-form').addEventListener('submit', async (e) => {
    e.preventDefault();
    try {
        const otpCode = document.getElementById('tr-otp').value.trim();
        await apiFetch('/api/transactions/transfer', {
            method: 'POST',
            body: JSON.stringify({
                fromAccountNumber: document.getElementById('tr-from').value.trim(),
                toAccountNumber: document.getElementById('tr-to').value.trim(),
                amount: Number(document.getElementById('tr-amount').value),
                description: document.getElementById('tr-desc').value.trim(),
                otpCode: otpCode || null
            })
        }, 'Transferring funds...');
        toast('Transfer completed!');
        e.target.reset();
        loadTransactions();
    } catch (err) { toast(err.message, 'error'); }
});
