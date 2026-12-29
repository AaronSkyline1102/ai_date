'use strict';

(() => {
    const $ = id => document.getElementById(id);
    const WEEK = ['', '周一', '周二', '周三', '周四', '周五', '周六', '周日'];
    const storage = {
        get(key, fallback = null, session = false) {
            try { return (session ? sessionStorage : localStorage).getItem(key) ?? fallback; }
            catch (_) { return fallback; }
        },
        set(key, value, session = false) {
            try { (session ? sessionStorage : localStorage).setItem(key, value); } catch (_) {}
        },
        remove(key, session = false) {
            try { (session ? sessionStorage : localStorage).removeItem(key); } catch (_) {}
        }
    };
    function makeSessionId() {
        return 'web-' + (window.crypto?.randomUUID?.() || Date.now().toString(36) + '-' + Math.random().toString(36).slice(2));
    }
    const savedId = storage.get('ai-date-session-id');
    const state = {
        sessionId: savedId && savedId.trim() && savedId.length <= 64 ? savedId : makeSessionId(),
        sessions: [],
        messages: [],
        // 每个请求绑定发起时的会话；切换会话不会把回答写到另一段对话。
        pending: new Map(),
        sessionError: '',
        sessionsLoading: false,
        historyLoading: false,
        historyError: false,
        historyEpoch: 0,
        sessionsEpoch: 0,
        listEpoch: 0,
        theme: storage.get('ai-date-theme') === 'dark' ? 'dark' : 'light',
        sidebarCollapsed: storage.get('ai-date-sidebar-collapsed') === '1',
        railCollapsed: storage.get('ai-date-rail-collapsed') === '1',
        plannerOpen: storage.get('ai-date-planner-open') === '1',
        currentTab: storage.get('ai-date-planner-tab') === 'course' ? 'course' : 'todo',
        historyOpen: false,
        listRows: [],
        listError: false,
        edit: null,
        exporting: false,
        mutationPending: false,
        toastTimer: null
    };
    storage.set('ai-date-session-id', state.sessionId);
    // 旧试作版曾在本地缓存标题；正式版的历史以数据库为准。
    storage.remove('ai-date-conversation-cache');
    const shell = $('app-shell');
    const input = $('input');
    const messagesBox = $('messages');
    const mobile = () => window.matchMedia('(max-width: 850px)').matches;
    const overlayPlanner = () => window.matchMedia('(max-width: 1200px)').matches;

    function icon(name) {
        const svg = document.createElementNS('http://www.w3.org/2000/svg', 'svg');
        svg.setAttribute('class', 'icon');
        svg.setAttribute('aria-hidden', 'true');
        const use = document.createElementNS('http://www.w3.org/2000/svg', 'use');
        use.setAttribute('href', '#i-' + name);
        svg.append(use);
        return svg;
    }
    function node(tag, className, text) {
        const result = document.createElement(tag);
        if (className) result.className = className;
        if (text !== undefined) result.textContent = String(text);
        return result;
    }
    function toast(message) {
        const box = $('toast');
        box.textContent = message;
        box.hidden = false;
        window.clearTimeout(state.toastTimer);
        state.toastTimer = window.setTimeout(() => { box.hidden = true; }, 4800);
    }
    async function api(url, options = {}) {
        const headers = new Headers(options.headers || {});
        const token = storage.get('ai-date-api-token', '', true);
        if (token) headers.set('X-API-Token', token);
        const response = await fetch(url, { ...options, headers });
        let result;
        try { result = await response.json(); }
        catch (_) { throw new Error('服务返回了无法读取的内容，请确认后端已启动。'); }
        if (response.status === 401 || result.code === 401) {
            throw new Error('请在左下角「设置」中填写正确的接口访问密钥。');
        }
        if (!response.ok || result.code !== 0) {
            throw new Error(result.message || '操作失败，请稍后重试。');
        }
        return result.data;
    }
    const jsonOptions = (method, body) => ({ method, headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body) });
    function errorMessage(error) {
        return error instanceof TypeError ? '暂时无法连接服务，请检查网络或后端是否已启动。' : (error.message || '操作失败，请稍后重试。');
    }
    function formatDateTime(value) {
        if (!value) return '';
        const date = new Date(value);
        if (Number.isNaN(date.getTime())) return String(value).replace('T', ' ').slice(0, 16);
        return date.toLocaleString('zh-CN', { year: 'numeric', month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit', hour12: false });
    }
    function shortTime(value) {
        if (!value) return '';
        const date = new Date(value);
        if (Number.isNaN(date.getTime())) return '';
        const today = new Date();
        return date.toDateString() === today.toDateString()
            ? date.toLocaleTimeString('zh-CN', { hour: '2-digit', minute: '2-digit', hour12: false })
            : (date.getMonth() + 1) + '/' + date.getDate();
    }
    function groupDate(value) {
        const date = new Date(value);
        if (!value || Number.isNaN(date.getTime())) return '更早';
        const today = new Date();
        const yesterday = new Date(); yesterday.setDate(today.getDate() - 1);
        if (date.toDateString() === today.toDateString()) return '今天';
        if (date.toDateString() === yesterday.toDateString()) return '昨天';
        return '更早';
    }
    function currentSummary() { return state.sessions.find(row => row.sessionId === state.sessionId); }
    function currentTitle() {
        const title = currentSummary()?.title || state.messages.find(row => row.role === 'user')?.content || '新对话';
        return Array.from(String(title).replace(/\s+/g, ' ').trim()).slice(0, 48).join('') || '新对话';
    }
    function updateTitle() {
        $('today').textContent = new Date().toLocaleDateString('zh-CN', {month:'long', day:'numeric', weekday:'long'});
        $('conversation-title').textContent = currentTitle();
        $('conversation-title').title = currentTitle();
        const count = currentSummary()?.messageCount;
        $('conversation-subtitle').textContent = count ? count + ' 条消息 · 随时接着聊' : '日程助手';
        document.title = (currentTitle() === '新对话' ? '' : currentTitle() + ' · ') + '日常智能管家';
        const visibleCount = state.messages.filter(row => !row.uiOnly && ['user', 'assistant'].includes(row.role)).length;
        $('history-notice').hidden = !(Number(count || 0) > visibleCount && !state.pending.has(state.sessionId) && !state.historyLoading);
    }
    function applyTheme(theme) {
        state.theme = theme === 'light' ? 'light' : 'dark';
        document.documentElement.dataset.theme = state.theme;
        storage.set('ai-date-theme', state.theme);
        const label = state.theme === 'dark' ? '切换为白色外观' : '切换为黑色外观';
        $('theme-toggle').title = label;
        $('theme-toggle').setAttribute('aria-label', label);
        $('theme-icon').setAttribute('href', state.theme === 'dark' ? '#i-sun' : '#i-moon');
        document.querySelectorAll('[data-theme-choice]').forEach(button => button.setAttribute('aria-pressed', String(button.dataset.themeChoice === state.theme)));
    }
    function updateDrawers() {
        shell.classList.toggle('sidebar-collapsed', state.sidebarCollapsed);
        shell.classList.toggle('history-open', state.historyOpen);
        shell.classList.toggle('planner-open', state.plannerOpen);
        $('planner').hidden = !state.plannerOpen;
        const historyExpanded = mobile() ? state.historyOpen : !state.sidebarCollapsed;
        $('sidebar-toggle').setAttribute('aria-expanded', String(historyExpanded));
        const title = historyExpanded ? '收起聊天记录' : '展开聊天记录';
        $('sidebar-toggle').setAttribute('aria-label', title);
        $('sidebar-toggle').title = title;
        $('mobile-menu').setAttribute('aria-expanded', String(state.historyOpen));
        $('workbench-toggle').setAttribute('aria-expanded', String(state.plannerOpen));
        $('drawer-scrim').hidden = !(mobile() && state.historyOpen || overlayPlanner() && state.plannerOpen);
        // 移动抽屉关闭后，不让键盘焦点落入屏幕外的导航。
        $('history-sidebar').inert = mobile() && !state.historyOpen;
        $('workspace').inert = mobile() && state.historyOpen || overlayPlanner() && state.plannerOpen;
        if (overlayPlanner() && state.plannerOpen) $('history-sidebar').inert = true;
    }
    function toggleSidebar() {
        if (mobile()) {
            state.historyOpen = !state.historyOpen;
            if (state.historyOpen) state.plannerOpen = false;
        } else {
            state.sidebarCollapsed = !state.sidebarCollapsed;
            storage.set('ai-date-sidebar-collapsed', state.sidebarCollapsed ? '1' : '0');
        }
        updateDrawers();
        if (mobile()) (state.historyOpen ? $('sidebar-toggle') : $('mobile-menu')).focus();
    }
    function closeDrawers() {
        const wasHistory = state.historyOpen;
        state.historyOpen = false;
        if (overlayPlanner()) state.plannerOpen = false;
        updateDrawers();
        (wasHistory ? $('mobile-menu') : $('workbench-toggle')).focus();
    }
    function setRailCollapsed(collapsed) {
        state.railCollapsed = collapsed;
        $('utility-rail').classList.toggle('rail-collapsed', collapsed);
        $('rail-toggle').setAttribute('aria-expanded', String(!collapsed));
        $('rail-toggle').setAttribute('aria-label', collapsed ? '展开快捷工具' : '收起快捷工具');
        $('rail-toggle').title = collapsed ? '展开快捷工具' : '收起快捷工具';
        storage.set('ai-date-rail-collapsed', collapsed ? '1' : '0');
    }
    function setPlannerOpen(open, tab = state.currentTab) {
        state.plannerOpen = open;
        if (open) state.historyOpen = false;
        // 小屏幕不会在刷新后自动弹出遮挡聊天的工作台。
        if (!overlayPlanner()) storage.set('ai-date-planner-open', open ? '1' : '0');
        updateDrawers();
        if (open) {
            switchTab(tab);
            if (overlayPlanner()) $('planner-close').focus();
        } else $('workbench-toggle').focus();
    }
    function openDialog(id) {
        const dialog = $(id);
        if (!dialog.open) dialog.showModal();
    }
    function closeDialog(id) { $(id).close(); }
    function resizeInput() {
        input.style.height = 'auto';
        input.style.height = Math.min(180, Math.max(35, input.scrollHeight)) + 'px';
    }
    const files = new Map();
    const reading = new Set();
    const deleting = new Set();
    const prompts = [...document.querySelectorAll('[data-prompt]')].map(el => el.dataset.prompt);
    prompts.push('今天有哪些待办？', '明天有什么课？', '明天有哪些空闲时间？', '记住：清除');
    function suggest() {
        const prefix = input.value.trim();
        const button = $('completion');
        const recent = state.messages.slice(-30).reverse()
            .filter(m => m.role === 'user' && m.content?.length <= 80 && !m.content.startsWith('【附件：'))
            .map(m => m.content);
        const match = prefix && [...recent, ...prompts].find(text => text.startsWith(prefix) && text !== prefix);
        button.hidden = !match;
        button.textContent = match ? 'Tab 补全 · ' + match : '';
        button.dataset.value = match || '';
    }
    function syncActions() {
        suggest();
        const file = files.get(state.sessionId);
        $('attachment').hidden = !file;
        $('attachment').textContent = file ? '×  ' + file.name + ' · ' + (file.truncated ? '仅发送前 ' : '') + file.text.length + ' 字符' : '';
        $('attachment').title = '点击移除附件';
        const busy = state.pending.has(state.sessionId);
        const parsing = reading.has(state.sessionId);
        $('attach').disabled = busy || parsing;
        $('attach-label').textContent = parsing ? '正在解析…' : '添加文件';
        $('generate').disabled = busy || parsing;
        $('remember').disabled = busy || !!file;
        $('send').disabled = busy || parsing || deleting.has(state.sessionId) || state.historyLoading || state.historyError || (!input.value.trim() && !file);
        $('send').title = busy ? '正在等待回复' : state.historyLoading ? '正在加载对话' : '发送消息';
        $('export-open').disabled = busy || state.historyLoading || state.exporting || !state.messages.some(row => !row.uiOnly && ['user', 'assistant'].includes(row.role));
        const readOnly = state.messages.slice(-10).some(m => m.role === 'user' && m.content?.startsWith('【附件：'));
        $('composer-note').textContent = busy ? '正在整理回复，你可以先查看其他对话。' : file ? '附件将保存到聊天记录，真实模式下会发送给模型。请勿上传敏感信息。' : readOnly ? '文件问答期间暂停日程工具，需操作日程可新建对话。' : '重要日程，请记得核对日期和时间。';
    }
    function scrollToBottom() { $('message-scroll').scrollTop = $('message-scroll').scrollHeight; }
    function renderMessages(scroll = true) {
        const busy = state.pending.get(state.sessionId);
        const visible = state.messages.filter(row => ['user', 'assistant'].includes(row.role));
        const empty = visible.length === 0 && !busy;
        $('chat-area').classList.toggle('is-empty', empty);
        $('empty-state').hidden = !empty;
        $('message-scroll').hidden = empty;
        $('suggestions').hidden = !empty;
        messagesBox.replaceChildren();
        const rendering = [];
        visible.forEach(message => {
            const row = node('article', 'message-row ' + message.role + (message.uiOnly ? ' error' : ''));
            const meta = node('div', 'message-meta');
            if (message.role === 'assistant') meta.append(icon('logo'));
            meta.append(node('span', '', message.role === 'user' ? '我' : '智能管家'));
            if (message.createdAt) meta.append(node('time', '', shortTime(message.createdAt)));
            const bubble = node('div', 'message-bubble');
            if (message.role === 'user' || message.uiOnly) bubble.textContent = message.content || '';
            if (message.role === 'user' && message.content?.startsWith('【附件：')) {
                const [header, ...body] = message.content.split('\n\n--- 文件正文 ---\n');
                if (body.length) {
                    const [filename, ...question] = header.split('\n');
                    const details = node('details', 'file-preview');
                    details.append(node('summary', '', filename), node('div', '', body.join('\n\n--- 文件正文 ---\n')));
                    bubble.replaceChildren(node('div', '', question.join('\n')), details);
                }
            }
            row.append(meta, bubble);
            messagesBox.append(row);
            if (message.role === 'assistant' && !message.uiOnly) {
                if (message.id && message.content) addDownloadActions(row, message);
                rendering.push(renderRichReply(bubble, message.content || '').catch(() => { bubble.textContent = message.content || ''; }));
            }
        });
        if (busy) {
            const row = node('article', 'message-row assistant pending');
            const meta = node('div', 'message-meta'); meta.append(icon('logo'), node('span', '', '智能管家'));
            const thinking = node('div', 'thinking');
            const dots = node('span', 'thinking-dots');
            for (let i = 0; i < 3; i++) dots.append(node('span'));
            thinking.append(dots, node('span', '', '正在思考'));
            row.append(meta, thinking); messagesBox.append(row);
        }
        updateTitle(); syncActions();
        if (scroll) {
            scrollToBottom();
            const session = state.sessionId;
            Promise.allSettled(rendering).then(() => { if (session === state.sessionId) scrollToBottom(); });
        }
    }
    function renderSessions() {
        const box = $('conversation-list'); box.replaceChildren();
        const query = $('history-search').value.trim().toLocaleLowerCase();
        if (state.sessionError) {
            const error = node('div', 'sidebar-empty', state.sessionError);
            const retry = node('button', 'text-button', '重新加载'); retry.addEventListener('click', loadSessions);
            error.append(retry); box.append(error); return;
        }
        const rows = state.sessions.filter(row => !query || String(row.title || '').toLocaleLowerCase().includes(query));
        if (!rows.length) {
            box.append(node('div', 'sidebar-empty', state.sessionsLoading ? '正在加载对话…' : query ? '没有找到匹配的对话。' : '开始聊聊，你的对话会保存在这里。'));
            return;
        }
        const groups = new Map([['今天', []], ['昨天', []], ['更早', []]]);
        rows.forEach(row => groups.get(groupDate(row.updatedAt)).push(row));
        groups.forEach((items, label) => {
            if (!items.length) return;
            box.append(node('div', 'conversation-group', label));
            items.forEach(row => {
                const button = node('button', 'conversation-item' + (row.sessionId === state.sessionId ? ' active' : ''));
                button.dataset.sessionId = row.sessionId;
                button.title = row.title || '未命名对话';
                if (row.sessionId === state.sessionId) button.setAttribute('aria-current', 'true');
                button.append(node('span', 'conversation-label', row.title || '未命名对话'), node('span', 'conversation-time', shortTime(row.updatedAt)));
                button.addEventListener('click', () => selectConversation(row.sessionId));
                const wrap = node('div', 'session-row');
                const remove = node('button', 'icon-button small remove-chat');
                remove.title = '删除对话';
                remove.setAttribute('aria-label', '删除对话 ' + button.title);
                remove.append(icon('trash'));
                remove.addEventListener('click', () => removeChat(row));
                wrap.append(button, remove);
                box.append(wrap);
            });
        });
    }
    async function removeChat({sessionId, title}) {
        if (state.pending.has(sessionId)) return toast('回复完成后才能删除此对话。');
        if (deleting.has(sessionId) || !window.confirm('确定删除「' + title + '」？\n全部消息、附件和记忆将永久删除。')) return;
        deleting.add(sessionId);
        syncActions();
        try {
            await api('/api/chat/history?sessionId=' + encodeURIComponent(sessionId), {method:'DELETE'});
            files.delete(sessionId);
            state.sessions = state.sessions.filter(row => row.sessionId !== sessionId);
            if (state.sessionId === sessionId) newChat();
            storage.remove('ai-date-draft-' + sessionId, true);
            renderSessions();
            await loadSessions();
            toast('对话已删除');
        } catch (error) { toast(errorMessage(error)); }
        finally { deleting.delete(sessionId); syncActions(); }
    }
    async function loadSessions() {
        const epoch = ++state.sessionsEpoch;
        state.sessionsLoading = true;
        try {
            const rows = await api('/api/chat/sessions');
            if (!Array.isArray(rows)) throw new Error('无法读取聊天记录列表。');
            if (epoch !== state.sessionsEpoch) return;
            state.sessions = rows; state.sessionError = '';
        } catch (error) {
            if (epoch !== state.sessionsEpoch) return;
            state.sessionError = errorMessage(error);
        } finally {
            if (epoch === state.sessionsEpoch) { state.sessionsLoading = false; renderSessions(); updateTitle(); }
        }
    }
    function showHistoryError(message) {
        $('chat-error-text').textContent = message;
        $('chat-error').hidden = false;
    }
    async function loadHistory({ silent = false } = {}) {
        const epoch = ++state.historyEpoch;
        const session = state.sessionId;
        if (!silent) {
            state.historyLoading = true; state.historyError = false;
            $('chat-error').hidden = true; syncActions();
        }
        try {
            const rows = await api('/api/chat/history?sessionId=' + encodeURIComponent(session));
            if (epoch !== state.historyEpoch || session !== state.sessionId) return;
            if (!Array.isArray(rows)) throw new Error('无法读取当前会话。');
            state.messages = rows.filter(row => ['user', 'assistant'].includes(row.role));
            state.historyError = false; $('chat-error').hidden = true;
            renderMessages();
        } catch (error) {
            if (epoch !== state.historyEpoch || session !== state.sessionId) return;
            if (!silent) { state.historyError = true; showHistoryError(errorMessage(error)); }
        } finally {
            if (epoch === state.historyEpoch && session === state.sessionId) { state.historyLoading = false; updateTitle(); syncActions(); }
        }
    }
    function saveDraft() {
        // 只暂存当前标签页中尚未发送的草稿，不将聊天正文复制到 localStorage。
        const key = 'ai-date-draft-' + state.sessionId;
        if (input.value) storage.set(key, input.value, true); else storage.remove(key, true);
    }
    function restoreDraft() { input.value = storage.get('ai-date-draft-' + state.sessionId, '', true); resizeInput(); }
    async function selectConversation(sessionId) {
        if (!sessionId) return;
        if (state.sessionId !== sessionId) {
            saveDraft();
            state.sessionId = sessionId;
            storage.set('ai-date-session-id', sessionId);
            state.messages = []; state.historyError = false;
            // 切回正在生成的会话时复用发送时的消息，避免历史接口返回旧快照。
            ++state.historyEpoch;
            state.historyLoading = false;
            $('chat-error').hidden = true;
            const pending = state.pending.get(sessionId);
            if (pending) state.messages = pending.messages;
            restoreDraft(); renderMessages(); renderSessions();
            if (!pending) loadHistory();
        }
        state.historyOpen = false; updateDrawers();
    }
    function newChat() {
        saveDraft();
        ++state.historyEpoch;
        state.sessionId = makeSessionId();
        storage.set('ai-date-session-id', state.sessionId);
        state.messages = []; state.historyLoading = false; state.historyError = false;
        input.value = ''; resizeInput();
        $('chat-error').hidden = true;
        state.historyOpen = false; updateDrawers(); renderMessages(); renderSessions(); input.focus();
    }
    async function send(event) {
        if (event) event.preventDefault();
        const file = files.get(state.sessionId);
        const question = input.value.trim();
        const content = file ? '【附件：' + file.name + '】\n' + (question || '请总结这份文件的重点。') + '\n\n--- 文件正文 ---\n' + file.text : question;
        if (deleting.has(state.sessionId) || reading.has(state.sessionId)) return;
        if (!content || state.pending.has(state.sessionId) || state.historyLoading || state.historyError) return;
        if (file && question.startsWith('记住：')) return toast('请移除附件后单独设置偏好。');
        if (content === '记住：') return toast('请在记住：后写下你的偏好。');
        if (content.length > (file ? 15000 : 8000)) { toast(file ? '含附件总长度不能超过 15000 字符。' : '消息不能超过 8000 个字符。'); return; }
        const session = state.sessionId;
        const pending = { createdAt: new Date().toISOString() };
        files.delete(session);
        state.pending.set(session, pending);
        // 使发送前仍在等待的历史加载失效，避免覆盖乐观显示的用户消息。
        ++state.historyEpoch;
        const outgoing = { role: 'user', content, createdAt: pending.createdAt };
        state.messages.push(outgoing);
        pending.messages = state.messages;
        input.value = ''; saveDraft(); resizeInput();
        renderMessages(); input.focus();
        let reply;
        try {
            reply = await api('/api/chat', jsonOptions('POST', { sessionId: session, message: content }));
            if (state.sessionId === session) {
                state.messages.push({ role: 'assistant', id: reply?.id, toolName: reply?.toolName, content: reply?.reply || '助手没有返回文字内容。', createdAt: new Date().toISOString() });
            }
        } catch (error) {
            // 保留可编辑的问题和附件，失败消息不能计入已保存的历史。
            if (file && !files.has(session)) files.set(session, file);
            if (state.sessionId === session) {
                state.messages = state.messages.filter(row => row !== outgoing);
                state.messages.push({ role: 'assistant', content: '发送未完成：' + errorMessage(error) + '\n你可以检查连接后重新发送。', uiOnly: true });
                if (!input.value) { input.value = question; saveDraft(); resizeInput(); }
            } else {
                const key = 'ai-date-draft-' + session;
                if (!storage.get(key, '', true)) storage.set(key, question, true);
                toast('另一段对话发送未完成，已保留草稿，可切回后重试。');
            }
        } finally {
            state.pending.delete(session);
            if (state.sessionId === session) {
                renderMessages();
                if (reply) loadHistory({ silent: true });
            }
            loadSessions();
            if (state.plannerOpen) loadList();
        }
    }
    function fillPrompt(text) {
        input.value = text; saveDraft(); resizeInput(); syncActions();
        if ($('help-dialog').open) closeDialog('help-dialog');
        input.focus();
    }

    function switchTab(tab) {
        state.currentTab = tab === 'course' ? 'course' : 'todo';
        storage.set('ai-date-planner-tab', state.currentTab);
        ['todo', 'course'].forEach(name => {
            const active = name === state.currentTab;
            $('tab-' + name).classList.toggle('active', active);
            $('tab-' + name).setAttribute('aria-selected', String(active));
            $('tab-' + name).tabIndex = active ? 0 : -1;
        });
        $('list').setAttribute('aria-labelledby', 'tab-' + state.currentTab);
        loadList();
    }
    function actionButton(action, id, label, glyph, className = '') {
        const button = node('button', className);
        button.type = 'button'; button.dataset.action = action; button.dataset.id = String(id);
        button.setAttribute('aria-label', label); button.title = label;
        if (glyph) button.append(icon(glyph));
        if (action !== 'delete') button.append(node('span', '', label));
        return button;
    }
    function renderList() {
        const box = $('list'); box.replaceChildren();
        const course = state.currentTab === 'course';
        const rows = state.listRows;
        $('list-summary').textContent = course ? rows.length + ' 节课程' : rows.filter(row => row.status !== 1).length + ' 项未完成 · 共 ' + rows.length + ' 项';
        if (!rows.length) {
            const empty = node('div', 'empty');
            empty.append(icon(course ? 'calendar' : 'todo'), node('div', '', course ? '还没有课程安排' : '暂时没有待办事项'), node('div', '', course ? '添加课程后，会在这里显示。' : '试试在聊天中记下接下来要做的事。'));
            box.append(empty); return;
        }
        rows.forEach(row => {
            const item = node('article', 'item' + (!course && row.status === 1 ? ' done' : ''));
            const top = node('div', 'item-top');
            top.append(node('h3', 'title', course ? row.courseName : row.title));
            if (!course && row.status !== 1) top.append(node('span', 'priority' + (row.priority === 1 ? ' high' : ''), ({1:'高优先级',2:'中优先级',3:'低优先级'})[row.priority] || '待办'));
            item.append(top);
            if (course) {
                const time = [WEEK[row.dayOfWeek] || '', row.startTime || '', '–', row.endTime || ''].join(' ');
                item.append(node('div', 'meta', time));
                const details = [row.location, row.teacher, row.weeks].filter(Boolean).join(' · ');
                if (details) item.append(node('div', 'item-description', details));
            } else {
                item.append(node('div', 'meta', row.dueTime ? formatDateTime(row.dueTime) + ' 截止' : '未设置截止时间'));
                if (row.tags) item.append(node('div', 'item-description', row.tags));
                if (row.content) item.append(node('div', 'item-description', row.content));
            }
            const actions = node('div', 'item-actions');
            actions.append(actionButton('edit', row.id, '编辑', 'edit'));
            if (!course && row.status !== 1) actions.append(actionButton('complete', row.id, '标记完成', 'check'));
            actions.append(actionButton('delete', row.id, course ? '删除课程' : '删除待办', 'trash', 'delete-item'));
            item.append(actions); box.append(item);
        });
    }
    async function loadList() {
        const epoch = ++state.listEpoch;
        const tab = state.currentTab;
        $('list-summary').textContent = '正在加载…';
        $('list-refresh').disabled = true;
        try {
            const rows = await api(tab === 'course' ? '/api/courses' : '/api/todos');
            if (epoch !== state.listEpoch || tab !== state.currentTab) return;
            if (!Array.isArray(rows)) throw new Error('无法读取日程数据。');
            state.listRows = rows; state.listError = false; renderList();
        } catch (error) {
            if (epoch !== state.listEpoch || tab !== state.currentTab) return;
            state.listError = true; state.listRows = [];
            $('list-summary').textContent = '加载未完成';
            const empty = node('div', 'empty', errorMessage(error));
            const retry = node('button', 'text-button', '重新加载'); retry.addEventListener('click', loadList);
            empty.append(node('br'), retry); $('list').replaceChildren(empty);
        } finally {
            if (epoch === state.listEpoch) $('list-refresh').disabled = false;
        }
    }
    function editField(name, label, value, type = 'text', full = false, config = {}) {
        const wrap = node('div', 'edit-field' + (full ? ' full' : ''));
        const fieldLabel = node('label', '', label); fieldLabel.htmlFor = 'edit-field-' + name;
        const field = document.createElement(type === 'select' ? 'select' : 'input');
        field.id = 'edit-field-' + name; field.name = name;
        if (type === 'select') {
            config.options.forEach(([optionValue, optionLabel]) => {
                const option = node('option', '', optionLabel); option.value = optionValue; field.append(option);
            });
        } else field.type = type;
        field.value = value ?? '';
        if (config.required) field.required = true;
        if (config.maxLength) field.maxLength = config.maxLength;
        if (type === 'datetime-local') field.step = '1';
        wrap.append(fieldLabel, field); return wrap;
    }
    function openEditor(row, tab) {
        state.edit = { row: { ...row }, tab };
        $('edit-title').textContent = tab === 'course' ? '编辑课程' : '编辑待办';
        const fields = $('edit-fields'); fields.replaceChildren();
        if (tab === 'course') {
            fields.append(
                editField('courseName', '课程名称', row.courseName, 'text', true, {required:true, maxLength:128}),
                editField('dayOfWeek', '星期', row.dayOfWeek, 'select', true, {options: WEEK.slice(1).map((day, i) => [i+1,day])}),
                editField('startTime', '开始时间', row.startTime, 'time', false, {required:true}),
                editField('endTime', '结束时间', row.endTime, 'time', false, {required:true}),
                editField('location', '上课地点', row.location, 'text', false, {maxLength:128}),
                editField('teacher', '任课教师', row.teacher, 'text', false, {maxLength:64}),
                editField('weeks', '教学周（例如：1-16周）', row.weeks, 'text', true, {maxLength:64})
            );
        } else {
            fields.append(
                editField('title', '待办标题', row.title, 'text', true, {required:true, maxLength:255}),
                editField('dueTime', row.dueTime ? '截止时间' : '截止时间（可留空）', row.dueTime ? String(row.dueTime).replace(' ', 'T').slice(0,19) : '', 'datetime-local', true, {required: Boolean(row.dueTime)}),
                editField('priority', '优先级', row.priority ?? 2, 'select', false, {options:[[1,'高'],[2,'中'],[3,'低']]}),
                editField('tags', '标签（用逗号分隔）', row.tags, 'text', false, {maxLength:128}),
                editField('content', '详细内容', row.content, 'text', true)
            );
        }
        openDialog('edit-dialog');
    }
    async function saveEditor(event) {
        event.preventDefault();
        if (!state.edit || state.mutationPending) return;
        const { row, tab } = state.edit;
        const form = new FormData($('edit-form'));
        const value = name => String(form.get(name) || '').trim();
        let body;
        if (tab === 'course') {
            body = { courseName: value('courseName'), dayOfWeek: Number(value('dayOfWeek')), startTime: value('startTime'), endTime: value('endTime'), location: value('location'), teacher: value('teacher'), weeks: value('weeks') };
            if (!body.courseName) { toast('请填写课程名称。'); return; }
            if (body.startTime >= body.endTime) { toast('结束时间需要晚于开始时间。'); return; }
        } else {
            const due = value('dueTime');
            // 原后端 updateById 忽略 null 字段；不把未保存的清空操作误报为成功。
            if (row.dueTime && !due) { toast('已设置的截止时间暂不支持清空，请选择新的时间。'); return; }
            body = { title: value('title'), dueTime: due ? (due.length === 16 ? due + ':00' : due) : null, priority: Number(value('priority')), content: value('content'), tags: value('tags') };
            if (!body.title) { toast('请填写待办标题。'); return; }
        }
        state.mutationPending = true; $('edit-save').disabled = true;
        try {
            await api((tab === 'course' ? '/api/courses/' : '/api/todos/') + encodeURIComponent(row.id), jsonOptions('PUT', body));
            closeDialog('edit-dialog'); toast('修改已保存。'); await loadList();
        } catch (error) { toast(errorMessage(error)); }
        finally { state.mutationPending = false; $('edit-save').disabled = false; }
    }
    async function handleListAction(event) {
        const button = event.target.closest('button[data-action]');
        if (!button || state.mutationPending) return;
        const { action, id } = button.dataset;
        const row = state.listRows.find(item => String(item.id) === id);
        if (!row) return;
        const tab = state.currentTab;
        if (action === 'edit') { openEditor(row, tab); return; }
        if (action === 'delete' && !window.confirm('确定删除「' + (tab === 'course' ? row.courseName : row.title) + '」吗？')) return;
        state.mutationPending = true; button.disabled = true;
        try {
            if (action === 'complete') await api('/api/todos/' + encodeURIComponent(id) + '/status?status=1', { method: 'PUT' });
            else if (action === 'delete') await api((tab === 'course' ? '/api/courses/' : '/api/todos/') + encodeURIComponent(id), { method:'DELETE' });
            toast(action === 'complete' ? '已标记完成。' : '记录已删除。'); await loadList();
        } catch (error) { toast(errorMessage(error)); }
        finally { state.mutationPending = false; button.disabled = false; }
    }

    const labels = {docx:'Word', xlsx:'Excel', pptx:'PPT', pdf:'PDF', txt:'TXT', md:'Markdown'};
    let exportTarget = null;
    function chooseFormat(mode, message = null) {
        if (state.exporting) return;
        exportTarget = {mode, message, session:state.sessionId, title:currentTitle()};
        const generate = mode === 'generate';
        $('study-options').hidden = !generate;
        $('study-type').value = '';
        $('study-type').onchange();
        $('export-title').textContent = generate ? '生成文件' : message ? '下载这条回复' : '导出对话';
        $('export-title').nextElementSibling.textContent = generate ? '选择格式后，在输入框里说明你的需求。'
            : message ? '仅保存助手的这条回复。' : '保存当前会话中的全部提问和回复。';
        $('export-status').textContent = generate ? '发送后，下载链接会出现在回复下方。'
            : message ? '不会包含提问或其他消息。' : '不包含工具调用日志。';
        openDialog('export-dialog');
    }
    function downloadUrl(session, format, message) {
        const id = message ? '&messageId=' + encodeURIComponent(message.id) : '';
        return '/api/chat/download?sessionId=' + encodeURIComponent(session) + '&format=' + format + id;
    }
    function addDownloadActions(row, message) {
        const group = node('div','file-actions');
        const session = state.sessionId;
        const format = message.toolName?.match(/^(?:local-)?file:(docx|xlsx|pptx|pdf|txt|md)$/)?.[1];
        if (format) {
            const link = node('a','file-link');
            link.href = downloadUrl(session,format,message);
            link.download = '星序-' + message.id + '.' + format;
            link.append(icon('download'),node('span','','下载 ' + labels[format] + ' 文件'));
            link.addEventListener('click', async event => {
                event.preventDefault();
                if (link.getAttribute('aria-busy') === 'true') return;
                link.setAttribute('aria-busy','true');
                try { await downloadBinary(session,format,message); }
                catch (error) { toast(errorMessage(error)); }
                finally { link.removeAttribute('aria-busy'); }
            });
            group.append(link);
        }
        const button = node('button','save-reply',format ? '其他格式' : '下载回复');
        button.addEventListener('click', () => chooseFormat('reply',message));
        group.append(button);
        row.append(group);
        if (message.toolName?.startsWith('local-file:')) {
            row.append(node('small','dialog-footnote','未开启真实模型，文件仅包含你提供的正文。'));
        }
    }
    function saveBlob(blob, name) {
        const url = URL.createObjectURL(blob);
        const anchor = document.createElement('a');
        anchor.href = url;
        anchor.download = name;
        document.body.append(anchor);
        anchor.click();
        anchor.remove();
        window.setTimeout(() => URL.revokeObjectURL(url), 30000);
    }
    async function downloadBinary(session,format,message) {
        const token = storage.get('ai-date-api-token','',true);
        const headers = token ? {'X-API-Token':token} : {};
        const response = await fetch(downloadUrl(session,format,message), {headers});
        if (!response.ok || !response.headers.get('content-disposition')?.startsWith('attachment')) {
            const result = await response.json().catch(() => null);
            throw new Error(result?.message || '文件生成失败，请重新登录或稍后重试。');
        }
        const blob = await response.blob();
        if (!blob.size) throw new Error('文件内容为空。');
        const title = message ? message.content.split('\n').find(line=>line.trim()) : exportTarget?.title;
        const name = Array.from((title || '').replace(/[\\/:*?"<>|#\u0000-\u001f]/g,' ').trim()).slice(0,32).join('');
        saveBlob(blob, '星序-' + (name || '对话') + '.' + format);
    }

    function buildExport(rows, format, title, exportedAt) {
        const header = format === 'md' ? '# ' : '';
        const lines = [header + title, '', '导出时间：' + formatDateTime(exportedAt), '应用：日常智能管家', ''];
        rows.forEach(message => {
            const label = message.role === 'user' ? '我' : '智能管家';
            const when = message.createdAt ? ' · ' + formatDateTime(message.createdAt) : '';
            lines.push(format === 'md' ? '## ' + label + when : '【' + label + '】' + when, '', message.content ?? '', '', '---', '');
        });
        return lines.join('\n');
    }
    async function exportConversation(format) {
        if (state.exporting || state.pending.has(state.sessionId)) return;
        const {mode,session,message,title} = exportTarget;
        if (mode === 'generate') {
            closeDialog('export-dialog');
            const prompt = input.value.replace(/^请生成 (Word|Excel|PPT|PDF|TXT|Markdown) 文件：/, '');
            const template = $('study-type').value;
            const next = '请生成 ' + labels[format] + ' 文件：' + (template ? '【' + template + '】' : '')
                + prompt.replace(/^【(参考答案与评分细则|模拟试卷)】/, '');
            if (next.length > input.maxLength) return toast('草稿较长，请先缩短内容。');
            fillPrompt(next);
            return;
        }
        state.exporting = true; syncActions();
        const cards = document.querySelectorAll('[data-export]'); cards.forEach(button => { button.disabled = true; });
        $('export-status').textContent = '正在读取完整对话…';
        try {
            if (message || !['txt','md'].includes(format)) {
                $('export-status').textContent = '文件生成中…';
                await downloadBinary(session,format,message);
                closeDialog('export-dialog');
                return;
            }
            const result = await api('/api/chat/export?sessionId=' + encodeURIComponent(session));
            if (!Array.isArray(result)) throw new Error('无法读取可导出的消息。');
            const rows = result.filter(row => ['user', 'assistant'].includes(row.role));
            if (!rows.length) throw new Error('这段对话还没有已保存的消息。');
            const time = new Date();
            const content = buildExport(rows, format, title, time.toISOString());
            const blob = new Blob(['\uFEFF', content], { type: format === 'md' ? 'text/markdown;charset=utf-8' : 'text/plain;charset=utf-8' });
            const date = [time.getFullYear(), String(time.getMonth()+1).padStart(2,'0'), String(time.getDate()).padStart(2,'0')].join('-');
            const name = Array.from(title.replace(/[\\/:*?"<>|\u0000-\u001f]/g, '_')).slice(0, 40).join('').replace(/[. ]+$/g, '') || '对话';
            saveBlob(blob,name + '-' + date + '.' + format);
            closeDialog('export-dialog'); toast('已导出 ' + rows.length + ' 条消息。');
        } catch (error) { $('export-status').textContent = errorMessage(error); }
        finally { state.exporting = false; cards.forEach(button => { button.disabled = false; }); syncActions(); }
    }
    function updateNotificationButton() {
        const enabled = storage.get('ai-date-notifications') === 'enabled';
        const allowed = 'Notification' in window && Notification.permission === 'granted';
        $('notify-enable').textContent = enabled && allowed ? '关闭浏览器提醒' : '开启浏览器提醒';
    }
    async function toggleNotifications() {
        if (!('Notification' in window)) { toast('当前浏览器不支持系统通知。'); return; }
        if (storage.get('ai-date-notifications') === 'enabled' && Notification.permission === 'granted') {
            storage.remove('ai-date-notifications'); updateNotificationButton(); toast('已关闭此浏览器上的提醒。'); return;
        }
        try {
            const permission = await Notification.requestPermission();
            if (permission === 'granted') {
                storage.set('ai-date-notifications', 'enabled'); updateNotificationButton();
                toast('提醒已开启，请保持网页打开。'); checkDueNotifications();
            } else toast('未获得通知权限，可在浏览器设置中允许通知。');
        } catch (_) { toast('通知权限请求失败，请检查浏览器设置。'); }
    }
    async function checkDueNotifications() {
        if (storage.get('ai-date-notifications') !== 'enabled' || !('Notification' in window) || Notification.permission !== 'granted') return;
        try {
            const rows = await api('/api/todos');
            if (!Array.isArray(rows)) return;
            const now = Date.now();
            rows.filter(row => row.status === 0 && row.dueTime).forEach(row => {
                const due = new Date(row.dueTime).getTime();
                const key = 'ai-date-notified-' + row.id + '-' + row.dueTime;
                if (due >= now && due - now <= 30 * 60 * 1000 && !storage.get(key)) {
                    new Notification('待办即将到期', { body: row.title + ' · ' + formatDateTime(row.dueTime) });
                    storage.set(key, '1');
                }
            });
        } catch (_) { /* 后台检查失败不打断当前对话，下个周期再检查。 */ }
    }
    async function saveToken(event) {
        event.preventDefault();
        const value = $('api-token-input').value.trim();
        if (value) storage.set('ai-date-api-token', value, true); else storage.remove('ai-date-api-token', true);
        closeDialog('settings-dialog'); toast('访问密钥设置已保存。');
        loadSessions(); loadHistory(); if (state.plannerOpen) loadList();
    }

    $('attach').onclick = () => $('file').click();
    $('attachment').onclick = () => { files.delete(state.sessionId); syncActions(); };
    $('remember').onclick = () => {
        if (files.has(state.sessionId)) return toast('请先移除附件再设置偏好。');
        if (!input.value.startsWith('记住：')) fillPrompt('记住：' + input.value);
        input.focus();
    };
    $('file').onchange = async event => {
        const file = event.target.files[0];
        event.target.value = '';
        if (!file) return;
        const session = state.sessionId;
        const extension = file.name.split('.').pop().toLowerCase();
        if (!file.name.includes('.') || !$('file').accept.split(',').includes('.' + extension))
            return toast('请选择 PDF、Office 文档、文本或代码文件，不支持压缩包。');
        if (!file.size || file.size > 5 * 1024 * 1024) return toast('请选择 5 MB 以内的非空文件。');
        const documentFile = ['pdf','doc','docx','xls','xlsx','ppt','pptx'].includes(extension);
        reading.add(session);
        syncActions();
        try {
            let text, truncated;
            if (documentFile) {
                const body = new FormData();
                body.append('file', file);
                ({text, truncated} = await api('/api/chat/document', {method:'POST', body}));
            } else {
                const raw = new TextDecoder('utf-8', {fatal:true}).decode(await file.arrayBuffer());
                if (!raw.trim() || raw.includes('\0')) return toast('请选择非空的 UTF-8 文本。');
                text = raw.slice(0,12000).replace(/[\uD800-\uDBFF]$/, '');
                truncated = raw.length > text.length;
            }
            if (session !== state.sessionId || deleting.has(session) || state.pending.has(session)) return;
            if (truncated && !window.confirm('文件较长，只能附上前 ' + text.length + ' 个字符。继续吗？')) return;
            files.set(session, {name:file.name.replace(/[\r\n]/g,' '), text, truncated});
            input.focus();
        } catch (error) {
            toast(documentFile ? errorMessage(error) : '无法读取，请检查文件是否为 UTF-8 文本。');
        } finally {
            reading.delete(session);
            syncActions();
        }
    };
    $('completion').onclick = () => fillPrompt($('completion').dataset.value);
    $('composer-form').addEventListener('submit', send);
    input.addEventListener('input', () => { resizeInput(); syncActions(); saveDraft(); });
    input.addEventListener('keydown', event => {
        if (event.key === 'Tab' && !event.shiftKey && !event.isComposing && !$('completion').hidden) {
            event.preventDefault(); $('completion').click();
        }
        if (event.key === 'Escape') $('completion').hidden = true;
        // 中文输入法确认候选字的 Enter 不触发发送。
        if (event.key === 'Enter' && !event.shiftKey && !event.isComposing && event.keyCode !== 229) { event.preventDefault(); send(); }
    });
    $('new-chat').addEventListener('click', newChat);
    $('sidebar-toggle').addEventListener('click', toggleSidebar);
    $('mobile-menu').addEventListener('click', toggleSidebar);
    $('drawer-scrim').addEventListener('click', closeDrawers);
    $('rail-toggle').addEventListener('click', () => setRailCollapsed(!state.railCollapsed));
    $('theme-toggle').addEventListener('click', () => applyTheme(state.theme === 'dark' ? 'light' : 'dark'));
    $('workbench-toggle').addEventListener('click', () => setPlannerOpen(!state.plannerOpen));
    $('planner-close').addEventListener('click', () => setPlannerOpen(false));
    document.querySelectorAll('[data-open-tab]').forEach(button => button.addEventListener('click', () => setPlannerOpen(true, button.dataset.openTab)));
    document.querySelectorAll('[data-tab]').forEach(button => button.addEventListener('click', () => switchTab(button.dataset.tab)));
    document.querySelectorAll('[data-tab]').forEach(button => button.addEventListener('keydown', event => {
        if (event.key === 'ArrowLeft' || event.key === 'ArrowRight') {
            event.preventDefault(); switchTab(state.currentTab === 'todo' ? 'course' : 'todo'); $('tab-' + state.currentTab).focus();
        }
    }));
    $('search-toggle').addEventListener('click', () => {
        const box = $('history-search-wrap'); box.hidden = !box.hidden;
        $('search-toggle').setAttribute('aria-expanded', String(!box.hidden));
        if (!box.hidden) $('history-search').focus();
        else { $('history-search').value = ''; renderSessions(); }
    });
    $('history-search').addEventListener('input', renderSessions);
    $('history-retry').addEventListener('click', () => loadHistory());
    $('list-refresh').addEventListener('click', loadList);
    $('list').addEventListener('click', handleListAction);
    $('edit-form').addEventListener('submit', saveEditor);
    $('export-open').addEventListener('click', () => chooseFormat('conversation'));
    $('study-type').onchange = () => {
        document.querySelectorAll('[data-export]').forEach(button => {
            button.hidden = !!$('study-type').value && !['docx','pdf','md'].includes(button.dataset.export);
        });
    };
    $('generate').addEventListener('click', () => chooseFormat('generate'));
    $('help-open').addEventListener('click', () => openDialog('help-dialog'));
    $('settings-open').addEventListener('click', () => {
        $('api-token-input').value = storage.get('ai-date-api-token', '', true);
        updateNotificationButton(); openDialog('settings-dialog');
    });
    document.querySelectorAll('[data-theme-choice]').forEach(button => button.addEventListener('click', () => applyTheme(button.dataset.themeChoice)));
    document.querySelectorAll('[data-close-dialog]').forEach(button => button.addEventListener('click', () => closeDialog(button.dataset.closeDialog)));
    document.querySelectorAll('[data-prompt]').forEach(button => button.addEventListener('click', () => fillPrompt(button.dataset.prompt)));
    document.querySelectorAll('[data-export]').forEach(button => button.addEventListener('click', () => exportConversation(button.dataset.export)));
    document.querySelectorAll('dialog').forEach(dialog => dialog.addEventListener('click', event => {
        const rect = dialog.getBoundingClientRect();
        if (event.target === dialog && (event.clientX < rect.left || event.clientX > rect.right || event.clientY < rect.top || event.clientY > rect.bottom)) dialog.close();
    }));
    $('notify-enable').addEventListener('click', toggleNotifications);
    $('token-form').addEventListener('submit', saveToken);
    document.addEventListener('keydown', event => {
        if (event.key === 'Escape' && !document.querySelector('dialog[open]') && (state.historyOpen || overlayPlanner() && state.plannerOpen)) closeDrawers();
        // 抽屉打开时保持键盘焦点在可见区域；Esc 可返回聊天。
        if (event.key === 'Tab' && !document.querySelector('dialog[open]')) {
            const drawer = mobile() && state.historyOpen ? $('history-sidebar') : overlayPlanner() && state.plannerOpen ? $('planner') : null;
            if (drawer) {
                const items = [...drawer.querySelectorAll('button:not([disabled]),a[href],input:not([disabled])')].filter(element => element.getClientRects().length && element.tabIndex >= 0);
                const first = items[0], last = items[items.length - 1];
                if (items.length && event.shiftKey && document.activeElement === first) { event.preventDefault(); last.focus(); }
                else if (items.length && !event.shiftKey && document.activeElement === last) { event.preventDefault(); first.focus(); }
            }
        }
    });
    window.addEventListener('resize', () => { if (!mobile()) state.historyOpen = false; updateDrawers(); resizeInput(); });
    window.addEventListener('storage', event => { if (event.key === 'ai-date-theme') applyTheme(event.newValue); });
    window.addEventListener('beforeunload', saveDraft);

    applyTheme(state.theme); setRailCollapsed(state.railCollapsed);
    if (overlayPlanner()) state.plannerOpen = false;
    updateDrawers(); restoreDraft(); renderMessages(); renderSessions();
    loadHistory(); loadSessions();
    if (state.plannerOpen) switchTab(state.currentTab);
    checkDueNotifications();
    window.setInterval(checkDueNotifications, 5 * 60 * 1000);
})();
