(() => {
    const terminalStatuses = new Set(['ARRIVED', 'COMPLETED', 'CANCELLED']);
    const activeStatuses = new Set(['REQUESTED', 'DISPATCHED', 'EN_ROUTE']);
    let csrfPromise;

    const html = (value) => String(value ?? '').replace(/[&<>"']/g, (char) => ({
        '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;',
    })[char]);

    async function csrfHeaders() {
        csrfPromise ??= fetch('/api/csrf', { credentials: 'same-origin' }).then(async (response) => {
            if (!response.ok) throw new Error('Could not prepare the secure request. Refresh and try again.');
            const csrf = await response.json();
            return { [csrf.headerName]: csrf.token, 'Content-Type': 'application/json' };
        }).catch((error) => { csrfPromise = null; throw error; });
        return csrfPromise;
    }

    async function api(url, options = {}) {
        const method = (options.method || 'GET').toUpperCase();
        const headers = method === 'GET' ? { Accept: 'application/json' } : await csrfHeaders();
        const response = await fetch(url, {
            ...options,
            method,
            credentials: 'same-origin',
            headers: { ...headers, ...(options.headers || {}) },
        });
        const body = response.status === 204 ? null : await response.json().catch(() => null);
        if (!response.ok) throw new Error(body?.message || `Request failed (${response.status}).`);
        return body;
    }

    function makeMap(elementId) {
        const element = document.getElementById(elementId);
        if (!element) return null;
        if (!window.L) {
            element.textContent = 'Map tiles are unavailable. GPS coordinates are still being recorded.';
            element.classList.add('map-unavailable');
            return null;
        }
        const map = L.map(element, { scrollWheelZoom: true }).setView([20.5937, 78.9629], 5);
        L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', {
            maxZoom: 19,
            attribution: '&copy; OpenStreetMap contributors',
        }).addTo(map);
        map._ambulanceMarkers = L.layerGroup().addTo(map);
        return map;
    }

    function addMapMarker(map, latitude, longitude, kind, label) {
        if (!map || latitude == null || longitude == null) return null;
        const isAmbulance = kind === 'ambulance';
        const symbol = isAmbulance
            ? '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><path d="M3 7h11v11H3zM14 11h4l3 3v4h-7z"/><circle cx="7.5" cy="18" r="2"/><circle cx="18" cy="18" r="2"/><path d="M7 10h3M8.5 8.5v3"/></svg>'
            : '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round"><path d="M12 5v14M5 12h14"/></svg>';
        const icon = L.divIcon({
            className: '',
            html: `<span class="map-marker map-marker--${isAmbulance ? 'ambulance' : 'pickup'}">${symbol}</span>`,
            iconSize: [34, 34],
            iconAnchor: [17, 31],
        });
        const marker = L.marker([latitude, longitude], { icon }).addTo(map._ambulanceMarkers);
        if (label) marker.bindPopup(html(label));
        return marker;
    }

    function paintMap(map, entries, fit = false) {
        if (!map) return;
        map._ambulanceMarkers.clearLayers();
        const points = [];
        entries.forEach((entry) => {
            const pickup = [entry.latitude, entry.longitude];
            addMapMarker(map, entry.latitude, entry.longitude, 'pickup', `Pickup · request #${entry.id || 'new'}`);
            if (entry.latitude != null && entry.longitude != null) points.push(pickup);
            if (entry.ambulanceLatitude != null && entry.ambulanceLongitude != null) {
                const unit = [entry.ambulanceLatitude, entry.ambulanceLongitude];
                addMapMarker(map, ...unit, 'ambulance', `${entry.ambulanceCode || 'Ambulance'} · latest GPS`);
                points.push(unit);
            }
        });
        if (fit && points.length === 1) map.setView(points[0], 15);
        else if (fit && points.length > 1) map.fitBounds(points, { padding: [36, 36], maxZoom: 14 });
        window.setTimeout(() => map.invalidateSize(), 80);
    }

    function describeStatus(status) {
        return ({
            REQUESTED: 'Request received · waiting for a unit',
            DISPATCHED: 'Ambulance assigned · preparing to depart',
            EN_ROUTE: 'Ambulance is on the way',
            ARRIVED: 'Ambulance has arrived',
            COMPLETED: 'Response completed',
            CANCELLED: 'Request cancelled',
        })[status] || status || 'Status unavailable';
    }

    function initRequester() {
        const page = document.querySelector('[data-ambulance-request-page]');
        if (!page) return;
        const button = page.querySelector('[data-location-request]');
        const feedback = page.querySelector('[data-request-feedback]');
        const result = page.querySelector('[data-request-result]');
        const mapPanel = page.querySelector('[data-request-map-panel]');
        const map = makeMap('request-map');

        function message(text, isError = false) {
            feedback.hidden = false;
            feedback.classList.toggle('notice--error', isError);
            feedback.textContent = text;
        }

        button?.addEventListener('click', () => {
            if (!navigator.geolocation) {
                message('This browser cannot share GPS. Please use your local emergency number or ask someone nearby to call.', true);
                return;
            }
            button.disabled = true;
            button.textContent = 'Finding your location…';
            message('Finding your current GPS position. Your browser may ask you to allow location access.');
            navigator.geolocation.getCurrentPosition(async (position) => {
                const coords = position.coords;
                const pickup = { latitude: coords.latitude, longitude: coords.longitude };
                mapPanel.hidden = false;
                paintMap(map, [pickup], true);
                message('Location found. Sending your request to hospital dispatch…');
                const form = page.querySelector('[data-emergency-details]');
                const fields = new FormData(form);
                try {
                    const created = await api('/api/ambulances/requests', {
                        method: 'POST',
                        body: JSON.stringify({
                            ...pickup,
                            accuracyMeters: Number.isFinite(coords.accuracy) ? coords.accuracy : null,
                            contactName: fields.get('contactName') || null,
                            contactPhone: fields.get('contactPhone') || null,
                            emergencyType: fields.get('emergencyType') || null,
                            notes: fields.get('notes') || null,
                        }),
                    });
                    const trackUrl = created.trackingUrl;
                    result.hidden = false;
                    result.innerHTML = `<strong>Request sent · ${html(created.status)}</strong><br>Keep this private link to see dispatch updates:<br><a href="${html(trackUrl)}">Track ambulance status</a>`;
                    message('Your GPS location was sent to hospital dispatch. Keep the tracking link in case you need an update.');
                } catch (error) {
                    message(`${error.message} Your location was found but could not be delivered to dispatch. Please call your local emergency number.`, true);
                    button.disabled = false;
                    button.textContent = 'Try sending request again';
                }
            }, (error) => {
                const explanation = error.code === error.PERMISSION_DENIED
                    ? 'Location permission was denied.'
                    : error.code === error.TIMEOUT ? 'The location lookup timed out.' : 'Your current location is unavailable.';
                message(`${explanation} Allow location access and try again, or use your local emergency number. You do not need to type an address.`, true);
                button.disabled = false;
                button.textContent = 'Try location again';
            }, { enableHighAccuracy: true, timeout: 20000, maximumAge: 0 });
        });
    }

    function initDispatcher() {
        const page = document.querySelector('[data-ambulance-dispatch-page]');
        if (!page) return;
        const map = makeMap('dispatch-map');
        const list = page.querySelector('[data-dispatch-list]');
        const detailTitle = page.querySelector('[data-selected-title]');
        const detailSubtitle = page.querySelector('[data-selected-subtitle]');
        const empty = page.querySelector('[data-dispatch-empty]');
        const controls = page.querySelector('[data-dispatch-controls]');
        const summary = page.querySelector('[data-selected-summary]');
        const form = page.querySelector('[data-dispatch-form]');
        const feedback = page.querySelector('[data-dispatch-feedback]');
        const driverWrap = page.querySelector('[data-driver-link-wrap]');
        const driverLink = page.querySelector('[data-driver-link]');
        let requests = [];
        let selectedId = null;
        let initialMapFit = true;

        const selected = () => requests.find((request) => request.id === selectedId);
        function showRequest(request) {
            if (!request) {
                detailTitle.textContent = 'Select a request';
                detailSubtitle.textContent = 'Request details and unit controls will appear here.';
                empty.hidden = false;
                controls.hidden = true;
                return;
            }
            detailTitle.textContent = `Request #${request.id}`;
            detailSubtitle.textContent = `${request.emergencyType || 'Emergency'} · ${describeStatus(request.status)}`;
            empty.hidden = true;
            controls.hidden = false;
            summary.innerHTML = [
                ['Caller', request.contactName || 'Name not provided'],
                ['Callback', request.contactPhone || 'No number provided'],
                ['Pickup GPS', `${Number(request.latitude).toFixed(5)}, ${Number(request.longitude).toFixed(5)}`],
                ['Notes', request.notes || 'No notes provided'],
                ['Unit', request.ambulanceCode || 'Not assigned'],
                ['Latest GPS', request.locationUpdatedAt ? new Date(request.locationUpdatedAt).toLocaleTimeString() : 'Not shared yet'],
            ].map(([label, value]) => `<div><span>${html(label)}</span><strong>${html(value)}</strong></div>`).join('');
            form.elements.ambulanceCode.value = request.ambulanceCode || '';
            form.elements.driverName.value = request.driverName || '';
            form.elements.driverPhone.value = request.driverPhone || '';
            form.elements.etaMinutes.value = request.etaMinutes ?? '';
            driverLink.href = `/ambulances/driver/${request.id}`;
            driverWrap.hidden = !request.ambulanceCode || terminalStatuses.has(request.status);
            page.querySelectorAll('[data-status-action]').forEach((button) => {
                button.disabled = (terminalStatuses.has(request.status) &&
                    !(button.dataset.statusAction === 'COMPLETED' && request.status === 'ARRIVED')) ||
                    (button.dataset.statusAction === 'ARRIVED' && !['DISPATCHED', 'EN_ROUTE'].includes(request.status)) ||
                    (button.dataset.statusAction === 'COMPLETED' && request.status !== 'ARRIVED');
            });
        }

        function render() {
            list.innerHTML = requests.length ? requests.map((request) => {
                const statusClass = request.status.toLowerCase();
                const when = new Date(request.createdAt).toLocaleString();
                const unit = request.ambulanceCode ? ` · ${request.ambulanceCode}` : '';
                return `<button class="dispatch-request-card${request.id === selectedId ? ' is-selected' : ''}" type="button" data-select-request="${request.id}">
                    <span class="dispatch-request-card__main"><strong>${html(request.emergencyType || 'Emergency request')} · ${html(request.contactName || 'Caller')}</strong><span class="dispatch-request-card__meta">${html(request.contactPhone || 'No callback number')}${html(unit)}<br>${html(when)}</span></span>
                    <span class="dispatch-request-card__side"><span class="dispatch-request-card__id">#${request.id}</span><span class="dispatch-status dispatch-status--${html(statusClass)}">${html(request.status.replaceAll('_', ' '))}</span></span>
                </button>`;
            }).join('') : '<div class="dispatch-empty">No ambulance requests have arrived yet.</div>';
            const active = requests.filter((request) => activeStatuses.has(request.status));
            page.querySelector('[data-open-count]').textContent = String(active.length);
            page.querySelector('[data-dispatched-count]').textContent = String(requests.filter((request) => ['DISPATCHED', 'EN_ROUTE'].includes(request.status)).length);
            page.querySelector('[data-live-count]').textContent = String(requests.filter((request) => request.locationUpdatedAt && Date.now() - new Date(request.locationUpdatedAt).getTime() < 30000).length);
            page.querySelector('[data-total-count]').textContent = String(requests.length);
            page.querySelector('[data-map-status]').textContent = `Updated ${new Date().toLocaleTimeString()}`;
            paintMap(map, active, initialMapFit);
            initialMapFit = false;
            showRequest(selected());
        }

        async function refresh() {
            try {
                requests = await api('/api/ambulances/requests');
                if (selectedId && !requests.some((request) => request.id === selectedId)) selectedId = null;
                render();
            } catch (error) {
                page.querySelector('[data-map-status]').textContent = 'Dispatch connection unavailable';
                list.innerHTML = `<div class="notice notice--error">${html(error.message)} Sign in again or check the hospital database connection.</div>`;
            }
        }

        list.addEventListener('click', (event) => {
            const card = event.target.closest('[data-select-request]');
            if (!card) return;
            selectedId = Number(card.dataset.selectRequest);
            render();
            const request = selected();
            if (map && request) {
                if (request.ambulanceLatitude != null && request.ambulanceLongitude != null) {
                    map.fitBounds([[request.latitude, request.longitude], [request.ambulanceLatitude, request.ambulanceLongitude]], { padding: [40, 40], maxZoom: 14 });
                } else {
                    map.setView([request.latitude, request.longitude], 15);
                }
            }
        });
        form.addEventListener('submit', async (event) => {
            event.preventDefault();
            const request = selected();
            if (!request) return;
            const values = new FormData(form);
            feedback.textContent = 'Saving unit assignment…';
            try {
                await api(`/api/ambulances/requests/${request.id}/dispatch`, {
                    method: 'PATCH',
                    body: JSON.stringify({
                        ambulanceCode: values.get('ambulanceCode'),
                        driverName: values.get('driverName') || null,
                        driverPhone: values.get('driverPhone') || null,
                        etaMinutes: values.get('etaMinutes') ? Number(values.get('etaMinutes')) : null,
                    }),
                });
                feedback.textContent = 'Ambulance assigned. Open the driver page on the ambulance device to begin GPS sharing.';
                await refresh();
            } catch (error) { feedback.textContent = error.message; }
        });
        page.querySelectorAll('[data-status-action]').forEach((button) => button.addEventListener('click', async () => {
            const request = selected();
            if (!request) return;
            feedback.textContent = 'Updating request status…';
            try {
                await api(`/api/ambulances/requests/${request.id}/status`, {
                    method: 'PATCH', body: JSON.stringify({ status: button.dataset.statusAction }),
                });
                feedback.textContent = `Status changed to ${button.dataset.statusAction.replaceAll('_', ' ').toLowerCase()}.`;
                await refresh();
            } catch (error) { feedback.textContent = error.message; }
        }));
        refresh();
        window.setInterval(refresh, 5000);
    }

    function initTracking() {
        const page = document.querySelector('[data-ambulance-tracking-page]');
        if (!page) return;
        const token = page.dataset.trackingToken;
        const map = makeMap('tracking-map');
        let first = true;
        const update = async () => {
            try {
                const tracking = await api(`/api/ambulances/tracking/${encodeURIComponent(token)}`);
                page.querySelector('[data-tracking-status]').textContent = describeStatus(tracking.status);
                const unit = tracking.ambulanceCode ? `Unit ${tracking.ambulanceCode}` : 'Waiting for a unit assignment';
                const eta = tracking.etaMinutes == null ? '' : ` · Initial ETA ${tracking.etaMinutes} min`;
                page.querySelector('[data-tracking-meta]').textContent = `${unit}${eta}`;
                page.querySelector('[data-tracking-updated]').textContent = tracking.locationUpdatedAt
                    ? `GPS ${new Date(tracking.locationUpdatedAt).toLocaleTimeString()}`
                    : `Updated ${new Date(tracking.updatedAt).toLocaleTimeString()}`;
                paintMap(map, [tracking], first);
                first = false;
            } catch (error) {
                page.querySelector('[data-tracking-status]').textContent = 'Tracking link unavailable';
                page.querySelector('[data-tracking-meta]').textContent = error.message;
            }
        };
        update();
        window.setInterval(update, 5000);
    }

    function initDriver() {
        const page = document.querySelector('[data-ambulance-driver-page]');
        if (!page) return;
        const id = page.dataset.requestId;
        const map = makeMap('driver-map');
        const panel = page.querySelector('.panel--driver');
        const state = page.querySelector('[data-driver-state]');
        const message = page.querySelector('[data-driver-message]');
        const feedback = page.querySelector('[data-driver-feedback]');
        const start = page.querySelector('[data-start-location]');
        const stop = page.querySelector('[data-stop-location]');
        let watchId = null;
        let lastSentAt = 0;
        let initialMapFit = true;

        function stopSharing() {
            if (watchId !== null) navigator.geolocation.clearWatch(watchId);
            watchId = null;
            panel.classList.remove('is-sharing');
            state.textContent = 'Location sharing is off';
            message.textContent = 'The hospital will keep the last GPS position received.';
            start.disabled = false;
            stop.disabled = true;
        }

        start.addEventListener('click', () => {
            if (!navigator.geolocation) {
                feedback.textContent = 'This browser does not provide GPS location.';
                return;
            }
            watchId = navigator.geolocation.watchPosition(async (position) => {
                const now = Date.now();
                const fix = { latitude: position.coords.latitude, longitude: position.coords.longitude };
                paintMap(map, [{ id, ...fix, ambulanceLatitude: fix.latitude, ambulanceLongitude: fix.longitude }], initialMapFit);
                initialMapFit = false;
                if (now - lastSentAt < 4000) return;
                lastSentAt = now;
                try {
                    await api(`/api/ambulances/requests/${id}/location`, { method: 'PUT', body: JSON.stringify(fix) });
                    state.textContent = 'Sharing live GPS';
                    message.textContent = `Latest position sent at ${new Date().toLocaleTimeString()}. Keep this page open while responding.`;
                    feedback.textContent = '';
                } catch (error) {
                    feedback.textContent = error.message;
                }
            }, (error) => {
                feedback.textContent = error.code === error.PERMISSION_DENIED
                    ? 'Location permission was denied. Allow GPS access in the browser to share live position.'
                    : 'Could not read a GPS fix. Check device location and try again.';
                stopSharing();
            }, { enableHighAccuracy: true, maximumAge: 3000, timeout: 20000 });
            panel.classList.add('is-sharing');
            state.textContent = 'Waiting for GPS fix…';
            message.textContent = 'Your device will share location while this page stays open.';
            start.disabled = true;
            stop.disabled = false;
        });
        stop.addEventListener('click', stopSharing);
        window.addEventListener('pagehide', stopSharing, { once: true });
    }

    initRequester();
    initDispatcher();
    initTracking();
    initDriver();
})();
