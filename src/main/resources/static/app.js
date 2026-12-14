const tg = window.Telegram?.WebApp;
const EMAIL_REGEX = /^\d{6}@astanait\.edu\.kz$/;
const FULL_NAME_REGEX = /^[\p{L}][\p{L}'’\- ]{3,118}[\p{L}]$/u;
const GROUP_REGEX = /^[A-Z]{2,6}-\d{3,4}[A-Z]?$/;
const BASE_PATH = window.location.pathname.endsWith('/')
    ? window.location.pathname.slice(0, -1)
    : window.location.pathname.replace(/\/[^/]*$/, '');

const state = {
    supportTelegram: '@aitusa_support',
    verifiedEmail: null,
    resendTimer: null,
    resendLeft: 0,
    currentTicket: null,
    scannerOpen: false,
    scannerToken: sessionStorage.getItem('wb_scanner_token') || '',
    lastScanned: null,
    lastUserView: 'viewLoading'
};

const $ = (id) => document.getElementById(id);

function initTelegram() {
    if (!tg) return;
    tg.ready();
    tg.expand();
    tg.setHeaderColor?.('#070e1f');
    tg.setBackgroundColor?.('#070e1f');
}

function haptic(type = 'light') {
    try {
        if (type === 'success' || type === 'error' || type === 'warning') {
            tg?.HapticFeedback?.notificationOccurred?.(type);
        } else {
            tg?.HapticFeedback?.impactOccurred?.(type);
        }
    } catch { /* ignore */ }
}

function supportUrl(handle) {
    const clean = (handle || state.supportTelegram || '@aitusa_support').replace(/^@/, '');
    return `https://t.me/${clean}`;
}

function updateSupportLinks(handle) {
    if (handle) state.supportTelegram = handle;
    const url = supportUrl(state.supportTelegram);
    const label = state.supportTelegram.startsWith('@') ? state.supportTelegram : `@${state.supportTelegram}`;

    $('footerSupportLink').textContent = label;
    $('footerSupportLink').href = url;
    $('btnBanSupport').textContent = `Написать в Telegram (${label})`;
    $('btnBanSupport').href = url;
    $('alertSupportLink').textContent = `Вопросы? Написать в поддержку (${label})`;
    $('alertSupportLink').href = url;

    for (const id of ['footerSupportLink', 'btnBanSupport', 'alertSupportLink']) {
        $(id).onclick = (e) => {
            if (tg?.openTelegramLink) {
                e.preventDefault();
                tg.openTelegramLink(url);
            }
        };
    }
}

function showAlert(message, { ok = false, support = null } = {}) {
    if (support) updateSupportLinks(support);
    const box = $('alertBox');
    box.classList.remove('hidden', 'alert-ok');
    if (ok) box.classList.add('alert-ok');
    $('alertText').textContent = message;
    $('alertSupportLink').classList.toggle('hidden', ok);
}

function hideAlert() {
    $('alertBox').classList.add('hidden');
}

function showView(viewId) {
    for (const id of ['viewLoading', 'viewRegister', 'viewTicket', 'viewBanned', 'viewScanner']) {
        $(id).classList.toggle('hidden', id !== viewId);
    }
    if (viewId !== 'viewScanner') {
        state.lastUserView = viewId;
    }
    state.scannerOpen = viewId === 'viewScanner';
    $('btnToggleScanner').classList.toggle('active', state.scannerOpen);
    $('btnToggleScanner').querySelector('span').textContent = state.scannerOpen ? 'Назад' : 'Сканер';
}

function buildAuthHeaders(extra = {}) {
    const headers = { 'Content-Type': 'application/json', ...extra };
    if (tg?.initData) {
        headers['X-Telegram-Init-Data'] = tg.initData;
    } else {
        const devId = new URLSearchParams(window.location.search).get('dev_tg_id');
        if (devId) headers['X-Dev-Telegram-Id'] = devId;
    }
    return headers;
}

async function apiFetch(url, options = {}) {
    const fullUrl = url.startsWith('/') ? `${BASE_PATH}${url}` : url;
    const res = await fetch(fullUrl, {
        ...options,
        headers: buildAuthHeaders(options.headers || {})
    });
    const text = await res.text();
    let data = null;
    try { data = text ? JSON.parse(text) : null; } catch { /* ignore */ }

    if (!res.ok) {
        const err = new Error(data?.message || `Ошибка сервера (${res.status})`);
        err.code = data?.code || 'HTTP_ERROR';
        err.supportTelegram = data?.supportTelegram;
        throw err;
    }
    return data;
}

function formatTime(iso) {
    if (!iso) return '';
    return new Date(iso).toLocaleTimeString('ru-RU', { hour: '2-digit', minute: '2-digit' });
}

function renderTicket(reg) {
    state.currentTicket = reg;
    $('ticketQrImg').src = reg.qrImageDataUrl;
    $('ticketQrCode').textContent = reg.qrToken;
    $('ticketName').textContent = reg.fullName;
    $('ticketGroup').textContent = reg.studentGroup;
    $('ticketEmail').textContent = reg.email;

    const pill = $('ticketStatusPill');
    if (reg.checkedIn) {
        pill.textContent = `Вход отмечен · ${formatTime(reg.checkedInAt)}`;
        pill.className = 'pill pill-gold';
    } else {
        pill.textContent = 'Билет активен';
        pill.className = 'pill pill-ok';
    }
    showView('viewTicket');
}

function startResendCooldown(seconds) {
    clearInterval(state.resendTimer);
    state.resendLeft = seconds;
    const btn = $('btnResendCode');

    const tick = () => {
        if (state.resendLeft <= 0) {
            clearInterval(state.resendTimer);
            btn.disabled = false;
            btn.textContent = 'Повторная отправка';
            return;
        }
        btn.disabled = true;
        btn.textContent = `Повторно через ${state.resendLeft} с`;
        state.resendLeft -= 1;
    };

    tick();
    state.resendTimer = setInterval(tick, 1000);
}

async function handleSendCode(isResend = false) {
    hideAlert();
    const email = $('inputEmail').value.trim().toLowerCase();
    if (!EMAIL_REGEX.test(email)) {
        haptic('error');
        showAlert('Введите почту строго формата 6 цифр + @astanait.edu.kz (например, 254298@astanait.edu.kz).');
        return;
    }

    const triggerBtn = isResend ? $('btnResendCode') : $('btnSendCode');
    triggerBtn.disabled = true;
    try {
        const res = await apiFetch('/api/email/send-code', {
            method: 'POST',
            body: JSON.stringify({ email })
        });
        $('inputEmail').value = res.email;
        $('otpSection').classList.remove('hidden');
        $('inputOtp').value = '';
        $('inputOtp').focus();
        startResendCooldown(res.cooldownSeconds || 60);
        haptic('success');
        showAlert(`Код отправлен на ${res.email}. Действует ${res.expiresInMinutes} мин.`, { ok: true });
    } catch (e) {
        haptic('error');
        showAlert(e.message, { support: e.supportTelegram });
        triggerBtn.disabled = false;
    } finally {
        if (!isResend && !state.verifiedEmail) {
            $('btnSendCode').disabled = false;
        }
    }
}

async function handleVerifyCode() {
    hideAlert();
    const email = $('inputEmail').value.trim().toLowerCase();
    const code = $('inputOtp').value.trim();
    if (!/^\d{6}$/.test(code)) {
        haptic('error');
        showAlert('Введите ровно 6 цифр кода из письма.');
        return;
    }

    $('btnVerifyCode').disabled = true;
    try {
        const res = await apiFetch('/api/email/verify-code', {
            method: 'POST',
            body: JSON.stringify({ email, code })
        });
        state.verifiedEmail = res.email;
        clearInterval(state.resendTimer);
        $('inputEmail').disabled = true;
        $('btnSendCode').classList.add('hidden');
        $('otpSection').classList.add('hidden');
        $('emailVerifiedBadge').classList.remove('hidden');
        $('stepDetails').classList.remove('step-locked');
        $('btnRegister').disabled = false;
        haptic('success');
        showAlert('Почта подтверждена! Теперь укажите ФИО и группу.', { ok: true });
        $('inputFullName').focus();
    } catch (e) {
        haptic('error');
        showAlert(e.message, { support: e.supportTelegram });
    } finally {
        $('btnVerifyCode').disabled = false;
    }
}

function setFieldError(inputId, errId, message) {
    const input = $(inputId);
    const err = $(errId);
    if (message) {
        input.classList.add('input-error');
        err.textContent = message;
        err.classList.remove('hidden');
    } else {
        input.classList.remove('input-error');
        err.textContent = '';
        err.classList.add('hidden');
    }
}

function validateRegistrationFields() {
    const rawName = $('inputFullName').value.trim().replace(/\s+/g, ' ');
    const rawGroup = $('inputGroup').value
        .trim()
        .replace(/[–—]/g, '-')
        .replace(/\s+/g, '-')
        .toUpperCase();

    let nameError = '';
    if (!rawName) {
        nameError = 'Заполните ФИО (например, Иванов Иван Иванович).';
    } else if (rawName.split(' ').length < 2) {
        nameError = 'Укажите минимум фамилию и имя через пробел.';
    } else if (rawName.length < 5 || !FULL_NAME_REGEX.test(rawName)) {
        nameError = 'ФИО должно содержать только буквы, пробелы или дефис (без цифр и символов).';
    }

    let groupError = '';
    if (!rawGroup) {
        groupError = 'Заполните учебную группу (например, SE-2301).';
    } else if (!GROUP_REGEX.test(rawGroup)) {
        groupError = 'Укажите группу в формате AITU латиницей, например SE-2301 или BDA-2402.';
    }

    setFieldError('inputFullName', 'errFullName', nameError);
    setFieldError('inputGroup', 'errGroup', groupError);

    if (nameError || groupError) {
        const firstInput = nameError ? $('inputFullName') : $('inputGroup');
        firstInput.focus();
        const combined = [nameError, groupError].filter(Boolean).join(' ');
        return { ok: false, error: combined };
    }

    $('inputFullName').value = rawName;
    $('inputGroup').value = rawGroup;
    return { ok: true, fullName: rawName, studentGroup: rawGroup };
}

async function handleRegister(e) {
    e.preventDefault();
    hideAlert();
    if (!state.verifiedEmail) {
        showAlert('Сначала подтвердите корпоративную почту.');
        return;
    }

    const check = validateRegistrationFields();
    if (!check.ok) {
        haptic('error');
        showAlert(check.error);
        return;
    }

    $('btnRegister').disabled = true;
    try {
        const reg = await apiFetch('/api/registrations', {
            method: 'POST',
            body: JSON.stringify({
                email: state.verifiedEmail,
                fullName: check.fullName,
                studentGroup: check.studentGroup
            })
        });
        haptic('success');
        renderTicket(reg);
        showAlert('Регистрация успешно завершена! Ваш QR-билет готов.', { ok: true });
    } catch (err) {
        haptic('error');
        if (err.code === 'INVALID_FULL_NAME') {
            setFieldError('inputFullName', 'errFullName', err.message);
            $('inputFullName').focus();
        } else if (err.code === 'INVALID_GROUP') {
            setFieldError('inputGroup', 'errGroup', err.message);
            $('inputGroup').focus();
        }
        showAlert(err.message, { support: err.supportTelegram });
        $('btnRegister').disabled = false;
    }
}

async function dataUrlToPngBlob(dataUrl) {
    const res = await fetch(dataUrl);
    return res.blob();
}

async function handleDownloadQr() {
    if (!state.currentTicket?.qrToken) return;
    hideAlert();

    const fileName = `winter-ball-${state.currentTicket.qrToken}.png`;
    const downloadUrl = `${window.location.origin}${BASE_PATH}/api/public/qr/${encodeURIComponent(state.currentTicket.qrToken)}.png`;

    // 1. Нативное скачивание файла в Telegram Mini App (Bot API 8.0+)
    if (tg?.downloadFile && (!tg.isVersionAtLeast || tg.isVersionAtLeast('8.0'))) {
        try {
            tg.downloadFile({ url: downloadUrl, file_name: fileName }, (accepted) => {
                if (accepted) {
                    haptic('success');
                }
            });
            return;
        } catch { /* fallback below */ }
    }

    // 2. Нативный Share / Сохранить в галерею на мобильных (iOS / Android)
    if (state.currentTicket.qrImageDataUrl && navigator.share && navigator.canShare) {
        try {
            const blob = await dataUrlToPngBlob(state.currentTicket.qrImageDataUrl);
            const file = new File([blob], fileName, { type: 'image/png' });
            if (navigator.canShare({ files: [file] })) {
                await navigator.share({ files: [file], title: 'Winter Ball — AITUSA QR' });
                haptic('success');
                return;
            }
        } catch (err) {
            if (err?.name === 'AbortError') return;
        }
    }

    // 3. В старых клиентах Telegram открываем прямую HTTPS-ссылку на скачивание PNG
    if (tg?.openLink) {
        tg.openLink(downloadUrl);
        return;
    }

    // 4. Обычный браузер: скачивание через Blob URL
    try {
        const blob = await dataUrlToPngBlob(state.currentTicket.qrImageDataUrl);
        const blobUrl = URL.createObjectURL(blob);
        const link = document.createElement('a');
        link.href = blobUrl;
        link.download = fileName;
        document.body.appendChild(link);
        link.click();
        link.remove();
        setTimeout(() => URL.revokeObjectURL(blobUrl), 2000);
    } catch {
        window.open(downloadUrl, '_blank');
    }
}

// --- Панель сканера организаторов ---

function renderScannerMode() {
    const authed = Boolean(state.scannerToken);
    $('scannerAuthBox').classList.toggle('hidden', authed);
    $('scannerWorkBox').classList.toggle('hidden', !authed);
    $('btnScannerLogout').classList.toggle('hidden', !authed);
}

async function refreshScannerStats() {
    const stats = await apiFetch('/api/scanner/stats', {
        headers: { 'X-Scanner-Token': state.scannerToken }
    });
    renderScannerStats(stats);
}

function renderScannerStats(stats) {
    $('statTotal').textContent = stats.maxRegistrations > 0
        ? `${stats.totalRegistered} / ${stats.maxRegistrations}`
        : stats.totalRegistered;
    $('statChecked').textContent = stats.totalCheckedIn;
}

async function handleScannerAuth(e) {
    e.preventDefault();
    hideAlert();
    const token = $('inputScannerToken').value.trim();
    if (!token) return;

    $('btnScannerAuth').disabled = true;
    try {
        const stats = await apiFetch('/api/scanner/auth', {
            method: 'POST',
            body: JSON.stringify({ token })
        });
        state.scannerToken = token;
        sessionStorage.setItem('wb_scanner_token', token);
        $('inputScannerToken').value = '';
        renderScannerStats(stats);
        renderScannerMode();
        haptic('success');
    } catch (err) {
        haptic('error');
        showAlert(err.message, { support: err.supportTelegram });
    } finally {
        $('btnScannerAuth').disabled = false;
    }
}

function renderScanResult(p, justCheckedIn = false, alreadyCheckedIn = false) {
    state.lastScanned = p;
    $('scanName').textContent = p.fullName;
    $('scanGroup').textContent = p.studentGroup;
    $('scanEmail').textContent = p.email;
    $('scanTg').textContent = p.telegramUsername ? `@${p.telegramUsername}` : '—';
    $('scanCode').textContent = p.qrToken;

    const banner = $('scanStatusBanner');
    const btn = $('btnConfirmCheckIn');

    if (p.banned) {
        banner.textContent = p.banReason
            ? `ЗАБАНЕН — вход запрещён (${p.banReason})`
            : 'ЗАБАНЕН — вход запрещён';
        banner.className = 'scan-banner banned';
        btn.classList.add('hidden');
    } else if (p.checkedIn) {
        if (justCheckedIn && !alreadyCheckedIn) {
            banner.textContent = `Вход успешно отмечен (${formatTime(p.checkedInAt)})`;
            banner.className = 'scan-banner fresh';
        } else {
            banner.textContent = `ВНИМАНИЕ: Участник уже прошёл в ${formatTime(p.checkedInAt)}`;
            banner.className = 'scan-banner duplicate';
        }
        btn.classList.add('hidden');
    } else {
        banner.textContent = 'Билет действителен · Вход ещё не отмечен';
        banner.className = 'scan-banner fresh';
        btn.classList.remove('hidden');
        btn.disabled = false;
    }

    $('scanResultCard').classList.remove('hidden');
}

// --- Управление бан-листом (организатор) ---

function switchOrganizerTab(tab) {
    hideAlert();
    const isBans = tab === 'bans';
    $('panelScan').classList.toggle('hidden', isBans);
    $('panelBans').classList.toggle('hidden', !isBans);
    $('tabBtnScan').classList.toggle('active', !isBans);
    $('tabBtnBans').classList.toggle('active', isBans);
    if (isBans && state.scannerToken) {
        loadBanList().catch((err) => showAlert(err.message, { support: err.supportTelegram }));
    }
}

function renderBanList(items) {
    $('banCountBadge').textContent = items.length;
    const list = $('banList');
    list.innerHTML = '';

    if (!items.length) {
        const empty = document.createElement('p');
        empty.className = 'muted';
        empty.textContent = 'Бан-лист пока пуст.';
        list.appendChild(empty);
        return;
    }

    for (const item of items) {
        const row = document.createElement('div');
        row.className = 'ban-item';

        const info = document.createElement('div');
        info.className = 'ban-item-info';

        const main = document.createElement('div');
        main.className = 'ban-item-main';
        const parts = [];
        if (item.email) parts.push(item.email);
        if (item.telegramId) parts.push(`TG: ${item.telegramId}`);
        main.textContent = parts.join(' · ');
        info.appendChild(main);

        if (item.reason) {
            const sub = document.createElement('div');
            sub.className = 'ban-item-sub';
            sub.textContent = item.reason;
            info.appendChild(sub);
        }

        const delBtn = document.createElement('button');
        delBtn.type = 'button';
        delBtn.className = 'btn-unban';
        delBtn.textContent = 'Убрать';
        delBtn.onclick = () => handleRemoveBan(item.id, delBtn);

        row.append(info, delBtn);
        list.appendChild(row);
    }
}

async function loadBanList() {
    const items = await apiFetch('/api/scanner/bans', {
        headers: { 'X-Scanner-Token': state.scannerToken }
    });
    renderBanList(items);
}

async function handleAddBan(e) {
    e.preventDefault();
    hideAlert();
    const email = $('inputBanEmail').value.trim().toLowerCase();
    const rawTgId = $('inputBanTgId').value.trim();
    const reason = $('inputBanReason').value.trim();

    if (!email && !rawTgId) {
        haptic('error');
        showAlert('Укажите почту (@astanait.edu.kz) или Telegram ID.');
        return;
    }
    if (email && !EMAIL_REGEX.test(email)) {
        haptic('error');
        showAlert('Почта должна быть формата 6 цифр + @astanait.edu.kz.');
        return;
    }
    let telegramId = null;
    if (rawTgId) {
        if (!/^\d+$/.test(rawTgId)) {
            haptic('error');
            showAlert('Telegram ID должен состоять только из цифр.');
            return;
        }
        telegramId = Number(rawTgId);
    }

    $('btnAddBan').disabled = true;
    try {
        await apiFetch('/api/scanner/bans', {
            method: 'POST',
            headers: { 'X-Scanner-Token': state.scannerToken },
            body: JSON.stringify({
                email: email || null,
                telegramId,
                reason: reason || null
            })
        });
        $('inputBanEmail').value = '';
        $('inputBanTgId').value = '';
        $('inputBanReason').value = '';
        haptic('success');
        showAlert('Студент добавлен в бан-лист.', { ok: true });
        await loadBanList();
    } catch (err) {
        haptic('error');
        showAlert(err.message, { support: err.supportTelegram });
    } finally {
        $('btnAddBan').disabled = false;
    }
}

async function handleRemoveBan(id, btn) {
    hideAlert();
    btn.disabled = true;
    try {
        await apiFetch(`/api/scanner/bans/${id}`, {
            method: 'DELETE',
            headers: { 'X-Scanner-Token': state.scannerToken }
        });
        haptic('light');
        await loadBanList();
    } catch (err) {
        haptic('error');
        showAlert(err.message, { support: err.supportTelegram });
        btn.disabled = false;
    }
}

async function lookupQrToken(rawToken) {
    hideAlert();
    const qrToken = (rawToken || '').trim();
    if (!qrToken) return;

    try {
        const participant = await apiFetch(`/api/scanner/registrations/${encodeURIComponent(qrToken)}`, {
            headers: { 'X-Scanner-Token': state.scannerToken }
        });
        haptic(participant.checkedIn ? 'warning' : 'success');
        renderScanResult(participant);
    } catch (err) {
        $('scanResultCard').classList.add('hidden');
        haptic('error');
        if (err.code === 'INVALID_SCANNER_TOKEN' || err.code === 'MISSING_SCANNER_TOKEN') {
            state.scannerToken = '';
            sessionStorage.removeItem('wb_scanner_token');
            renderScannerMode();
        }
        showAlert(err.message, { support: err.supportTelegram });
    }
}

async function handleConfirmCheckIn() {
    if (!state.lastScanned) return;
    hideAlert();
    $('btnConfirmCheckIn').disabled = true;
    try {
        const res = await apiFetch(
            `/api/scanner/registrations/${encodeURIComponent(state.lastScanned.qrToken)}/check-in`,
            {
                method: 'POST',
                headers: { 'X-Scanner-Token': state.scannerToken }
            }
        );
        haptic(res.alreadyCheckedIn ? 'warning' : 'success');
        renderScanResult(res.participant, true, res.alreadyCheckedIn);
        refreshScannerStats().catch(() => {});
    } catch (err) {
        haptic('error');
        showAlert(err.message, { support: err.supportTelegram });
        $('btnConfirmCheckIn').disabled = false;
    }
}

function handleOpenQrCamera() {
    hideAlert();
    if (tg?.showScanQrPopup) {
        tg.showScanQrPopup({ text: 'Наведите камеру на QR-код билета Winter Ball' }, (text) => {
            if (text) {
                tg.closeScanQrPopup?.();
                $('inputManualQr').value = text.trim();
                lookupQrToken(text);
                return true;
            }
            return false;
        });
    } else {
        showAlert('Камера Telegram доступна внутри Telegram Mini App. В браузере введите код WB-... вручную ниже.');
        $('inputManualQr').focus();
    }
}

function applyCapacityConfig(cfg) {
    if (!cfg || !cfg.maxRegistrations || cfg.maxRegistrations <= 0) return;
    const badge = $('spotsBadge');
    badge.textContent = cfg.registrationFull
        ? 'Мест нет'
        : `Свободно: ${cfg.spotsLeft} из ${cfg.maxRegistrations}`;
    badge.classList.remove('hidden');

    if (cfg.registrationFull) {
        $('eventFullNotice').classList.remove('hidden');
        $('inputEmail').disabled = true;
        $('btnSendCode').disabled = true;
    }
}

async function bootstrap() {
    initTelegram();

    try {
        const cfg = await apiFetch('/api/public/config');
        updateSupportLinks(cfg.supportTelegram);
        applyCapacityConfig(cfg);
    } catch { /* fallback support link */ }

    if (window.location.hash === '#scanner') {
        openScannerView();
        return;
    }

    try {
        const me = await apiFetch('/api/registrations/me');
        if (me.status === 'REGISTERED' && me.registration) {
            renderTicket(me.registration);
        } else if (me.status === 'BANNED') {
            if (me.banReason) {
                $('banReasonText').textContent = `Причина: ${me.banReason}`;
                $('banReasonText').classList.remove('hidden');
            }
            showView('viewBanned');
        } else {
            showView('viewRegister');
        }
    } catch (err) {
        showView('viewRegister');
        showAlert(err.message, { support: err.supportTelegram });
    }
}

async function openScannerView() {
    hideAlert();
    showView('viewScanner');
    renderScannerMode();
    if (state.scannerToken) {
        try {
            await refreshScannerStats();
        } catch {
            state.scannerToken = '';
            sessionStorage.removeItem('wb_scanner_token');
            renderScannerMode();
        }
    }
}

// --- События ---
$('btnSendCode').addEventListener('click', () => handleSendCode(false));
$('btnResendCode').addEventListener('click', () => handleSendCode(true));
$('btnVerifyCode').addEventListener('click', handleVerifyCode);
$('inputOtp').addEventListener('input', (e) => {
    e.target.value = e.target.value.replace(/\D/g, '').slice(0, 6);
});
$('registerForm').addEventListener('submit', handleRegister);
$('inputFullName').addEventListener('input', () => setFieldError('inputFullName', 'errFullName', ''));
$('inputGroup').addEventListener('input', () => setFieldError('inputGroup', 'errGroup', ''));
$('btnDownloadQr').addEventListener('click', handleDownloadQr);

$('btnToggleScanner').addEventListener('click', () => {
    hideAlert();
    if (state.scannerOpen) {
        showView(state.lastUserView === 'viewLoading' ? 'viewRegister' : state.lastUserView);
    } else {
        openScannerView();
    }
});

$('scannerAuthForm').addEventListener('submit', handleScannerAuth);
$('btnScannerLogout').addEventListener('click', () => {
    state.scannerToken = '';
    sessionStorage.removeItem('wb_scanner_token');
    $('scanResultCard').classList.add('hidden');
    renderScannerMode();
});
$('btnOpenQrCamera').addEventListener('click', handleOpenQrCamera);
$('manualScanForm').addEventListener('submit', (e) => {
    e.preventDefault();
    lookupQrToken($('inputManualQr').value);
});
$('btnConfirmCheckIn').addEventListener('click', handleConfirmCheckIn);
$('tabBtnScan').addEventListener('click', () => switchOrganizerTab('scan'));
$('tabBtnBans').addEventListener('click', () => switchOrganizerTab('bans'));
$('addBanForm').addEventListener('submit', handleAddBan);
$('inputBanTgId').addEventListener('input', (e) => {
    e.target.value = e.target.value.replace(/\D/g, '').slice(0, 20);
});

bootstrap();
