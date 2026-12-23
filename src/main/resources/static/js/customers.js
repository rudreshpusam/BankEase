let customersPage = 0;
let customersTotalPages = 1;

if (initProtectedPage('customers', 'MANAGE_CUSTOMERS')) {
    loadCustomers();
}

async function loadCustomers() {
    try {
        const data = await apiFetch(`/api/customers?page=${customersPage}&size=8`, {}, 'Loading customers...');
        if (!data) return;

        customersTotalPages = Math.max(1, data.totalPages || 1);
        document.getElementById('customers-page-info').textContent = `Page ${data.page + 1} of ${customersTotalPages}`;

        const rows = (data.content || []).map(c => `
            <tr>
                <td>#${c.id}</td>
                <td><strong>${c.fullName}</strong></td>
                <td>${c.email}</td>
                <td>${c.phone}</td>
                <td><code>${c.panNumber}</code></td>
                <td>${c.address}</td>
                <td>
                    <button class="btn btn-danger btn-sm" onclick="deleteCustomer(${c.id})">Delete</button>
                </td>
            </tr>
        `).join('');

        document.getElementById('customers-table').innerHTML = rows ? `
            <table>
                <thead>
                    <tr><th>ID</th><th>Name</th><th>Email</th><th>Phone</th><th>PAN</th><th>Address</th><th>Action</th></tr>
                </thead>
                <tbody>${rows}</tbody>
            </table>` : '<p class="muted">No customers found.</p>';
    } catch (err) {
        toast(err.message, 'error');
    }
}

function changeCustomersPage(delta) {
    const next = customersPage + delta;
    if (next >= 0 && next < customersTotalPages) {
        customersPage = next;
        loadCustomers();
    }
}

document.getElementById('create-customer-form').addEventListener('submit', async (e) => {
    e.preventDefault();
    try {
        const dobVal = document.getElementById('cust-dob').value;
        await apiFetch('/api/customers', {
            method: 'POST',
            body: JSON.stringify({
                fullName: document.getElementById('cust-name').value.trim(),
                email: document.getElementById('cust-email').value.trim(),
                phone: document.getElementById('cust-phone').value.trim(),
                panNumber: document.getElementById('cust-pan').value.trim(),
                dateOfBirth: dobVal || null,
                address: document.getElementById('cust-address').value.trim()
            })
        }, 'Adding customer...');
        toast('Customer added!');
        e.target.reset();
        loadCustomers();
    } catch (err) {
        toast(err.message, 'error');
    }
});

async function deleteCustomer(id) {
    if (!confirm(`Delete customer #${id}?`)) return;
    try {
        await apiFetch(`/api/customers/${id}`, { method: 'DELETE' }, 'Deleting customer...');
        toast('Customer deleted');
        loadCustomers();
    } catch (err) {
        toast(err.message, 'error');
    }
}
