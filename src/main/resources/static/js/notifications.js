let notifPage = 0, notifTotalPages = 1;

if (initProtectedPage('notifications')) {
    renderTwoFactorStatus();
    loadNotifications();
}

function renderTwoFactorStatus() {
    document.getElementById('twofa-status-text').textContent =
        state.user.twoFactorEnabled
            ? '2FA is currently ENABLED — login requires a 6-digit OTP.'
            : '2FA is currently DISABLED — password-only login.';
}

async function set2FA(enabled) {
    try {
        const res = await apiFetch('/api/auth/2fa', {
            method: 'PATCH',
            body: JSON.stringify({ enabled })
        }, 'Updating 2FA settings...');
        state.user.twoFactorEnabled = res.twoFactorEnabled;
        localStorage.setItem('bank_user', JSON.stringify(state.user));
        renderTwoFactorStatus();
        toast(`2FA ${res.twoFactorEnabled ? 'enabled' : 'disabled'}!`);
    } catch (err) { toast(err.message, 'error'); }
}

async function loadNotifications() {
    try {
        const data = await apiFetch(`/api/notifications?page=${notifPage}&size=10`, {}, 'Loading alerts...');
        if (!data) return;
        notifTotalPages = Math.max(1, data.totalPages || 1);
        document.getElementById('notif-page-info').textContent = `Page ${data.page + 1} of ${notifTotalPages}`;

        const rows = (data.content || []).map(n => `
            <tr>
                <td><span class="badge">${n.type}</span></td>
                <td>${n.channel}</td>
                <td><strong>${n.title}</strong><br><small class="muted">${n.message}</small></td>
                <td>${new Date(n.createdAt).toLocaleString()}</td>
                <td>${n.readFlag ? '<span class="muted">Read</span>' : `<button class="btn btn-ghost btn-sm" onclick="markRead(${n.id})">Mark Read</button>`}</td>
            </tr>
        `).join('');

        document.getElementById('notifications-table').innerHTML = rows ? `
            <table><thead><tr><th>Type</th><th>Channel</th><th>Alert</th><th>Time</th><th>Status</th></tr></thead><tbody>${rows}</tbody></table>` : '<p class="muted">No notifications yet.</p>';
        refreshUnreadBadge();
    } catch (err) { toast(err.message, 'error'); }
}

function changeNotifPage(d) { const n = notifPage + d; if (n >= 0 && n < notifTotalPages) { notifPage = n; loadNotifications(); } }

async function markRead(id) {
    try {
        await apiFetch(`/api/notifications/${id}/read`, { method: 'PATCH' }, 'Updating alert...');
        loadNotifications();
    } catch (err) { toast(err.message, 'error'); }
}

async function markAllRead() {
    try {
        await apiFetch('/api/notifications/read-all', { method: 'PATCH' }, 'Marking all read...');
        toast('All alerts marked as read');
        loadNotifications();
    } catch (err) { toast(err.message, 'error'); }
}
