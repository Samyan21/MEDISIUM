/* Registration form JavaScript */
document.addEventListener('DOMContentLoaded', function() {
    // Handle account type selection
    const loginModes = document.querySelectorAll('.login-mode[data-account-type]');
    const accountTypeInput = document.getElementById('accountType');

    loginModes.forEach(button => {
        button.addEventListener('click', function() {
            // Remove active class from all buttons
            loginModes.forEach(btn => btn.classList.remove('is-active'));
            // Add active class to clicked button
            this.classList.add('is-active');
            // Update hidden input
            const accountType = this.getAttribute('data-account-type');
            accountTypeInput.value = accountType;
        });
    });

    // Password toggle functionality
    const passwordToggles = document.querySelectorAll('[data-toggle-password]');
    passwordToggles.forEach(toggle => {
        toggle.addEventListener('click', function() {
            const targetId = this.getAttribute('aria-controls') ||
                            this.previousElementSibling.id ||
                            this.parentElement.querySelector('input[type="password"]').id;
            const passwordInput = document.getElementById(targetId);

            if (passwordInput.type === 'password') {
                passwordInput.type = 'text';
                this.setAttribute('aria-pressed', 'true');
                this.textContent = 'Hide';
            } else {
                passwordInput.type = 'password';
                this.setAttribute('aria-pressed', 'false');
                this.textContent = 'Show';
            }
        });
    });

    // Form validation
    const forms = document.querySelectorAll('.login-form');
    forms.forEach(form => {
        form.addEventListener('submit', function(e) {
            // Basic validation - HTML5 will handle most of it
            const password = this.querySelector('input[name="password"]');
            const confirmPassword = this.querySelector('input[name="confirmPassword"]');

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
        });
    });
});
