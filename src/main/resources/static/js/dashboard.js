let portfolioChartInstance = null;
let txChartInstance = null;

if (initProtectedPage('dashboard')) {
    loadDashboard();
}

async function loadDashboard() {
    try {
        const grid = document.getElementById('stats-grid');

        if (state.user.role === 'EMPLOYEE') {
            document.getElementById('permissions-panel').classList.remove('hidden');
            document.getElementById('permissions-badges').innerHTML = (state.user.permissions || []).length
                ? state.user.permissions.map(p => `<span class="badge active">${p}</span>`).join('')
                : '<span class="muted">No task permissions assigned</span>';
        }

        let accountsData = null;
        let reportData = null;
        if (hasPermission('VIEW_REPORTS')) {
            reportData = await apiFetch('/api/reports/summary', {}, 'Loading bank report...');
            if (!reportData) return;
            grid.innerHTML = `
                <div class="stat-card"><span class="stat-label">Total Customers</span><strong class="stat-value">${reportData.totalCustomers}</strong></div>
                <div class="stat-card"><span class="stat-label">Bank Employees</span><strong class="stat-value">${reportData.totalEmployees}</strong></div>
                <div class="stat-card"><span class="stat-label">Total Bank Balance</span><strong class="stat-value">${formatCurrency(reportData.totalBankBalance)}</strong></div>
                <div class="stat-card"><span class="stat-label">Pending Loans</span><strong class="stat-value">${reportData.pendingLoans}</strong></div>
                <div class="stat-card"><span class="stat-label">Active FDs / SIPs / SWPs</span><strong class="stat-value">${reportData.activeFixedDeposits} / ${reportData.activeSips} / ${reportData.activeSwps}</strong></div>
                <div class="stat-card"><span class="stat-label">Policies / Open Claims</span><strong class="stat-value">${reportData.activeInsurancePolicies} / ${reportData.submittedInsuranceClaims}</strong></div>
            `;
        } else if (canUseModule('MANAGE_ACCOUNTS')) {
            accountsData = await apiFetch('/api/accounts?page=0&size=50', {}, 'Loading dashboard...');
            if (!accountsData) return;
            const totalBal = (accountsData.content || []).reduce((sum, a) => sum + Number(a.balance || 0), 0);
            grid.innerHTML = `
                <div class="stat-card"><span class="stat-label">Total Accounts</span><strong class="stat-value">${accountsData.totalElements}</strong></div>
                <div class="stat-card"><span class="stat-label">Combined Balance</span><strong class="stat-value">${formatCurrency(totalBal)}</strong></div>
                <div class="stat-card"><span class="stat-label">Active Role</span><strong class="stat-value">${state.user.role}</strong></div>
            `;
        } else {
            grid.innerHTML = `
                <div class="stat-card"><span class="stat-label">Active Role</span><strong class="stat-value">${state.user.role}</strong></div>
                <div class="stat-card"><span class="stat-label">Assigned Tasks</span><strong class="stat-value">${(state.user.permissions || []).length}</strong></div>
            `;
        }

        let txData = null;
        if (canUseModule('PROCESS_TRANSACTIONS')) {
            txData = await apiFetch('/api/transactions?page=0&size=20', {}, 'Loading recent transactions...');
            if (txData) {
                document.getElementById('recent-tx-panel').classList.remove('hidden');
                renderTransactionTable('dashboard-tx-table', (txData.content || []).slice(0, 5));
            }
        }

        renderCharts(reportData, accountsData, txData);
    } catch (err) {
        toast(err.message, 'error');
    }
}

function renderCharts(reportData, accountsData, txData) {
    if (typeof Chart === 'undefined') return;
    const chartsRow = document.getElementById('charts-row');

    const hasPortfolio = Boolean(reportData || (accountsData && (accountsData.content || []).length));
    const hasTx = Boolean(txData && (txData.content || []).length);
    if (!hasPortfolio && !hasTx) return;

    chartsRow.classList.remove('hidden');

    if (hasPortfolio) {
        let labels, values;
        if (reportData) {
            labels = ['Active Loans', 'Active FDs', 'Active SIPs', 'Active SWPs', 'Insurance Policies'];
            values = [reportData.activeLoans, reportData.activeFixedDeposits, reportData.activeSips, reportData.activeSwps, reportData.activeInsurancePolicies];
        } else {
            const byType = {};
            (accountsData.content || []).forEach(a => {
                byType[a.accountType] = (byType[a.accountType] || 0) + Number(a.balance || 0);
            });
            labels = Object.keys(byType);
            values = Object.values(byType);
        }

        if (portfolioChartInstance) portfolioChartInstance.destroy();
        portfolioChartInstance = new Chart(document.getElementById('portfolio-chart'), {
            type: 'doughnut',
            data: {
                labels,
                datasets: [{
                    data: values,
                    backgroundColor: ['#3b82f6', '#10b981', '#f59e0b', '#8b5cf6', '#ef4444']
                }]
            },
            options: {
                responsive: true,
                maintainAspectRatio: false,
                plugins: { legend: { labels: { color: '#e6edf7' } } }
            }
        });
    }

    if (hasTx) {
        const totals = { DEPOSIT: 0, WITHDRAWAL: 0, TRANSFER: 0 };
        (txData.content || []).forEach(t => {
            totals[t.type] = (totals[t.type] || 0) + Number(t.amount || 0);
        });
        if (txChartInstance) txChartInstance.destroy();
        txChartInstance = new Chart(document.getElementById('tx-chart'), {
            type: 'bar',
            data: {
                labels: ['DEPOSIT', 'WITHDRAWAL', 'TRANSFER'],
                datasets: [{
                    label: 'Volume (INR)',
                    data: [totals.DEPOSIT, totals.WITHDRAWAL, totals.TRANSFER],
                    backgroundColor: ['#10b981', '#f59e0b', '#3b82f6']
                }]
            },
            options: {
                responsive: true,
                maintainAspectRatio: false,
                scales: {
                    x: { ticks: { color: '#93a4bf' } },
                    y: { ticks: { color: '#93a4bf' } }
                },
                plugins: { legend: { labels: { color: '#e6edf7' } } }
            }
        });
    }
}
