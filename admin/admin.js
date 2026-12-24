(() => {
    const STORAGE_URL = 'lexia_supabase_url';
    const STORAGE_KEY = 'lexia_supabase_anon_key';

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

    const $ = (id) => document.getElementById(id);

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
            showAlert('login-alert', 'warn', 'Configura primero la URL y Anon Key de tu proyecto gratuito en Supabase (ver supabase/README.md).');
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

    // ---------------- AUTH & GUARDIA DE ADMINISTRADOR ----------------

    async function verifyAdminAndEnter(session) {
        if (!supabaseClient || !session) return false;
        const { data: isAdmin, error } = await supabaseClient.rpc('is_lexia_admin');
        if (error || !isAdmin) {
            await supabaseClient.auth.signOut();
            showAlert('login-alert', 'error', 'Acceso denegado: solo el usuario administrador autorizado puede entrar a este panel.');
            return false;
        }

        $('admin-email-label').textContent = session.user.email || getConn().adminEmail;
        $('login-screen').classList.add('hidden');
        $('app-shell').classList.remove('hidden');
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
            if (error) {
                showAlert('login-alert', 'error', `Error de acceso: ${error.message}`);
            } else {
                await verifyAdminAndEnter(data.session);
            }
        } catch (err) {
            showAlert('login-alert', 'error', `Error de conexión: ${err.message}`);
        } finally {
            btn.disabled = false;
            btn.textContent = 'Iniciar sesión como Administrador';
        }
    });

    $('save-conn-login').addEventListener('click', () => {
        saveConn($('cfg-url-login').value, $('cfg-key-login').value);
        if (initSupabase()) {
            showAlert('login-alert', 'ok', 'Conexión guardada. Ahora inicia sesión con tu cuenta de administrador.');
        }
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

    // ---------------- NAVEGACIÓN DEL MENÚ LATERAL ----------------

    const VIEW_TITLES = {
        dashboard: 'Resumen General',
        analytics: 'Análisis de Interés',
        consultations: 'Todas las Consultas',
        users: 'Usuarios Registrados',
        settings: 'Configuración'
    };

    function switchView(viewName) {
        document.querySelectorAll('.page-view').forEach((v) => v.classList.add('hidden'));
        const target = $(`view-${viewName}`);
        if (target) target.classList.remove('hidden');

        document.querySelectorAll('.nav-btn').forEach((b) => {
            b.classList.toggle('active', b.dataset.view === viewName);
        });
        $('page-heading').textContent = VIEW_TITLES[viewName] || 'LexIA Admin';
        $('sidebar').classList.remove('open');
    }
    window.switchAdminView = switchView;

    document.querySelectorAll('.nav-btn').forEach((btn) => {
        btn.addEventListener('click', () => switchView(btn.dataset.view));
    });

    $('menu-toggle').addEventListener('click', () => {
        $('sidebar').classList.toggle('open');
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

            $('last-sync-label').textContent = `Actualizado: ${new Date().toLocaleTimeString('es-MX', { hour: '2-digit', minute: '2-digit' })}`;
            renderDashboard();
            renderAnalytics();
            renderConsultationsTable();
            renderUsersTable();
        } catch (err) {
            showAlert('global-alert', 'error', `No se pudieron cargar los datos: ${err.message}`);
        } finally {
            $('refresh-btn').disabled = false;
        }
    }

    // ---------------- 1. DASHBOARD ----------------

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
        $('kpi-today-queries').textContent = `${todayQueries} hoy`;
        $('kpi-total-users').textContent = allUsers.length.toLocaleString('es-MX');
        $('kpi-active-users').textContent = `${active7d} activos (7 días)`;
        $('kpi-ai-ratio').textContent = `${aiPct}%`;
        $('kpi-ai-detail').textContent = `${aiCount} con IA · ${localCount} sin IA`;
        $('kpi-voice-ratio').textContent = `${voicePct}%`;
        $('kpi-voice-detail').textContent = `${voiceCount} por voz`;

        // Gráfica últimos 14 días
        const days = [];
        for (let i = 13; i >= 0; i--) {
            const d = new Date(now - i * dayMs);
            const key = d.toISOString().slice(0, 10);
            days.push({ key, label: `${d.getDate()}/${d.getMonth() + 1}`, count: 0 });
        }
        const dayMap = new Map(days.map((d) => [d.key, d]));
        allConsultations.forEach((c) => {
            const k = (c.created_at || '').slice(0, 10);
            if (dayMap.has(k)) dayMap.get(k).count++;
        });
        const maxDay = Math.max(1, ...days.map((d) => d.count));
        $('daily-chart').innerHTML = days.map((d) => {
            const hasData = d.count > 0;
            const h = hasData ? Math.max(8, Math.round((d.count / maxDay) * 115)) : 2;
            const barStyle = hasData
                ? `height:${h}px`
                : `height:2px;background:rgba(148,163,184,0.22);min-height:2px`;
            return `
                <div class="daily-col" title="${d.key}: ${d.count} consultas">
                    <span class="daily-num">${d.count || ''}</span>
                    <div class="daily-bar" style="${barStyle}"></div>
                    <span class="daily-day">${d.label}</span>
                </div>
            `;
        }).join('');

        // Últimas 8 consultas
        const recent = allConsultations.slice(0, 8);
        $('recent-consultations-body').innerHTML = recent.length
            ? recent.map((c) => `
                <tr>
                    <td>${fmtDate(c.created_at)}</td>
                    <td>${escapeHtml(c.user_email || c.user_id)}</td>
                    <td><span class="badge badge-blue">${escapeHtml(LAW_LABELS[c.law_id] || c.law_id)}</span></td>
                    <td class="query-cell">${escapeHtml(c.query_text || c.article_id || '—')}</td>
                    <td><span class="badge badge-gold">${escapeHtml(EVENT_LABELS[c.event_type] || c.event_type)}</span></td>
                </tr>
            `).join('')
            : `<tr><td colspan="5" class="empty-state">Aún no hay consultas registradas.</td></tr>`;
    }

    // ---------------- 2. ANÁLISIS DE INTERÉS ----------------

    function renderBarChart(containerId, countsMap, limit = 8) {
        const entries = [...countsMap.entries()].sort((a, b) => b[1] - a[1]).slice(0, limit);
        const container = $(containerId);
        if (!entries.length) {
            container.innerHTML = `<div class="empty-state">Sin datos todavía.</div>`;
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

        renderBarChart('chart-top-laws', byLaw, 9);
        renderBarChart('chart-top-articles', byArticle, 10);
        renderBarChart('chart-event-types', byType, 8);
        renderBarChart('chart-ai-models', byModel, 8);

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
        $('consultations-count').textContent = list.length;

        $('all-consultations-body').innerHTML = list.length
            ? list.slice(0, 300).map((c) => `
                <tr>
                    <td>${fmtDate(c.created_at)}</td>
                    <td>${escapeHtml(c.user_email || c.user_id)}</td>
                    <td><span class="badge badge-gold">${escapeHtml(EVENT_LABELS[c.event_type] || c.event_type)}</span></td>
                    <td>
                        <span class="badge badge-blue">${escapeHtml(LAW_LABELS[c.law_id] || c.law_id)}</span>
                        ${c.article_id ? `<div style="font-size:11px;color:var(--muted);margin-top:3px;">${escapeHtml(c.article_id)}</div>` : ''}
                    </td>
                    <td class="query-cell">${escapeHtml(c.query_text || '—')}</td>
                    <td>
                        <div>${escapeHtml(c.ai_model || c.search_mode || 'Local')}</div>
                        ${c.is_voice ? '<span class="badge badge-green">🎙️ Voz</span>' : ''}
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

        $('users-count').textContent = filtered.length;
        $('users-table-body').innerHTML = filtered.length
            ? filtered.map((u) => `
                <tr>
                    <td>
                        <div style="font-weight:700;">${escapeHtml(u.display_name || 'Sin nombre')}</div>
                        <div style="font-size:12px;color:var(--muted);">${escapeHtml(u.email)}</div>
                    </td>
                    <td>
                        <select class="plan-select" data-id="${escapeHtml(u.id)}" style="padding:5px 8px;font-size:12px;">
                            <option value="ESTUDIANTE_GRATUITO" ${u.license_tier === 'ESTUDIANTE_GRATUITO' ? 'selected' : ''}>Estudiante</option>
                            <option value="PROFESIONAL_FAISS" ${u.license_tier === 'PROFESIONAL_FAISS' ? 'selected' : ''}>Profesional</option>
                            <option value="PODER_JUDICIAL" ${u.license_tier === 'PODER_JUDICIAL' ? 'selected' : ''}>Poder Judicial</option>
                        </select>
                    </td>
                    <td><span class="badge ${u.role === 'admin' ? 'badge-gold' : 'badge-blue'}">${escapeHtml(u.role)}</span></td>
                    <td><span class="badge ${u.is_active ? 'badge-green' : 'badge-red'}">${u.is_active ? 'Activo' : 'Suspendido'}</span></td>
                    <td><strong>${u.total_queries ?? 0}</strong></td>
                    <td>${fmtDate(u.last_seen_at)}</td>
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

        // Eventos dinámicos de la tabla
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

    (async () => {
        if (!initSupabase()) return;
        const { data } = await supabaseClient.auth.getSession();
        if (data?.session) {
            await verifyAdminAndEnter(data.session);
        }
    })();
})();
