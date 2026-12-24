(() => {
    const STORAGE_URL = 'lexia_supabase_url';
    const STORAGE_KEY = 'lexia_supabase_anon_key';
    const STORAGE_THEME = 'lexia_admin_theme';

    const LAW_LABELS = {
        cpeum: 'CPEUM',
        cnpp: 'CNPP',
        cpf: 'CPF',
        amparo: 'Ley de Amparo',
        cpet: 'CP Tabasco',
        ccf: 'CCF',
        cnpcyf: 'CNPCyF',
        ccet: 'CC Tabasco',
        lft: 'LFT'
    };

    const EVENT_LABELS = {
        chat_query: 'Chat IA',
        search_local: 'Búsqueda sin IA',
        search_ai: 'Búsqueda con IA',
        explain_article: 'Explícamelo',
        print: 'Impresión'
    };

    const STOP_WORDS = new Set([
        'el', 'la', 'los', 'las', 'lo', 'un', 'una', 'unos', 'unas', 'de', 'del', 'al', 'a', 'y', 'o',
        'en', 'que', 'por', 'para', 'con', 'sin', 'sobre', 'se', 'su', 'sus', 'como', 'es', 'son', 'me',
        'mi', 'le', 'les', 'mas', 'pero', 'si', 'no', 'ya', 'muy', 'este', 'esta', 'esto', 'ese', 'esa',
        'cual', 'cuales', 'donde', 'cuando', 'quien', 'dice', 'articulo', 'art', 'ley', 'codigo', 'puede'
    ]);

    let supabaseClient = null;
    let allUsers = [];
    let allConsultations = [];
    let selectedDays = 14;
    let dailyChart = null;
    let modeChart = null;

    const $ = (id) => document.getElementById(id);

    // ---------------- TEMA CLARO / OSCURO ----------------
    function applyTheme(theme) {
        document.documentElement.setAttribute('data-theme', theme);
        localStorage.setItem(STORAGE_THEME, theme);
        const btn = $('theme-toggle');
        if (btn) {
            btn.innerHTML = `<i data-lucide="${theme === 'dark' ? 'sun' : 'moon'}"></i>`;
            if (window.lucide) window.lucide.createIcons();
        }
        if (allConsultations.length || dailyChart || modeChart) {
            renderDashboardCharts();
        }
    }

    applyTheme(localStorage.getItem(STORAGE_THEME) || 'light');

    $('theme-toggle').addEventListener('click', () => {
        const cur = document.documentElement.getAttribute('data-theme') || 'light';
        applyTheme(cur === 'dark' ? 'light' : 'dark');
    });

    // ---------------- CONEXIÓN SUPABASE ----------------
    function getConn() {
        const cfg = window.LEXIA_ADMIN_CONFIG || {};
        const url = (localStorage.getItem(STORAGE_URL) || cfg.SUPABASE_URL || '').trim();
        const key = (localStorage.getItem(STORAGE_KEY) || cfg.SUPABASE_ANON_KEY || '').trim();
        return { url, key, adminEmail: (cfg.ADMIN_EMAIL || 'rafael.riot.o@gmail.com').toLowerCase() };
    }

    function saveConn(url, key) {
        if (url) localStorage.setItem(STORAGE_URL, url.trim());
        if (key) localStorage.setItem(STORAGE_KEY, key.trim());
    }

    function initSupabase() {
        const { url, key } = getConn();
        $('cfg-url-login').value = url;
        $('cfg-key-login').value = key;
        $('cfg-url-panel').value = url;
        $('cfg-key-panel').value = key;

        if (!url || !key) {
            supabaseClient = null;
            $('login-conn-details').open = true;
            showAlert('login-alert', 'warn', 'Configura la URL y clave pública de Supabase para conectar.');
            return false;
        }
        supabaseClient = window.supabase.createClient(url, key);
        hideAlert('login-alert');
        return true;
    }

    function showAlert(id, type, msg) {
        const el = $(id);
        el.className = `alert alert-${type}`;
        el.textContent = msg;
        el.classList.remove('hidden');
    }

    function hideAlert(id) {
        $(id).classList.add('hidden');
    }

    function escapeHtml(str) {
        return String(str || '')
            .replace(/&/g, '&amp;')
            .replace(/</g, '&lt;')
            .replace(/>/g, '&gt;')
            .replace(/"/g, '&quot;');
    }

    function initialsOf(nameOrEmail) {
        const clean = String(nameOrEmail || 'U').trim();
        const parts = clean.split(/[\s.@]+/).filter(Boolean);
        return ((parts[0]?.[0] || '') + (parts[1]?.[0] || parts[0]?.[1] || '')).toUpperCase() || 'U';
    }

    function fmtDate(iso) {
        if (!iso) return '—';
        try {
            return new Date(iso).toLocaleString('es-MX', {
                day: '2-digit', month: 'short', hour: '2-digit', minute: '2-digit'
            });
        } catch {
            return iso;
        }
    }

    // ---------------- AUTH ADMIN ----------------
    async function verifyAdminAndEnter(session) {
        if (!supabaseClient || !session) return false;
        const { data: isAdmin, error } = await supabaseClient.rpc('is_lexia_admin');
        if (error || !isAdmin) {
            await supabaseClient.auth.signOut();
            showAlert('login-alert', 'error', 'Acceso denegado: solo el usuario administrador puede acceder a esta consola.');
            return false;
        }

        const email = session.user.email || getConn().adminEmail;
        $('admin-email-label').textContent = email;
        $('admin-avatar').textContent = initialsOf(email);
        $('login-screen').classList.add('hidden');
        $('app-shell').classList.remove('hidden');
        if (window.lucide) window.lucide.createIcons();
        await loadAllData();
        return true;
    }

    $('login-form').addEventListener('submit', async (e) => {
        e.preventDefault();
        if (!supabaseClient && !initSupabase()) return;

        const email = $('login-email').value.trim().toLowerCase();
        const password = $('login-password').value;
        const btn = $('login-btn');
        btn.disabled = true;
        btn.textContent = 'Verificando...';
        hideAlert('login-alert');

        try {
            const { data, error } = await supabaseClient.auth.signInWithPassword({ email, password });
            if (error) showAlert('login-alert', 'error', `Error de acceso: ${error.message}`);
            else await verifyAdminAndEnter(data.session);
        } catch (err) {
            showAlert('login-alert', 'error', `Error de conexión: ${err.message}`);
        } finally {
            btn.disabled = false;
            btn.textContent = 'Iniciar sesión';
        }
    });

    $('save-conn-login').addEventListener('click', () => {
        saveConn($('cfg-url-login').value, $('cfg-key-login').value);
        if (initSupabase()) showAlert('login-alert', 'ok', 'Conexión guardada correctamente.');
    });

    $('save-conn-panel').addEventListener('click', async () => {
        saveConn($('cfg-url-panel').value, $('cfg-key-panel').value);
        initSupabase();
        showAlert('global-alert', 'ok', 'Conexión actualizada. Recargando datos...');
        await loadAllData();
    });

    $('logout-btn').addEventListener('click', async () => {
        if (supabaseClient) await supabaseClient.auth.signOut();
        $('app-shell').classList.add('hidden');
        $('login-screen').classList.remove('hidden');
        $('login-password').value = '';
    });

    $('refresh-btn').addEventListener('click', () => loadAllData());

    // ---------------- NAVEGACIÓN SIDEBAR ----------------
    const VIEW_TITLES = {
        dashboard: 'Resumen',
        analytics: 'Análisis de interés',
        consultations: 'Todas las consultas',
        users: 'Usuarios registrados',
        settings: 'Configuración'
    };

    function closeMobileMenu() {
        $('sidebar').classList.remove('open');
        $('sidebar-backdrop').classList.remove('open');
    }

    function switchView(viewName) {
        document.querySelectorAll('.page-view').forEach((v) => v.classList.add('hidden'));
        const target = $(`view-${viewName}`);
        if (target) target.classList.remove('hidden');

        document.querySelectorAll('.nav-btn').forEach((b) => {
            b.classList.toggle('active', b.dataset.view === viewName);
        });
        $('page-heading').textContent = VIEW_TITLES[viewName] || 'LexIA Admin';
        closeMobileMenu();
    }
    window.switchAdminView = switchView;

    document.querySelectorAll('.nav-btn').forEach((btn) => {
        btn.addEventListener('click', () => switchView(btn.dataset.view));
    });

    $('menu-toggle').addEventListener('click', () => {
        $('sidebar').classList.toggle('open');
        $('sidebar-backdrop').classList.toggle('open');
    });
    $('sidebar-backdrop').addEventListener('click', closeMobileMenu);

    document.querySelectorAll('#range-selector .seg-btn').forEach((btn) => {
        btn.addEventListener('click', () => {
            selectedDays = parseInt(btn.dataset.days, 10) || 14;
            document.querySelectorAll('#range-selector .seg-btn').forEach((b) => b.classList.toggle('active', b === btn));
            $('daily-chart-sub').textContent = `Volumen diario en los últimos ${selectedDays} días`;
            renderDashboardCharts();
        });
    });

    // ---------------- CARGA DE DATOS ----------------
    async function loadAllData() {
        if (!supabaseClient) return;
        hideAlert('global-alert');
        $('refresh-btn').disabled = true;
        try {
            const [usersRes, consRes] = await Promise.all([
                supabaseClient.from('app_users').select('*').order('last_seen_at', { ascending: false }).limit(1000),
                supabaseClient.from('app_consultations').select('*').order('created_at', { ascending: false }).limit(2000)
            ]);

            if (usersRes.error) throw usersRes.error;
            if (consRes.error) throw consRes.error;

            allUsers = usersRes.data || [];
            allConsultations = consRes.data || [];

            $('last-sync-label').textContent = `Actualizado ${new Date().toLocaleTimeString('es-MX', { hour: '2-digit', minute: '2-digit' })}`;
            renderDashboard();
            renderAnalytics();
            renderConsultationsTable();
            renderUsersTable();
        } catch (err) {
            showAlert('global-alert', 'error', `Error al cargar datos: ${err.message}`);
        } finally {
            $('refresh-btn').disabled = false;
        }
    }

    // ---------------- 1. DASHBOARD + CHART.JS ----------------
    function renderDashboard() {
        const now = Date.now();
        const dayMs = 24 * 60 * 60 * 1000;
        const todayStart = new Date();
        todayStart.setHours(0, 0, 0, 0);

        const totalQueries = allConsultations.length;
        const todayQueries = allConsultations.filter((c) => new Date(c.created_at) >= todayStart).length;
        const active7d = allUsers.filter((u) => u.last_seen_at && (now - new Date(u.last_seen_at).getTime()) <= 7 * dayMs).length;

        const aiCount = allConsultations.filter((c) => c.search_mode === 'AI' || c.event_type === 'search_ai' || (c.event_type === 'chat_query' && c.search_mode !== 'LOCAL')).length;
        const localCount = totalQueries - aiCount;
        const aiPct = totalQueries ? Math.round((aiCount / totalQueries) * 100) : 0;

        const voiceCount = allConsultations.filter((c) => c.is_voice).length;
        const voicePct = totalQueries ? Math.round((voiceCount / totalQueries) * 100) : 0;

        $('kpi-total-queries').textContent = totalQueries.toLocaleString('es-MX');
        $('kpi-today-queries').textContent = `+${todayQueries} hoy`;
        $('kpi-total-users').textContent = allUsers.length.toLocaleString('es-MX');
        $('kpi-active-users').textContent = `${active7d} activos (7 días)`;
        $('kpi-ai-ratio').textContent = `${aiPct}%`;
        $('kpi-ai-detail').textContent = `${aiCount} con IA · ${localCount} sin IA`;
        $('kpi-voice-ratio').textContent = `${voicePct}%`;
        $('kpi-voice-detail').textContent = `${voiceCount} consultas dictadas`;

        renderDashboardCharts();

        const recent = allConsultations.slice(0, 8);
        $('recent-consultations-body').innerHTML = recent.length
            ? recent.map((c) => `
                <tr>
                    <td class="num" style="white-space:nowrap;color:var(--text-muted);">${fmtDate(c.created_at)}</td>
                    <td>${escapeHtml(c.user_email || c.user_id)}</td>
                    <td><span class="badge badge-blue">${escapeHtml(LAW_LABELS[c.law_id] || c.law_id)}</span></td>
                    <td class="query-cell">${escapeHtml(c.query_text || c.article_id || '—')}</td>
                    <td><span class="badge badge-neutral">${escapeHtml(EVENT_LABELS[c.event_type] || c.event_type)}</span></td>
                </tr>
            `).join('')
            : `<tr><td colspan="5" class="empty-state">Aún no hay consultas registradas. Cuando un usuario busque o pregunte desde el APK aparecerá aquí.</td></tr>`;
    }

    function renderDashboardCharts() {
        if (!window.Chart) return;
        const isDark = document.documentElement.getAttribute('data-theme') === 'dark';
        const gridColor = isDark ? 'rgba(255,255,255,0.07)' : 'rgba(17,24,39,0.06)';
        const tickColor = isDark ? '#A1A1AA' : '#6B7280';
        const lineColor = isDark ? '#60A5FA' : '#0F2B6B';
        const fillTop = isDark ? 'rgba(96,165,250,0.22)' : 'rgba(15,43,107,0.14)';

        const now = Date.now();
        const dayMs = 24 * 60 * 60 * 1000;
        const days = [];
        for (let i = selectedDays - 1; i >= 0; i--) {
            const d = new Date(now - i * dayMs);
            days.push({
                key: d.toISOString().slice(0, 10),
                label: d.toLocaleDateString('es-MX', { day: '2-digit', month: 'short' }),
                count: 0
            });
        }
        const map = new Map(days.map((d) => [d.key, d]));
        allConsultations.forEach((c) => {
            const k = (c.created_at || '').slice(0, 10);
            if (map.has(k)) map.get(k).count++;
        });

        const lineCtx = $('daily-line-chart').getContext('2d');
        const grad = lineCtx.createLinearGradient(0, 0, 0, 220);
        grad.addColorStop(0, fillTop);
        grad.addColorStop(1, 'rgba(15,43,107,0)');

        if (dailyChart) dailyChart.destroy();
        dailyChart = new Chart(lineCtx, {
            type: 'line',
            data: {
                labels: days.map((d) => d.label),
                datasets: [{
                    label: 'Consultas',
                    data: days.map((d) => d.count),
                    borderColor: lineColor,
                    backgroundColor: grad,
                    borderWidth: 2,
                    fill: true,
                    tension: 0.35,
                    pointRadius: 2.5,
                    pointHoverRadius: 5,
                    pointBackgroundColor: lineColor
                }]
            },
            options: {
                responsive: true,
                maintainAspectRatio: false,
                plugins: {
                    legend: { display: false },
                    tooltip: { mode: 'index', intersect: false }
                },
                scales: {
                    x: {
                        grid: { display: false },
                        ticks: { color: tickColor, font: { size: 11 }, maxTicksLimit: 8 }
                    },
                    y: {
                        beginAtZero: true,
                        suggestedMax: 5,
                        grid: { color: gridColor },
                        ticks: { color: tickColor, precision: 0, font: { size: 11 } }
                    }
                }
            }
        });

        const total = allConsultations.length;
        const aiCount = allConsultations.filter((c) => c.search_mode === 'AI' || c.event_type === 'search_ai' || (c.event_type === 'chat_query' && c.search_mode !== 'LOCAL')).length;
        const localCount = total - aiCount;

        const donutCtx = $('mode-doughnut-chart').getContext('2d');
        if (modeChart) modeChart.destroy();
        modeChart = new Chart(donutCtx, {
            type: 'doughnut',
            data: {
                labels: total ? ['Con IA', 'Sin IA (local)'] : ['Sin consultas'],
                datasets: [{
                    data: total ? [aiCount, localCount] : [1],
                    backgroundColor: total
                        ? [isDark ? '#60A5FA' : '#0F2B6B', isDark ? '#3F3F46' : '#CBD5E1']
                        : [isDark ? '#27272A' : '#E5E7EB'],
                    borderWidth: 0,
                    hoverOffset: 4
                }]
            },
            options: {
                responsive: true,
                maintainAspectRatio: false,
                cutout: '72%',
                plugins: {
                    legend: {
                        position: 'bottom',
                        labels: { color: tickColor, boxWidth: 10, padding: 14, font: { size: 12 } }
                    }
                }
            }
        });
    }

    // ---------------- 2. ANÁLISIS DE INTERÉS ----------------
    function renderBarList(containerId, countsMap, limit = 8) {
        const entries = [...countsMap.entries()].sort((a, b) => b[1] - a[1]).slice(0, limit);
        const container = $(containerId);
        if (!entries.length) {
            container.innerHTML = `<div class="empty-state">Sin datos registrados todavía.</div>`;
            return;
        }
        const max = entries[0][1] || 1;
        container.innerHTML = entries.map(([label, count]) => {
            const pct = Math.max(4, Math.round((count / max) * 100));
            return `
                <div class="bar-row">
                    <div class="bar-meta">
                        <span>${escapeHtml(label)}</span>
                        <strong>${count}</strong>
                    </div>
                    <div class="bar-track"><div class="bar-fill" style="width:${pct}%"></div></div>
                </div>
            `;
        }).join('');
    }

    function renderAnalytics() {
        const byLaw = new Map();
        const byArticle = new Map();
        const byType = new Map();
        const byModel = new Map();
        const byTerm = new Map();

        allConsultations.forEach((c) => {
            const lawLabel = LAW_LABELS[c.law_id] || c.law_id || 'Otro';
            byLaw.set(lawLabel, (byLaw.get(lawLabel) || 0) + 1);

            if (c.article_id) {
                const artLabel = c.article_id.toUpperCase().replace('_', ' · Art. ');
                byArticle.set(artLabel, (byArticle.get(artLabel) || 0) + 1);
            }

            const typeLabel = EVENT_LABELS[c.event_type] || c.event_type || 'Otro';
            byType.set(typeLabel, (byType.get(typeLabel) || 0) + 1);

            const modelLabel = (c.ai_model || 'Sin IA / Local').trim();
            byModel.set(modelLabel, (byModel.get(modelLabel) || 0) + 1);

            const norm = (c.query_text || '')
                .toLowerCase()
                .normalize('NFD').replace(/[\u0300-\u036f]/g, '')
                .replace(/[^a-z0-9\s]/g, ' ');
            norm.split(/\s+/).forEach((w) => {
                if (w.length >= 4 && !STOP_WORDS.has(w) && !/^\d+$/.test(w)) {
                    byTerm.set(w, (byTerm.get(w) || 0) + 1);
                }
            });
        });

        renderBarList('chart-top-laws', byLaw, 9);
        renderBarList('chart-top-articles', byArticle, 10);
        renderBarList('chart-event-types', byType, 8);
        renderBarList('chart-ai-models', byModel, 8);

        const topTerms = [...byTerm.entries()].sort((a, b) => b[1] - a[1]).slice(0, 24);
        $('top-terms-cloud').innerHTML = topTerms.length
            ? topTerms.map(([term, count]) => `<span class="term-chip">${escapeHtml(term)} <strong>${count}</strong></span>`).join('')
            : `<div class="empty-state">Cuando los usuarios realicen búsquedas verás aquí los temas más frecuentes.</div>`;
    }

    // ---------------- 3. TODAS LAS CONSULTAS ----------------
    function getFilteredConsultations() {
        const text = $('filter-q-text').value.trim().toLowerCase();
        const law = $('filter-q-law').value;
        const type = $('filter-q-type').value;

        return allConsultations.filter((c) => {
            if (law && c.law_id !== law) return false;
            if (type && c.event_type !== type) return false;
            if (text) {
                const hay = `${c.query_text || ''} ${c.user_email || ''} ${c.user_id || ''} ${c.article_id || ''} ${c.ai_model || ''}`.toLowerCase();
                if (!hay.includes(text)) return false;
            }
            return true;
        });
    }

    function renderConsultationsTable() {
        const list = getFilteredConsultations();
        $('consultations-count').textContent = list.length.toLocaleString('es-MX');

        $('all-consultations-body').innerHTML = list.length
            ? list.slice(0, 300).map((c) => `
                <tr>
                    <td class="num" style="white-space:nowrap;color:var(--text-muted);">${fmtDate(c.created_at)}</td>
                    <td>${escapeHtml(c.user_email || c.user_id)}</td>
                    <td><span class="badge badge-neutral">${escapeHtml(EVENT_LABELS[c.event_type] || c.event_type)}</span></td>
                    <td>
                        <span class="badge badge-blue">${escapeHtml(LAW_LABELS[c.law_id] || c.law_id)}</span>
                        ${c.article_id ? `<div class="mono" style="font-size:11px;color:var(--text-muted);margin-top:3px;">${escapeHtml(c.article_id)}</div>` : ''}
                    </td>
                    <td class="query-cell">${escapeHtml(c.query_text || '—')}</td>
                    <td>
                        <div style="font-size:12.5px;">${escapeHtml(c.ai_model || c.search_mode || 'Local')}</div>
                        ${c.is_voice ? '<span class="badge badge-green" style="margin-top:3px;">Voz</span>' : ''}
                    </td>
                </tr>
            `).join('')
            : `<tr><td colspan="6" class="empty-state">No hay consultas que coincidan con el filtro.</td></tr>`;
    }

    ['filter-q-text', 'filter-q-law', 'filter-q-type'].forEach((id) => {
        $(id).addEventListener('input', renderConsultationsTable);
        $(id).addEventListener('change', renderConsultationsTable);
    });

    $('export-csv-btn').addEventListener('click', () => {
        const rows = getFilteredConsultations();
        const header = ['fecha', 'usuario', 'accion', 'libro', 'articulo', 'modo', 'modelo_ia', 'voz', 'consulta'];
        const csv = [
            header.join(','),
            ...rows.map((c) => [
                c.created_at, c.user_email || c.user_id, c.event_type, c.law_id, c.article_id,
                c.search_mode, c.ai_model, c.is_voice ? 'si' : 'no', c.query_text
            ].map((v) => `"${String(v ?? '').replace(/"/g, '""')}"`).join(','))
        ].join('\n');

        const blob = new Blob([csv], { type: 'text/csv;charset=utf-8;' });
        const url = URL.createObjectURL(blob);
        const a = document.createElement('a');
        a.href = url;
        a.download = `lexia-consultas-${new Date().toISOString().slice(0, 10)}.csv`;
        a.click();
        URL.revokeObjectURL(url);
    });

    // ---------------- 4. USUARIOS REGISTRADOS ----------------
    function renderUsersTable() {
        const text = $('filter-u-text').value.trim().toLowerCase();
        const status = $('filter-u-status').value;

        const filtered = allUsers.filter((u) => {
            if (status === 'active' && !u.is_active) return false;
            if (status === 'suspended' && u.is_active) return false;
            if (text) {
                const hay = `${u.display_name || ''} ${u.email || ''} ${u.cedula || ''}`.toLowerCase();
                if (!hay.includes(text)) return false;
            }
            return true;
        });

        $('users-count').textContent = filtered.length.toLocaleString('es-MX');
        $('users-table-body').innerHTML = filtered.length
            ? filtered.map((u) => `
                <tr>
                    <td>
                        <div class="user-cell">
                            <div class="avatar-circle">${escapeHtml(initialsOf(u.display_name || u.email))}</div>
                            <div>
                                <div class="user-name">${escapeHtml(u.display_name || 'Sin nombre')}</div>
                                <div class="user-email">${escapeHtml(u.email)}</div>
                            </div>
                        </div>
                    </td>
                    <td>
                        <select class="plan-select" data-id="${escapeHtml(u.id)}" style="padding:5px 8px;font-size:12px;">
                            <option value="ESTUDIANTE_GRATUITO" ${u.license_tier === 'ESTUDIANTE_GRATUITO' ? 'selected' : ''}>Estudiante</option>
                            <option value="PROFESIONAL_FAISS" ${u.license_tier === 'PROFESIONAL_FAISS' ? 'selected' : ''}>Profesional</option>
                            <option value="PODER_JUDICIAL" ${u.license_tier === 'PODER_JUDICIAL' ? 'selected' : ''}>Poder Judicial</option>
                        </select>
                    </td>
                    <td><span class="badge ${u.role === 'admin' ? 'badge-warn' : 'badge-neutral'}">${escapeHtml(u.role)}</span></td>
                    <td>
                        <span class="badge ${u.is_active ? 'badge-green' : 'badge-red'}">
                            <span class="dot"></span>${u.is_active ? 'Activo' : 'Suspendido'}
                        </span>
                    </td>
                    <td class="num"><strong>${u.total_queries ?? 0}</strong></td>
                    <td class="num" style="color:var(--text-muted);white-space:nowrap;">${fmtDate(u.last_seen_at)}</td>
                    <td class="actions-cell">
                        <button class="btn btn-outline btn-sm view-user-q" data-email="${escapeHtml(u.email)}">Ver consultas</button>
                        ${u.role !== 'admin' ? `
                            <button class="btn ${u.is_active ? 'btn-danger' : 'btn-success'} btn-sm toggle-user-btn"
                                data-id="${escapeHtml(u.id)}" data-active="${u.is_active ? '1' : '0'}">
                                ${u.is_active ? 'Suspender' : 'Activar'}
                            </button>
                        ` : ''}
                    </td>
                </tr>
            `).join('')
            : `<tr><td colspan="7" class="empty-state">No hay usuarios registrados que coincidan.</td></tr>`;

        document.querySelectorAll('.toggle-user-btn').forEach((btn) => {
            btn.addEventListener('click', async () => {
                const id = btn.dataset.id;
                const nextActive = btn.dataset.active !== '1';
                const { error } = await supabaseClient.from('app_users').update({ is_active: nextActive }).eq('id', id);
                if (error) showAlert('global-alert', 'error', error.message);
                else await loadAllData();
            });
        });

        document.querySelectorAll('.plan-select').forEach((sel) => {
            sel.addEventListener('change', async () => {
                const id = sel.dataset.id;
                const { error } = await supabaseClient.from('app_users').update({ license_tier: sel.value }).eq('id', id);
                if (error) showAlert('global-alert', 'error', error.message);
                else showAlert('global-alert', 'ok', 'Plan actualizado correctamente.');
            });
        });

        document.querySelectorAll('.view-user-q').forEach((btn) => {
            btn.addEventListener('click', () => {
                $('filter-q-text').value = btn.dataset.email || '';
                renderConsultationsTable();
                switchView('consultations');
            });
        });
    }

    ['filter-u-text', 'filter-u-status'].forEach((id) => {
        $(id).addEventListener('input', renderUsersTable);
        $(id).addEventListener('change', renderUsersTable);
    });

    // ---------------- ARRANQUE ----------------
    if (window.lucide) window.lucide.createIcons();

    (async () => {
        if (!initSupabase()) return;
        const { data } = await supabaseClient.auth.getSession();
        if (data?.session) {
            await verifyAdminAndEnter(data.session);
        }
    })();
})();
