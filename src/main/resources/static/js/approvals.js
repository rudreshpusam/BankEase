let aprPage = 0, aprTotalPages = 1;

if (initProtectedPage('approvals')) {
    attachAccountSuggestions(['mk-from', 'mk-to']);
    if (state.user.role !== 'ADMIN') {
        document.getElementById('scheduler-panel').classList.add('hidden');
    }
    loadApprovals();
}

async function loadApprovals() {
    try {
        const data = await apiFetch(`/api/approvals?page=${aprPage}&size=8`, {}, 'Loading approval queue...');
        if (!data) return;
        aprTotalPages = Math.max(1, data.totalPages || 1);
        document.getElementById('apr-page-info').textContent = `Page ${data.page + 1} of ${aprTotalPages}`;

        const isChecker = hasPermission('CHECKER');
        const rows = (data.content || []).map(a => {
            const canAct = a.status === 'PENDING' && isChecker && a.makerEmail !== state.user.email;
            return `
            <tr>
                <td><code>${a.requestNumber}</code></td>
                <td>${a.actionType}</td>
                <td>${a.summary}<br><small class="muted">Maker: ${a.makerEmail}</small></td>
                <td><strong>${formatCurrency(a.amount)}</strong></td>
                <td><span class="badge ${a.status.toLowerCase()}">${a.status}</span></td>
                <td>${canAct ? `
                    <button class="btn btn-success btn-sm" onclick="reviewApproval('${a.requestNumber}', true)">Approve</button>
                    <button class="btn btn-danger btn-sm" onclick="reviewApproval('${a.requestNumber}', false)">Reject</button>
                ` : (a.checkerEmail ? `Checked by ${a.checkerEmail}` : 'Awaiting different Checker')}</td>
            </tr>`;
        }).join('');

        document.getElementById('approvals-table').innerHTML = rows ? `
            <table><thead><tr><th>Request #</th><th>Action</th><th>Summary / Maker</th><th>Amount</th><th>Status</th><th>Checker Action</th></tr></thead><tbody>${rows}</tbody></table>` : '<p class="muted">No requests in queue.</p>';
    } catch (err) { toast(err.message, 'error'); }
}

function changeAprPage(d) { const n = aprPage + d; if (n >= 0 && n < aprTotalPages) { aprPage = n; loadApprovals(); } }

document.getElementById('maker-transfer-form').addEventListener('submit', async (e) => {
    e.preventDefault();
    try {
        await apiFetch('/api/approvals/transfers', {
            method: 'POST',
            body: JSON.stringify({
                fromAccountNumber: document.getElementById('mk-from').value.trim(),
                toAccountNumber: document.getElementById('mk-to').value.trim(),
                amount: Number(document.getElementById('mk-amt').value),
                description: document.getElementById('mk-desc').value.trim()
            })
        }, 'Submitting to Maker-Checker queue...');
        toast('Submitted for dual-control approval!');
        e.target.reset();
        loadApprovals();
    } catch (err) { toast(err.message, 'error'); }
});

async function reviewApproval(reqNum, approve) {
    try {
        await apiFetch(`/api/approvals/${reqNum}/review`, {
            method: 'PATCH',
            body: JSON.stringify({ approve, remarks: approve ? 'Dual-control approved' : 'Rejected by checker' })
        }, 'Reviewing request...');
        toast(`Request ${reqNum} ${approve ? 'approved & executed' : 'rejected'}`);
        loadApprovals();
    } catch (err) { toast(err.message, 'error'); }
}

async function runBatch(endpoint) {
    try {
        const res = await apiFetch(`/api/scheduler/${endpoint}`, { method: 'POST' }, 'Running batch job...');
        document.getElementById('batch-result').textContent = JSON.stringify(res, null, 2);
        toast('Scheduled batch executed!');
    } catch (err) { toast(err.message, 'error'); }
}
