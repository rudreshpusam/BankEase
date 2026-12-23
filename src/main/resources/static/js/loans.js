let loansPage = 0;
let loansTotalPages = 1;

if (initProtectedPage('loans', 'MANAGE_LOANS')) {
    attachAccountSuggestions(['loan-account']);
    loadLoans();
}

async function loadLoans() {
    try {
        const data = await apiFetch(`/api/loans?page=${loansPage}&size=8`, {}, 'Loading loans...');
        if (!data) return;

        loansTotalPages = Math.max(1, data.totalPages || 1);
        document.getElementById('loans-page-info').textContent = `Page ${data.page + 1} of ${loansTotalPages}`;

        const canReview = hasPermission('MANAGE_LOANS');
        const rows = (data.content || []).map(l => {
            let actions = '';
            if (l.status === 'PENDING' && canReview) {
                actions += `
                    <button class="btn btn-success btn-sm" onclick="reviewLoan('${l.loanNumber}', true)">Approve &amp; Disburse</button>
                    <button class="btn btn-danger btn-sm" onclick="reviewLoan('${l.loanNumber}', false)">Reject</button>`;
            }
            if (l.status === 'APPROVED') {
                actions += `<button class="btn btn-primary btn-sm" onclick="payEmi('${l.loanNumber}')">Pay EMI</button>`;
            }
            return `
                <tr>
                    <td><code>${l.loanNumber}</code></td>
                    <td>${l.loanType} (${l.annualInterestRate}%)</td>
                    <td>${l.customerName}<br><small class="muted">${l.linkedAccountNumber}</small></td>
                    <td>${formatCurrency(l.principalAmount)}</td>
                    <td><strong>${formatCurrency(l.emiAmount)}</strong></td>
                    <td>${formatCurrency(l.remainingPrincipal)} (${l.emisPaid}/${l.tenureMonths})</td>
                    <td><span class="badge ${l.status.toLowerCase()}">${l.status}</span></td>
                    <td>
                        <button class="btn btn-ghost btn-sm" onclick="downloadProtectedFile('/api/statements/loan/${l.loanNumber}/amortization/pdf', 'amortization-${l.loanNumber}.pdf')">Schedule PDF</button>
                        ${actions}
                    </td>
                </tr>
            `;
        }).join('');

        document.getElementById('loans-table').innerHTML = rows ? `
            <table>
                <thead>
                    <tr>
                        <th>Loan #</th><th>Type</th><th>Customer / Account</th><th>Principal</th>
                        <th>Monthly EMI</th><th>Remaining (Paid)</th><th>Status</th><th>Actions</th>
                    </tr>
                </thead>
                <tbody>${rows}</tbody>
            </table>` : '<p class="muted">No loans found.</p>';
    } catch (err) {
        toast(err.message, 'error');
    }
}

function changeLoansPage(delta) {
    const next = loansPage + delta;
    if (next >= 0 && next < loansTotalPages) {
        loansPage = next;
        loadLoans();
    }
}

document.getElementById('loan-apply-form').addEventListener('submit', async (e) => {
    e.preventDefault();
    try {
        await apiFetch('/api/loans/apply', {
            method: 'POST',
            body: JSON.stringify({
                linkedAccountNumber: document.getElementById('loan-account').value.trim(),
                loanType: document.getElementById('loan-type').value,
                principalAmount: Number(document.getElementById('loan-amount').value),
                tenureMonths: Number(document.getElementById('loan-tenure').value),
                purpose: document.getElementById('loan-purpose').value.trim()
            })
        }, 'Submitting loan application...');
        toast('Loan application submitted!');
        e.target.reset();
        loadLoans();
    } catch (err) {
        toast(err.message, 'error');
    }
});

async function reviewLoan(loanNumber, approve) {
    try {
        await apiFetch(`/api/loans/${loanNumber}/review`, {
            method: 'PATCH',
            body: JSON.stringify({ approve })
        }, approve ? 'Approving & disbursing loan...' : 'Rejecting loan...');
        toast(`Loan ${loanNumber} ${approve ? 'approved and disbursed!' : 'rejected'}`);
        loadLoans();
    } catch (err) {
        toast(err.message, 'error');
    }
}

async function payEmi(loanNumber) {
    try {
        await apiFetch(`/api/loans/${loanNumber}/pay-emi`, { method: 'POST' }, 'Paying EMI...');
        toast(`EMI paid for ${loanNumber}!`);
        loadLoans();
    } catch (err) {
        toast(err.message, 'error');
    }
}
