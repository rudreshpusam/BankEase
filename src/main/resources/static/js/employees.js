let empPage = 0;
let empTotalPages = 1;
let allPermissions = [];

if (initProtectedPage('employees', null, true)) {
    loadPermissionsAndEmployees();
}

async function loadPermissionsAndEmployees() {
    try {
        allPermissions = await apiFetch('/api/employees/permissions', {}, 'Loading permissions...') || [];
        document.getElementById('emp-perm-checkboxes').innerHTML = allPermissions.map(p => `
            <label class="perm-item">
                <input type="checkbox" name="create-perm" value="${p}">
                <span>${p}</span>
            </label>
        `).join('');
        await loadEmployees();
    } catch (err) {
        toast(err.message, 'error');
    }
}

async function loadEmployees() {
    try {
        const data = await apiFetch(`/api/employees?page=${empPage}&size=8`, {}, 'Loading employees...');
        if (!data) return;

        empTotalPages = Math.max(1, data.totalPages || 1);
        document.getElementById('emp-page-info').textContent = `Page ${data.page + 1} of ${empTotalPages}`;

        const rows = (data.content || []).map(emp => {
            const checkboxes = allPermissions.map(p => `
                <label style="display:inline-flex;align-items:center;gap:4px;margin-right:8px;font-size:0.78rem;">
                    <input type="checkbox" data-emp-id="${emp.id}" value="${p}" ${(emp.permissions || []).includes(p) ? 'checked' : ''}>
                    ${p}
                </label>
            `).join('');

            return `
                <tr>
                    <td><code>${emp.employeeCode}</code></td>
                    <td><strong>${emp.fullName}</strong><br><small class="muted">${emp.email}</small></td>
                    <td>${emp.department || '-'}</td>
                    <td><span class="badge ${emp.active ? 'active' : 'closed'}">${emp.active ? 'ACTIVE' : 'DISABLED'}</span></td>
                    <td>${checkboxes}</td>
                    <td>
                        <button class="btn btn-primary btn-sm" onclick="saveEmployeePermissions(${emp.id}, ${emp.active})">Save Perms</button>
                        <button class="btn btn-warning btn-sm" onclick="toggleEmployeeActive(${emp.id}, ${!emp.active})">${emp.active ? 'Disable' : 'Enable'}</button>
                    </td>
                </tr>
            `;
        }).join('');

        document.getElementById('employees-table').innerHTML = rows ? `
            <table>
                <thead>
                    <tr><th>Code</th><th>Employee</th><th>Department</th><th>Status</th><th>Task Permissions</th><th>Actions</th></tr>
                </thead>
                <tbody>${rows}</tbody>
            </table>` : '<p class="muted">No employees found.</p>';
    } catch (err) {
        toast(err.message, 'error');
    }
}

function changeEmpPage(delta) {
    const next = empPage + delta;
    if (next >= 0 && next < empTotalPages) {
        empPage = next;
        loadEmployees();
    }
}

document.getElementById('create-employee-form').addEventListener('submit', async (e) => {
    e.preventDefault();
    const selectedPerms = Array.from(document.querySelectorAll('input[name="create-perm"]:checked')).map(cb => cb.value);
    if (selectedPerms.length === 0) {
        toast('Select at least one permission', 'error');
        return;
    }
    try {
        await apiFetch('/api/employees', {
            method: 'POST',
            body: JSON.stringify({
                fullName: document.getElementById('emp-name').value.trim(),
                email: document.getElementById('emp-email').value.trim(),
                password: document.getElementById('emp-password').value,
                department: document.getElementById('emp-dept').value.trim(),
                permissions: selectedPerms
            })
        }, 'Creating employee...');
        toast('Bank employee created!');
        e.target.reset();
        loadEmployees();
    } catch (err) {
        toast(err.message, 'error');
    }
});

async function saveEmployeePermissions(empId, active) {
    const selected = Array.from(document.querySelectorAll(`input[data-emp-id="${empId}"]:checked`)).map(cb => cb.value);
    try {
        await apiFetch(`/api/employees/${empId}/permissions`, {
            method: 'PUT',
            body: JSON.stringify({ permissions: selected, active })
        }, 'Updating permissions...');
        toast('Employee permissions updated!');
        loadEmployees();
    } catch (err) {
        toast(err.message, 'error');
    }
}

async function toggleEmployeeActive(empId, nextActive) {
    const selected = Array.from(document.querySelectorAll(`input[data-emp-id="${empId}"]:checked`)).map(cb => cb.value);
    try {
        await apiFetch(`/api/employees/${empId}/permissions`, {
            method: 'PUT',
            body: JSON.stringify({ permissions: selected, active: nextActive })
        }, 'Updating employee status...');
        toast(`Employee ${nextActive ? 'enabled' : 'disabled'}`);
        loadEmployees();
    } catch (err) {
        toast(err.message, 'error');
    }
}
