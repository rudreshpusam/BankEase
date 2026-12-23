ensureChrome();

(function initHomePage() {
    const authActions = document.getElementById('home-auth-actions');
    if (authActions && state.token && state.user) {
        authActions.innerHTML = `
            <span class="muted" style="font-size:0.85rem;">Signed in as <strong>${state.user.fullName}</strong></span>
            <a href="/dashboard.html" class="btn btn-primary btn-sm">Go to Dashboard</a>
            <button type="button" class="btn btn-ghost btn-sm" id="home-logout-btn">Sign Out</button>
        `;
        document.getElementById('home-logout-btn').addEventListener('click', () => {
            logout(false);
            window.location.reload();
        });
    }

    function updateEmi() {
        const p = Number(document.getElementById('calc-loan-amount').value || 0);
        const annualRate = Number(document.getElementById('calc-loan-rate').value || 0);
        const n = Number(document.getElementById('calc-loan-months').value || 1);
        const r = annualRate / 12 / 100;
        let emi = 0;
        if (r === 0) {
            emi = p / Math.max(n, 1);
        } else {
            const pow = Math.pow(1 + r, n);
            emi = (p * r * pow) / (pow - 1);
        }
        const total = emi * n;
        const interest = Math.max(0, total - p);
        document.getElementById('calc-emi-out').textContent = formatCurrency(emi);
        document.getElementById('calc-emi-interest').textContent = formatCurrency(interest);
        document.getElementById('calc-emi-total').textContent = formatCurrency(total);
    }

    function updateFd() {
        const p = Number(document.getElementById('calc-fd-amount').value || 0);
        const annualRate = Number(document.getElementById('calc-fd-rate').value || 0) / 100;
        const months = Number(document.getElementById('calc-fd-months').value || 0);
        const years = months / 12;
        const maturity = p * Math.pow(1 + annualRate / 4, 4 * years);
        const interest = Math.max(0, maturity - p);
        document.getElementById('calc-fd-maturity').textContent = formatCurrency(maturity);
        document.getElementById('calc-fd-interest').textContent = formatCurrency(interest);
    }

    ['calc-loan-amount', 'calc-loan-rate', 'calc-loan-months'].forEach(id => {
        document.getElementById(id)?.addEventListener('input', updateEmi);
    });
    ['calc-fd-amount', 'calc-fd-rate', 'calc-fd-months'].forEach(id => {
        document.getElementById(id)?.addEventListener('input', updateFd);
    });
    updateEmi();
    updateFd();

    document.getElementById('contact-form')?.addEventListener('submit', async (e) => {
        e.preventDefault();
        try {
            const payload = {
                name: document.getElementById('contact-name').value.trim(),
                email: document.getElementById('contact-email').value.trim(),
                subject: document.getElementById('contact-subject').value.trim(),
                message: document.getElementById('contact-message').value.trim()
            };
            const res = await apiFetch('/api/public/contact', {
                method: 'POST',
                body: JSON.stringify(payload)
            });
            toast(`Inquiry received (${res.referenceNumber})`);
            const box = document.getElementById('contact-confirmation');
            box.classList.remove('hidden');
            box.innerHTML = `<strong>Thank you!</strong> Reference <code>${res.referenceNumber}</code> — ${res.message}`;
            e.target.reset();
        } catch (err) {
            toast(err.message, 'error');
        }
    });
})();
