(() => {
    const body = document.body;
    body.classList.add('js-enhanced');

    const toggle = document.querySelector('[data-sidebar-toggle]');
    const closeTargets = document.querySelectorAll('[data-sidebar-close], .app-nav__link');
    toggle?.addEventListener('click', () => {
        const open = body.classList.toggle('sidebar-open');
        toggle.setAttribute('aria-expanded', String(open));
    });
    closeTargets.forEach((target) => target.addEventListener('click', () => {
        body.classList.remove('sidebar-open');
        toggle?.setAttribute('aria-expanded', 'false');
    }));
    document.addEventListener('keydown', (event) => {
        if (event.key === 'Escape') {
            body.classList.remove('sidebar-open');
            toggle?.setAttribute('aria-expanded', 'false');
        }
    });

    const clock = document.querySelector('[data-live-clock]');
    const updateClock = () => {
        if (clock) clock.textContent = new Intl.DateTimeFormat(undefined, { hour: '2-digit', minute: '2-digit' }).format(new Date());
    };
    updateClock();
    if (clock) window.setInterval(updateClock, 30_000);

    const progress = document.querySelector('.scroll-progress');
    const backToTop = document.querySelector('.scroll-top');
    const updateScrollUi = () => {
        const range = document.documentElement.scrollHeight - window.innerHeight;
        if (progress) progress.style.transform = `scaleX(${range > 0 ? window.scrollY / range : 0})`;
        backToTop?.classList.toggle('is-visible', window.scrollY > 420);
    };
    window.addEventListener('scroll', updateScrollUi, { passive: true });
    window.addEventListener('resize', updateScrollUi, { passive: true });
    updateScrollUi();
    backToTop?.addEventListener('click', () => window.scrollTo({ top: 0, behavior: 'smooth' }));

    let revealObserver = null;
    if ('IntersectionObserver' in window) {
        revealObserver = new IntersectionObserver((entries, currentObserver) => {
            entries.forEach((entry) => {
                if (entry.isIntersecting) {
                    entry.target.classList.add('is-visible');
                    currentObserver.unobserve(entry.target);
                }
            });
        }, { threshold: 0.08 });
    }
    const observeReveals = (scope = document) => {
        const nodes = scope.querySelectorAll('.reveal:not(.is-visible)');
        if (revealObserver) nodes.forEach((node) => revealObserver.observe(node));
        else nodes.forEach((node) => node.classList.add('is-visible'));
    };
    observeReveals();

    document.addEventListener('input', (event) => {
        const search = event.target.closest('[data-table-search]');
        if (!search) return;
        const table = document.querySelector(search.dataset.tableSearch);
        const rows = table?.querySelectorAll('tbody tr[data-row]') ?? [];
        const query = search.value.trim().toLocaleLowerCase();
        rows.forEach((row) => { row.hidden = !row.textContent.toLocaleLowerCase().includes(query); });
    });

    document.querySelectorAll('[data-bill-total]').forEach((form) => {
        const inputs = [...form.querySelectorAll('[data-bill-charge]')];
        const output = form.querySelector('[data-bill-total-value]');
        const updateTotal = () => {
            const cents = inputs.reduce((sum, input) => sum + Math.round((Number.parseFloat(input.value) || 0) * 100), 0);
            if (output) output.textContent = new Intl.NumberFormat('en-IN', { style: 'currency', currency: 'INR', minimumFractionDigits: 2, maximumFractionDigits: 2 }).format(cents / 100);
        };
        inputs.forEach((input) => input.addEventListener('input', updateTotal));
        updateTotal();
    });

    // The static preview is a database-free tour of the same visual system used by Thymeleaf.
    const previewRoot = document.querySelector('[data-preview-root]');
    if (previewRoot) initPreview(previewRoot);

    function initPreview(root) {
        const modules = {
            patients: {
                title: 'Patients', desc: 'A clear, secure view of every patient profile in your care.', singular: 'patient', fields: ['Full name', 'Age', 'Gender', 'Blood group', 'Phone', 'Email', 'Address'],
                columns: ['ID', 'Patient', 'Age', 'Gender', 'Blood group', 'Phone', 'Email', 'Actions'],
                rows: [['PT-0248', 'Monica Desai', '42', 'Female', 'B+', '+91 98765 41028', 'monica.d@example.com'], ['PT-0247', 'Arjun Nair', '35', 'Male', 'O+', '+91 98765 38106', 'arjun.n@example.com'], ['PT-0246', 'Rhea Shah', '28', 'Female', 'AB+', '+91 98765 22914', 'rhea.s@example.com']],
            },
            doctors: {
                title: 'Doctors', desc: 'Manage clinician profiles, specialties and availability.', singular: 'doctor', fields: ['Full name', 'Specialization', 'Phone', 'Email', 'Department', 'Available days', 'Consultation duration', 'Status'],
                columns: ['ID', 'Doctor', 'Specialization', 'Department', 'Available days', 'Duration', 'Status', 'Actions'],
                rows: [['DR-018', 'Dr. Kavita Rao', 'Cardiology', 'Cardiology', 'Mon · Wed · Fri', '30 min', 'Available'], ['DR-017', 'Dr. Ayaan Mehta', 'Neurology', 'Neurology', 'Tue · Thu · Sat', '45 min', 'Available'], ['DR-016', 'Dr. Mira Kapoor', 'Pediatrics', 'Pediatrics', 'Mon · Tue · Thu', '30 min', 'Unavailable']],
            },
            departments: {
                title: 'Departments', desc: 'Keep hospital services, contacts and locations organized.', singular: 'department', fields: ['Department name', 'Location', 'Contact number', 'Status', 'Description'],
                columns: ['ID', 'Department', 'Description', 'Location', 'Contact', 'Status', 'Actions'],
                rows: [['DP-08', 'Cardiology', 'Heart and vascular care', 'Block A · Level 2', '+91 22 4100 2800', 'Active'], ['DP-07', 'Neurology', 'Brain and nervous system', 'Block B · Level 3', '+91 22 4100 2700', 'Active'], ['DP-06', 'Pediatrics', 'Care for infants and children', 'Block A · Level 1', '+91 22 4100 2600', 'Active']],
            },
            appointments: {
                title: 'Appointments', desc: 'Coordinate visits, clinician schedules and patient flow.', singular: 'appointment', fields: ['Patient', 'Doctor', 'Appointment date', 'Appointment time', 'Reason for visit', 'Priority', 'Status'],
                columns: ['Visit', 'Patient', 'Doctor', 'Date & time', 'Priority', 'Status', 'Queue', 'Actions'],
                rows: [['AP-0932', 'Monica Desai', 'Dr. Kavita Rao', 'Today · 10:30 AM', 'Routine', 'Scheduled', '01'], ['AP-0931', 'Arjun Nair', 'Dr. Ayaan Mehta', 'Today · 11:15 AM', 'Urgent', 'In progress', '02'], ['AP-0930', 'Rhea Shah', 'Dr. Mira Kapoor', 'Today · 01:00 PM', 'Routine', 'Scheduled', '03']],
            },
            ambulances: {
                title: 'Ambulance dispatch', desc: 'A one-tap location request and a live view of assigned ambulance units.', singular: 'ambulance request', fields: [],
                columns: ['Request', 'Pickup', 'Ambulance', 'Latest GPS', 'ETA', 'Status'],
                rows: [['ER-2041', 'GPS pickup · 19.0760, 72.8777', 'MED-04', 'Just now', '8 min', 'En route'], ['ER-2040', 'GPS pickup · 19.0821, 72.8814', 'Not assigned', '—', '—', 'Requested'], ['ER-2039', 'GPS pickup · 19.0623, 72.8692', 'MED-02', '1 min ago', 'Arrived', 'Arrived']],
            },
            records: {
                title: 'Medical records', desc: 'Keep visit notes and treatment history easy to review.', singular: 'medical record', fields: ['Patient', 'Doctor', 'Appointment', 'Diagnosis', 'Symptoms', 'Treatment', 'Notes'],
                columns: ['Record', 'Patient', 'Doctor', 'Diagnosis', 'Symptoms', 'Treatment', 'Actions'],
                rows: [['MR-0604', 'Monica Desai', 'Dr. Kavita Rao', 'Hypertension', 'Headache, fatigue', 'Lifestyle review; follow-up in 30 days'], ['MR-0603', 'Arjun Nair', 'Dr. Ayaan Mehta', 'Migraine', 'Recurring headache', 'Medication plan and hydration guidance'], ['MR-0602', 'Rhea Shah', 'Dr. Mira Kapoor', 'Seasonal allergy', 'Sneezing, congestion', 'Antihistamine as directed']],
            },
            prescriptions: {
                title: 'Prescriptions', desc: 'Review prescribed medication and dosage instructions.', singular: 'prescription', fields: ['Patient', 'Doctor', 'Appointment', 'Medicine name', 'Dosage', 'Frequency', 'Duration', 'Instructions'],
                columns: ['Prescription', 'Patient', 'Doctor', 'Medicine', 'Dosage', 'Frequency', 'Duration', 'Instructions', 'Actions'],
                rows: [['RX-0318', 'Monica Desai', 'Dr. Kavita Rao', 'Amlodipine', '5 mg', 'Once daily', '30 days', 'Take after breakfast'], ['RX-0317', 'Arjun Nair', 'Dr. Ayaan Mehta', 'Sumatriptan', '50 mg', 'As needed', '7 days', 'Use at onset of symptoms'], ['RX-0316', 'Rhea Shah', 'Dr. Mira Kapoor', 'Cetirizine', '10 mg', 'Once daily', '5 days', 'Take in the evening']],
            },
            billing: {
                title: 'Billing', desc: 'Create, review and track patient bills and payments.', singular: 'bill', fields: ['Patient', 'Appointment', 'Consultation fee', 'Medicine charges', 'Other charges', 'Payment status', 'Payment method'],
                columns: ['Invoice', 'Patient', 'Visit', 'Consultation', 'Medication', 'Total', 'Payment', 'Actions'],
                rows: [['INV-1288', 'Monica Desai', 'AP-0932', '₹ 1,200', '₹ 360', '₹ 1,560', 'Paid'], ['INV-1287', 'Arjun Nair', 'AP-0931', '₹ 1,500', '₹ 450', '₹ 1,950', 'Pending'], ['INV-1286', 'Rhea Shah', 'AP-0930', '₹ 900', '₹ 215', '₹ 1,115', 'Partially paid']],
            },
        };
        const navLinks = [...document.querySelectorAll('[data-preview-page]')];
        const escapeHtml = (value) => String(value).replace(/[&<>"']/g, (char) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' })[char]);
        const badge = (value) => `<span class="status-badge">${escapeHtml(value)}</span>`;

        function heading(title, desc, action) {
            return `<header class="page-heading reveal"><div><p class="eyebrow">CARE OPERATIONS</p><h1>${title}</h1><p>${desc}</p></div>${action ? `<div class="heading-actions"><a class="button button-primary" href="#preview-form">${icon('plus')}${action}</a></div>` : ''}</header>`;
        }
        function icon(name) {
            const paths = {
                plus: '<path d="M12 5v14M5 12h14"/>', search: '<circle cx="11" cy="11" r="7"/><path d="m20 20-4-4"/>',
                arrow: '<path d="m6 15 6-6 6 6"/>', calendar: '<rect x="3" y="4" width="18" height="17" rx="3"/><path d="M16 2v4M8 2v4M3 10h18"/>',
                users: '<path d="M16 21v-2a4 4 0 0 0-4-4H8a4 4 0 0 0-4 4v2M10 11a4 4 0 1 0 0-8 4 4 0 0 0 0 8ZM20 8v6M23 11h-6"/>',
                doctor: '<path d="M8 3H5a2 2 0 0 0-2 2v4a7 7 0 0 0 14 0V5a2 2 0 0 0-2-2h-3M10 16v2a3 3 0 0 0 3 3h4a3 3 0 0 0 3-3v-1M8 3v4M12 3v4"/>',
                building: '<path d="M3 21h18M5 21V5l7-3 7 3v16M9 9h.01M15 9h.01M9 13h.01M15 13h.01M10 21v-4h4v4"/>',
                file: '<path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z"/><path d="M14 2v6h6M8 13h8M8 17h8"/>',
                rx: '<path d="m10 14 4-4M8 16l-2 2a4 4 0 0 1-6-6l5-5a4 4 0 0 1 6 0M16 8l2-2a4 4 0 1 1 6 6l-5 5a4 4 0 0 1-6 0" transform="translate(1 1) scale(.92)"/>',
                bill: '<path d="M4 3h16v18l-4-2-4 2-4-2-4 2zM8 8h8M8 12h8M8 16h3"/>',
                clock: '<circle cx="12" cy="12" r="9"/><path d="M12 7v5l3 2"/>',
                spark: '<path d="m12 3 1.9 5.8L20 11l-6.1 2.2L12 19l-1.9-5.8L4 11l6.1-2.2zM19 15l1 2 2 1-2 1-1 2-1-2-2-1 2-1z"/>',
                ambulance: '<path d="M3 7h11v11H3zM14 11h4l3 3v4h-7z"/><circle cx="7.5" cy="18" r="2"/><circle cx="18" cy="18" r="2"/><path d="M7 10h3M8.5 8.5v3"/>',
            };
            return `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">${paths[name] || paths.file}</svg>`;
        }

        function dashboard() {
            const counts = Object.fromEntries(Object.entries(modules).map(([key, value]) => [key, value.rows.length]));
            const quick = [['patients', 'users', 'Patient registry'], ['doctors', 'doctor', 'Care team'], ['appointments', 'calendar', 'Scheduling'], ['ambulances', 'ambulance', 'Emergency dispatch'], ['departments', 'building', 'Services'], ['records', 'file', 'Clinical notes'], ['prescriptions', 'rx', 'Medication'], ['billing', 'bill', 'Payments']];
            return `<section class="dashboard-hero reveal"><div class="dashboard-hero__content"><p class="eyebrow">MEDISIUM · HOSPITAL WORKSPACE</p><h1>Care coordination,<br>made clearer.</h1><p>A calmer way to stay on top of daily hospital operations, patient journeys and care teams.</p><a class="button" href="#appointments" data-preview-link="appointments">${icon('calendar')}Open appointment schedule</a><a class="button button-emergency" href="#ambulances" data-preview-link="ambulances">${icon('ambulance')}Ambulance dispatch</a></div><div class="dashboard-hero__side"><div class="hero-side-note"><span class="hero-side-note__icon">${icon('spark')}</span><span><strong>One connected workspace</strong><span>Clinical and operational tools</span></span></div></div></section>
            <section class="stats" aria-label="Hospital overview">
              ${[['patients','Patients','users',''],['doctors','Doctors','doctor','stat-card--blue'],['appointments','Appointments','calendar','stat-card--amber'],['departments','Departments','building','stat-card--violet']].map(([key,label,ic,variant],i)=>`<article class="stat-card reveal reveal-delay-${i%3} ${variant}"><div class="stat-card__top"><h3>${label}</h3><span class="stat-card__icon">${icon(ic)}</span></div><strong class="stat-card__number">${counts[key]}</strong><span class="stat-card__hint">Sample records in this preview</span></article>`).join('')}
            </section>
            <div class="dashboard-grid"><section class="panel reveal"><div class="panel-head"><div><span class="panel-kicker">GET AROUND</span><h2>Workspace shortcuts</h2><p>Jump straight into the next task.</p></div><span class="count-label">8 modules</span></div><div class="quick-links">${quick.map(([key,ic,sub])=>`<a href="#${key}" data-preview-link="${key}" class="quick-link"><span class="quick-link__icon">${icon(ic)}</span><span><strong>${modules[key].title}</strong><span>${sub}</span></span></a>`).join('')}</div></section>
            <section class="panel reveal reveal-delay-1"><div class="panel-head"><div><span class="panel-kicker">TODAY'S FLOW</span><h2>Keep care moving</h2></div><span class="count-label">Preview mode</span></div><div class="workflow-list"><div class="workflow-item"><span class="workflow-item__icon">${icon('calendar')}</span><span><strong>Plan the day</strong><span>Review appointments and available clinicians.</span></span></div><div class="workflow-item"><span class="workflow-item__icon">${icon('file')}</span><span><strong>Document each visit</strong><span>Keep notes, prescriptions and follow-ups together.</span></span></div><div class="workflow-item"><span class="workflow-item__icon">${icon('bill')}</span><span><strong>Close the loop</strong><span>Keep billing connected to the patient visit.</span></span></div></div></section></div>
            <section class="appointments-section panel panel--flush reveal">${tableMarkup(modules.appointments, 'appointments', true)}</section>`;
        }
        function tableMarkup(module, key, dashboardTable = false) {
            const columns = dashboardTable ? ['Visit', 'Patient', 'Doctor', 'Date & time', 'Priority', 'Status'] : module.columns;
            const rows = dashboardTable ? module.rows.slice(0, 3).map((row) => [row[0],row[1],row[2],row[3],row[4],row[5]]) : module.rows;
            return `<div class="table-toolbar"><div class="table-toolbar__title"><h2>${dashboardTable ? 'Upcoming appointments' : module.title + ' directory'}</h2><p>${rows.length} sample ${module.singular}${rows.length === 1 ? '' : 's'}</p></div><label class="table-search">${icon('search')}<input type="search" aria-label="Search ${module.title.toLowerCase()}" placeholder="Search ${module.title.toLowerCase()}…" data-table-search="#preview-table-${key}"></label></div><div class="table-wrap"><table id="preview-table-${key}"><thead><tr>${columns.map((col)=>`<th>${escapeHtml(col)}</th>`).join('')}</tr></thead><tbody>${rows.map((row)=>`<tr data-row>${row.map((cell,j)=>`<td>${j===0?`<span class="table-id">${escapeHtml(cell)}</span>`:/^(available|unavailable|active|inactive|paid|pending|partially paid|scheduled|in progress|cancelled|normal|urgent|emergency)$/i.test(String(cell))?badge(cell):escapeHtml(cell)}</td>`).join('')}${dashboardTable?'':`<td><div class="table-actions"><button type="button" class="button-link">Edit</button><button type="button" class="button-danger">More</button></div></td>`}</tr>`).join('')}</tbody></table></div>`;
        }
        function modulePage(key) {
            if (key === 'ambulances') return ambulancePage();
            const module = modules[key];
            const fields = module.fields.map((field,index)=>{
                const isLong = ['Address','Description','Instructions','Notes','Treatment'].includes(field);
                let choices = [];
                if (field === 'Gender') choices = ['Male','Female','Other'];
                else if (field === 'Blood group') choices = ['A+','A−','B+','B−','AB+','AB−','O+','O−'];
                else if (field === 'Priority') choices = ['Normal','Urgent','Emergency'];
                else if (field === 'Payment status') choices = ['Pending','Paid','Partially paid'];
                else if (field === 'Payment method') choices = ['Cash','Card','UPI','Insurance'];
                else if (field === 'Status' && key === 'appointments') choices = ['Scheduled','Completed','Cancelled'];
                else if (field === 'Status' && key === 'doctors') choices = ['Available','Unavailable'];
                else if (field === 'Status') choices = ['Active','Inactive'];
                const control = choices.length ? `<select id="preview-field-${index}"><option value="">Select ${field.toLowerCase()}</option>${choices.map((choice)=>`<option>${escapeHtml(choice)}</option>`).join('')}</select>` : isLong ? `<textarea id="preview-field-${index}" placeholder="Add ${field.toLowerCase()}…"></textarea>` : `<input id="preview-field-${index}" placeholder="Enter ${field.toLowerCase()}…">`;
                return `<div class="field ${isLong ? 'full' : ''}"><label for="preview-field-${index}">${field}</label>${control}</div>`;
            }).join('');
            return `${heading(module.title,module.desc,'Add '+module.singular)}<section class="panel reveal" id="preview-form"><div class="panel-head"><div><span class="panel-kicker">NEW ENTRY</span><h2>Add ${module.singular}</h2><p>Fields are shown for visual preview only.</p></div><span class="count-label">Preview form</span></div><form class="form-grid preview-form" data-preview-form>${fields}<div class="field full"><div class="form-actions"><button type="submit">${icon('plus')}Save ${module.singular}</button><p class="form-note">Sample preview · changes are not saved</p></div></div></form></section><section class="panel panel--flush reveal">${tableMarkup(module,key)}</section>`;
        }
        function ambulancePage() {
            const rows = modules.ambulances.rows;
            return `${heading('Ambulance dispatch','One-tap GPS requests and hospital-side ambulance tracking.')}
                <section class="emergency-hero reveal"><div class="emergency-hero__copy"><span class="emergency-pulse"></span><span class="panel-kicker">FAST LOCATION SHARING</span><h2>Need urgent transport?</h2><p>In the connected app, the requester taps once and shares the phone's GPS location—no address typing required.</p><button class="button button-emergency button-emergency--large" type="button" data-preview-request>Preview one-tap request</button><p class="emergency-hint">Preview only: this page does not contact emergency services or dispatch a real ambulance.</p><div class="notice preview-feedback" data-preview-feedback hidden></div></div><div class="emergency-details"><div class="panel-head"><div><span class="panel-kicker">DISPATCH SNAPSHOT</span><h2>Live response board</h2><p>Sample records shown in this UI preview.</p></div><span class="count-label"><span class="live-dot"></span> Sample feed</span></div><div class="preview-map"><span class="preview-map__road preview-map__road--a"></span><span class="preview-map__road preview-map__road--b"></span><span class="preview-map__road preview-map__road--c"></span><span class="preview-map__pin preview-map__pin--pickup">+</span><span class="preview-map__pin preview-map__pin--unit">✚</span><span class="preview-map__label">Pickup</span><span class="preview-map__unit-label">MED-04 · 8 min</span></div><div class="map-legend"><span><i class="legend-dot legend-dot--pickup"></i>Pickup request</span><span><i class="legend-dot legend-dot--unit"></i>Ambulance GPS</span></div></div></section>
                <section class="panel panel--flush reveal">${tableMarkup(modules.ambulances,'ambulances')}</section>
                <section class="panel reveal"><div class="panel-head"><div><span class="panel-kicker">HOW LIVE TRACKING WORKS</span><h2>Request → dispatch → GPS updates</h2><p>The hospital board refreshes incoming requests and positions as the assigned ambulance device reports its location.</p></div></div><div class="workflow-list"><div class="workflow-item"><span class="workflow-item__icon">01</span><span><strong>Requester shares GPS</strong><span>The browser asks for location permission and sends coordinates with a one-tap request.</span></span></div><div class="workflow-item"><span class="workflow-item__icon">02</span><span><strong>Hospital assigns a unit</strong><span>Dispatch staff select the request and enter the ambulance call sign and ETA.</span></span></div><div class="workflow-item"><span class="workflow-item__icon">03</span><span><strong>Driver starts sharing</strong><span>The ambulance phone streams current GPS while the driver page remains open.</span></span></div></div></section>`;
        }
        function render(key, updateHash = true) {
            const active = modules[key] ? key : 'dashboard';
            navLinks.forEach((link)=>{ const selected=link.dataset.previewPage===active || (active==='dashboard'&&link.dataset.previewPage==='dashboard'); link.classList.toggle('is-active', selected); if(selected) link.setAttribute('aria-current','page'); else link.removeAttribute('aria-current'); });
            root.innerHTML = active==='dashboard' ? dashboard() : modulePage(active);
            root.querySelectorAll('[data-preview-link]').forEach((link)=>link.addEventListener('click',(event)=>{ event.preventDefault(); render(link.dataset.previewLink); window.scrollTo({top:0,behavior:'smooth'}); }));
            if (updateHash) history.replaceState(null,'',active==='dashboard'?'#dashboard':`#${active}`);
            observeReveals(root);
            document.querySelector('.scroll-progress') && (document.querySelector('.scroll-progress').style.transform = 'scaleX(0)');
        }
        navLinks.forEach((link)=>link.addEventListener('click',(event)=>{ event.preventDefault(); render(link.dataset.previewPage); body.classList.remove('sidebar-open'); window.scrollTo({top:0,behavior:'smooth'}); }));
        root.addEventListener('submit',(event)=>{ if(event.target.matches('[data-preview-form]')) { event.preventDefault(); const form=event.target; let message=form.querySelector('.preview-feedback'); if(!message){ message=document.createElement('p'); message.className='notice preview-feedback'; form.prepend(message); } message.textContent='This is a visual preview. Entries are not saved here.'; } });
        root.addEventListener('click',(event)=>{ if(event.target.closest('[data-preview-request]')) { const feedback=root.querySelector('[data-preview-feedback]'); feedback.hidden=false; feedback.textContent='Preview only. The connected ambulance request page uses browser GPS permission and submits to the MediSium backend.'; } });
        window.addEventListener('hashchange',()=>render(location.hash.slice(1),false));
        render(location.hash.slice(1)||'dashboard',false);
    }
})();
