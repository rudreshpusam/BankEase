let polPage = 0, polTotalPages = 1;
let clmPage = 0, clmTotalPages = 1;

if (initProtectedPage('insurance', 'MANAGE_INSURANCE')) {
    attachAccountSuggestions(['pol-account']);
    loadPolicies();
    loadClaims();
}

async function loadPolicies() {
    try {
        const data = await apiFetch(`/api/insurance/policies?page=${polPage}&size=5`, {}, 'Loading policies...');
        if (!data) return;
        polTotalPages = Math.max(1, data.totalPages || 1);
        document.getElementById('pol-page-info').textContent = `Page ${data.page + 1} of ${polTotalPages}`;

        const rows = (data.content || []).map(p => `
            <tr>
                <td><code>${p.policyNumber}</code></td>
                <td>${p.insuranceType}</td>
                <td>${p.customerName}<br><small class="muted">${p.linkedAccountNumber}</small></td>
                <td><strong>${formatCurrency(p.coverageAmount)}</strong></td>
                <td>${formatCurrency(p.premiumAmount)} / yr</td>
                <td>${p.nextPremiumDate}</td>
                <td><span class="badge ${p.status.toLowerCase()}">${p.status}</span></td>
                <td>${p.status === 'ACTIVE' ? `<button class="btn btn-primary btn-sm" onclick="payPremium('${p.policyNumber}')">Pay Premium</button>` : '-'}</td>
            </tr>
        `).join('');

        document.getElementById('policies-table').innerHTML = rows ? `
            <table>
                <thead><tr><th>Policy #</th><th>Type</th><th>Holder / Account</th><th>Coverage</th><th>Premium</th><th>Next Due</th><th>Status</th><th>Action</th></tr></thead>
                <tbody>${rows}</tbody>
            </table>` : '<p class="muted">No policies found.</p>';
    } catch (err) { toast(err.message, 'error'); }
}

async function loadClaims() {
    try {
        const data = await apiFetch(`/api/insurance/claims?page=${clmPage}&size=5`, {}, 'Loading claims...');
        if (!data) return;
        clmTotalPages = Math.max(1, data.totalPages || 1);
        document.getElementById('clm-page-info').textContent = `Page ${data.page + 1} of ${clmTotalPages}`;

        const canReview = hasPermission('MANAGE_INSURANCE');
        const rows = (data.content || []).map(c => {
            let actions = '-';
            if (c.status === 'SUBMITTED' && canReview) {
                actions = `
                    <button class="btn btn-success btn-sm" onclick="reviewClaim('${c.claimNumber}', true, ${c.claimAmount})">Approve</button>
                    <button class="btn btn-danger btn-sm" onclick="reviewClaim('${c.claimNumber}', false, 0)">Reject</button>`;
            }
            return `
                <tr>
                    <td><code>${c.claimNumber}</code></td>
                    <td>${c.policyNumber}</td>
                    <td>${c.customerName}</td>
                    <td>${formatCurrency(c.claimAmount)}</td>
                    <td>${c.approvedAmount != null ? formatCurrency(c.approvedAmount) : '-'}</td>
                    <td>${c.reason}</td>
                    <td><span class="badge ${c.status.toLowerCase()}">${c.status}</span></td>
                    <td>${actions}</td>
                </tr>
            `;
        }).join('');

        document.getElementById('claims-table').innerHTML = rows ? `
            <table>
                <thead><tr><th>Claim #</th><th>Policy #</th><th>Customer</th><th>Claimed</th><th>Approved</th><th>Reason</th><th>Status</th><th>Actions</th></tr></thead>
                <tbody>${rows}</tbody>
            </table>` : '<p class="muted">No claims found.</p>';
    } catch (err) { toast(err.message, 'error'); }
}

function changePolicyPage(d) { const n = polPage + d; if (n >= 0 && n < polTotalPages) { polPage = n; loadPolicies(); } }
function changeClaimPage(d) { const n = clmPage + d; if (n >= 0 && n < clmTotalPages) { clmPage = n; loadClaims(); } }

document.getElementById('policy-form').addEventListener('submit', async (e) => {
    e.preventDefault();
    try {
        await apiFetch('/api/insurance/policies', {
            method: 'POST',
            body: JSON.stringify({
                linkedAccountNumber: document.getElementById('pol-account').value.trim(),
                insuranceType: document.getElementById('pol-type').value,
                coverageAmount: Number(document.getElementById('pol-coverage').value),
                tenureYears: Number(document.getElementById('pol-tenure').value)
            })
        }, 'Issuing insurance policy...');
        toast('Insurance policy issued!');
        e.target.reset();
        loadPolicies();
    } catch (err) { toast(err.message, 'error'); }
});

document.getElementById('claim-form').addEventListener('submit', async (e) => {
    e.preventDefault();
    try {
        const policyNumber = document.getElementById('clm-policy').value.trim();
        await apiFetch(`/api/insurance/policies/${encodeURIComponent(policyNumber)}/claims`, {
            method: 'POST',
            body: JSON.stringify({
                claimAmount: Number(document.getElementById('clm-amount').value),
                reason: document.getElementById('clm-reason').value.trim()
            })
        }, 'Submitting claim...');
        toast('Insurance claim submitted!');
        e.target.reset();
        loadClaims();
    } catch (err) { toast(err.message, 'error'); }
});

async function payPremium(policyNumber) {
    try {
        await apiFetch(`/api/insurance/policies/${policyNumber}/pay-premium`, { method: 'POST' }, 'Paying premium...');
        toast(`Premium paid for ${policyNumber}!`);
        loadPolicies();
    } catch (err) { toast(err.message, 'error'); }
}

async function reviewClaim(claimNumber, approve, amount) {
    try {
        await apiFetch(`/api/insurance/claims/${claimNumber}/review`, {
            method: 'PATCH',
            body: JSON.stringify({ approve, approvedAmount: amount })
        }, approve ? 'Approving claim & paying out...' : 'Rejecting claim...');
        toast(`Claim ${claimNumber} ${approve ? 'approved and settled!' : 'rejected'}`);
        loadClaims();
    } catch (err) { toast(err.message, 'error'); }
}
