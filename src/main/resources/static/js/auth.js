ensureChrome();

if (state.token && state.user) {
    window.location.href = '/dashboard.html';
}

function fillDemo(email, password) {
    const emailEl = document.getElementById('login-email');
    const passEl = document.getElementById('login-password');
    if (emailEl && passEl) {
        emailEl.value = email;
        passEl.value = password;
    }
}

function toggleResetPanel() {
    document.getElementById('reset-form').classList.toggle('hidden');
}

async function sendLoginOtp() {
    const email = document.getElementById('login-email').value.trim();
    if (!email) return toast('Enter your email first', 'error');
    try {
        const res = await apiFetch('/api/auth/otp/send', {
            method: 'POST',
            body: JSON.stringify({ email, purpose: 'LOGIN', channel: 'EMAIL' })
        }, 'Sending login OTP...');
        document.getElementById('login-otp').value = res.demoOtp;
        toast(`OTP sent (${res.channel}) — Demo OTP filled: ${res.demoOtp}`);
    } catch (err) {
        toast(err.message, 'error');
    }
}

async function sendResetOtp() {
    const email = document.getElementById('reset-email').value.trim();
    if (!email) return toast('Enter your email first', 'error');
    try {
        const res = await apiFetch('/api/auth/otp/send', {
            method: 'POST',
            body: JSON.stringify({ email, purpose: 'PASSWORD_RESET', channel: 'EMAIL' })
        }, 'Sending reset OTP...');
        document.getElementById('reset-otp').value = res.demoOtp;
        toast(`Reset OTP sent — Demo OTP filled: ${res.demoOtp}`);
    } catch (err) {
        toast(err.message, 'error');
    }
}

const loginForm = document.getElementById('login-form');
if (loginForm) {
    loginForm.addEventListener('submit', async (e) => {
        e.preventDefault();
        try {
            const otpVal = document.getElementById('login-otp')?.value.trim();
            const data = await apiFetch('/api/auth/login', {
                method: 'POST',
                body: JSON.stringify({
                    email: document.getElementById('login-email').value.trim(),
                    password: document.getElementById('login-password').value,
                    otpCode: otpVal || null
                })
            }, 'Signing in...');
            saveAuth(data);
            window.location.href = '/dashboard.html';
        } catch (err) {
            toast(err.message, 'error');
        }
    });
}

const resetForm = document.getElementById('reset-form');
if (resetForm) {
    resetForm.addEventListener('submit', async (e) => {
        e.preventDefault();
        try {
            await apiFetch('/api/auth/password-reset', {
                method: 'POST',
                body: JSON.stringify({
                    email: document.getElementById('reset-email').value.trim(),
                    otpCode: document.getElementById('reset-otp').value.trim(),
                    newPassword: document.getElementById('reset-password').value
                })
            }, 'Resetting password...');
            toast('Password updated! You can now sign in.');
            e.target.reset();
            e.target.classList.add('hidden');
        } catch (err) {
            toast(err.message, 'error');
        }
    });
}

const registerForm = document.getElementById('register-form');
if (registerForm) {
    const branchSelect = document.getElementById('reg-branch');
    apiFetch('/api/public/branches')
        .then((branches) => {
            branches.forEach((b) => branchSelect.add(new Option(`${b.name} · ${b.city}`, b.id)));
            if (branches.length === 1) branchSelect.value = branches[0].id;
        })
        .catch((err) => toast(err.message, 'error'));

    registerForm.addEventListener('submit', async (e) => {
        e.preventDefault();
        try {
            const dobVal = document.getElementById('reg-dob').value;
            const data = await apiFetch('/api/auth/register', {
                method: 'POST',
                body: JSON.stringify({
                    fullName: document.getElementById('reg-name').value.trim(),
                    email: document.getElementById('reg-email').value.trim(),
                    password: document.getElementById('reg-password').value,
                    phone: document.getElementById('reg-phone').value.trim(),
                    panNumber: document.getElementById('reg-pan').value.trim(),
                    dateOfBirth: dobVal || null,
                    address: document.getElementById('reg-address').value.trim(),
                    branchId: Number(branchSelect.value)
                })
            }, 'Creating account...');
            saveAuth(data);
            window.location.href = '/dashboard.html';
        } catch (err) {
            toast(err.message, 'error');
        }
    });
}
