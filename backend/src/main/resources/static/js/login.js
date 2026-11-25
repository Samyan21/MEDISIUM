(() => {
    const choices = [...document.querySelectorAll('[data-login-choice]')];
    const modeInput = document.querySelector('#loginMode');
    const username = document.querySelector('#username');
    const submit = document.querySelector('#loginSubmit');
    const submitLabel = document.querySelector('[data-login-submit-label]');
    const note = document.querySelector('[data-login-note]');
    const createAccountLink = document.querySelector('[data-create-account-link]');
    const form = document.querySelector('.login-form');
    const password = document.querySelector('#password');
    const passwordToggle = document.querySelector('[data-toggle-password]');
    const loginFormSection = document.getElementById('loginFormSection');
    const registerFormSection = document.getElementById('registerFormSection');
    const accountTypeChoices = [...document.querySelectorAll('[data-account-type]')];
    const accountTypeInput = document.querySelector('#accountType');
    const registerForm = document.getElementById('registerForm');
    const registerPassword = document.querySelector('#registerPassword');
    const registerPasswordToggle = document.querySelector('[data-toggle-register-password]');
    const registerConfirmPassword = document.querySelector('#registerConfirmPassword');

    if (!choices.length || !modeInput || !username || !submit) return;

    const copy = {
        hospital: {
            placeholder: 'Enter your hospital username',
            submit: 'Continue to hospital',
            note: 'Hospital team access is protected.'
        },
        patient: {
            placeholder: 'Enter your patient username',
            submit: 'Continue to patient space',
            note: 'Patient access is separate from hospital operations.'
        }
    };

    const choose = (mode) => {
        const selected = copy[mode] ? mode : 'hospital';
        modeInput.value = selected;
        choices.forEach((choice) => {
            const active = choice.dataset.loginChoice === selected;
            choice.classList.toggle('is-active', active);
            choice.setAttribute('aria-pressed', String(active));
        });
        username.placeholder = copy[selected].placeholder;
        if (submitLabel) submitLabel.textContent = copy[selected].submit;
        if (note) note.textContent = copy[selected].note;
        if (createAccountLink) {
            createAccountLink.href = `/register?accountType=${selected}`;
            createAccountLink.textContent = selected === 'patient' ? 'Sign up as patient' : 'Sign up as hospital';
        }

        // Show/hide forms based on selection
        if (loginFormSection && registerFormSection) {
            loginFormSection.style.display = selected === 'hospital' || selected === 'patient' ? 'block' : 'none';
            registerFormSection.style.display = selected === 'hospital' || selected === 'patient' ? 'none' : 'block';
        }
    };

    // Handle account type selection for registration form
    const chooseAccountType = (type) => {
        accountTypeInput.value = type;
        accountTypeChoices.forEach(choice => {
            const active = choice.dataset.accountType === type;
            choice.classList.toggle('is-active', active);
            choice.setAttribute('aria-pressed', String(active));
        });
    };

    choices.forEach((choice) => choice.addEventListener('click', () => choose(choice.dataset.loginChoice)));
    accountTypeChoices.forEach(choice => choice.addEventListener('click', () => chooseAccountType(choice.dataset.accountType)));

    passwordToggle?.addEventListener('click', () => {
        const showing = password.type === 'text';
        password.type = showing ? 'password' : 'text';
        passwordToggle.textContent = showing ? 'Show' : 'Hide';
        passwordToggle.setAttribute('aria-label', showing ? 'Show password' : 'Hide password');
        passwordToggle.setAttribute('aria-pressed', String(!showing));
    });

    registerPasswordToggle?.addEventListener('click', () => {
        const showing = registerPassword.type === 'text';
        registerPassword.type = showing ? 'password' : 'text';
        registerPasswordToggle.textContent = showing ? 'Show' : 'Hide';
        registerPasswordToggle.setAttribute('aria-label', showing ? 'Show password' : 'Hide password');
        registerPasswordToggle.setAttribute('aria-pressed', String(!showing));
    });

    form?.addEventListener('submit', () => {
        if (!form.reportValidity()) return;
        submit.disabled = true;
        submit.setAttribute('aria-busy', 'true');
        if (submitLabel) submitLabel.textContent = 'Signing in…';
    });

    registerForm?.addEventListener('submit', (e) => {
        // Basic validation - HTML5 will handle most of it
        const password = registerForm.querySelector('input[name="password"]');
        const confirmPassword = registerForm.querySelector('input[name="confirmPassword"]');

        if (password && confirmPassword) {
            if (password.value !== confirmPassword.value) {
                e.preventDefault();
                alert('Passwords do not match');
                return false;
            }

            // Basic password strength check
            if (password.value.length < 12) {
                e.preventDefault();
                alert('Password must be at least 12 characters long');
                return false;
            }
        }

        // Disable submit button to prevent double submission
        const submitBtn = registerForm.querySelector('button[type="submit"]');
        if (submitBtn) {
            submitBtn.disabled = true;
            submitBtn.setAttribute('aria-busy', 'true');
            submitBtn.textContent = 'Creating account…';
        }
    });

    const queryMode = new URLSearchParams(window.location.search).get('mode');
    choose(queryMode || 'hospital');
})();
