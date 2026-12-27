'use strict';
    // 生成受控 DOM 节点，不使用模型输出作为 innerHTML，避免 XSS。
    function makeReplyNode(tag, className, text) {
        const node = document.createElement(tag);
        if (className) node.className = className;
        if (text !== undefined) node.textContent = text;
        return node;
    }

    // 将常用 LaTeX 表达式转换成可阅读的 Unicode 文本，用于 MathJax 加载失败时。
    function readableMath(raw) {
        let s = String(raw || '').trim();
        if ((s.startsWith('\\(') && s.endsWith('\\)')) ||
            (s.startsWith('\\[') && s.endsWith('\\]'))) {
            s = s.slice(2, -2).trim();
        }
        if (s.startsWith('$$') && s.endsWith('$$')) {
            s = s.slice(2, -2).trim();
        }

        function parseBraced(src, from) {
            if (src[from] !== '{') return null;
            let depth = 0;
            for (let k = from; k < src.length; k++) {
                if (src[k] === '{') depth++;
                if (src[k] === '}') {
                    depth--;
                    if (depth === 0) return { body: src.slice(from + 1, k), next: k + 1 };
                }
            }
            return null;
        }

        // 2×2 及常见多行矩阵，在缺少公式引擎时用 [行; 行] 表示。
        s = s.replace(/\\begin\{([pbBvV]?matrix)\}([\s\S]*?)\\end\{\1\}/g,
            (_, __, body) => '[' + body.trim().split(/\\\\/).map(
                row => row.split('&').map(cell => readableMath(cell.trim())).join(', ')
            ).join('; ') + ']');

        // 分数可能包含嵌套括号，逐层读取，避免直接显示 \frac 源码。
        let cursor = 0, combined = '';
        const fraction = /\\(?:dfrac|tfrac|frac)\{/g;
        let match;
        while ((match = fraction.exec(s)) !== null) {
            const numerator = parseBraced(s, match.index + match[0].length - 1);
            const denominator = numerator && parseBraced(s, numerator.next);
            if (!denominator) continue;
            combined += s.slice(cursor, match.index) +
                '(' + readableMath(numerator.body) + ')/(' + readableMath(denominator.body) + ')';
            cursor = denominator.next;
            fraction.lastIndex = cursor;
        }
        if (cursor > 0) s = combined + s.slice(cursor);

        s = s.replace(/\\(?:sum|prod)_\{([^{}]+)\}\^\{([^{}]+)\}/g,
            (_, lower, upper) => '∑(' + readableMath(lower) + '→' + readableMath(upper) + ')');

        const superscript = { '0':'⁰','1':'¹','2':'²','3':'³','4':'⁴','5':'⁵','6':'⁶','7':'⁷',
            '8':'⁸','9':'⁹','n':'ⁿ','i':'ⁱ','T':'ᵀ','t':'ᵗ','+':'⁺','-':'⁻','=':'⁼',
            '(':'⁽',')':'⁾' };
        const subscript = { '0':'₀','1':'₁','2':'₂','3':'₃','4':'₄','5':'₅','6':'₆','7':'₇',
            '8':'₈','9':'₉','i':'ᵢ','j':'ⱼ','k':'ₖ','n':'ₙ','m':'ₘ','p':'ₚ',
            '+':'₊','-':'₋','=':'₌','(':'₍',')':'₎' };
        function mapScript(kind, content) {
            const map = kind === '^' ? superscript : subscript;
            const chars = Array.from(content);
            return chars.every(ch => Object.hasOwn(map, ch))
                ? chars.map(ch => map[ch]).join('')
                : (kind === '^' ? '^(' : '_(') + content + ')';
        }
        s = s.replace(/([_^])\{([^{}]*)\}/g, (_, kind, part) => mapScript(kind, part));
        s = s.replace(/([_^])([a-zA-Z0-9+-])/g, (_, kind, part) => mapScript(kind, part));

        const commands = {
            times:'×', cdot:'·', div:'÷', pm:'±', sum:'∑', prod:'∏',
            int:'∫', sqrt:'√', infty:'∞', neq:'≠', ne:'≠',
            ge:'≥', geq:'≥', le:'≤', leq:'≤', approx:'≈',
            iff:'⇔', to:'→', rightarrow:'→', Rightarrow:'⇒',
            leftrightarrow:'↔', Leftrightarrow:'⇔',
            ldots:'…', cdots:'…', dots:'…', quad:' ', qquad:'  ',
            alpha:'α', beta:'β', gamma:'γ', delta:'δ', Delta:'Δ',
            theta:'θ', lambda:'λ', mu:'μ', pi:'π', sigma:'σ',
            in:'∈', forall:'∀', exists:'∃', det:'det',
            left:'', right:'', mathrm:'', text:'', operatorname:''
        };
        s = s.replace(/\\([a-zA-Z]+)/g, (_, name) =>
            Object.hasOwn(commands, name) ? commands[name] : name);
        return s.replace(/[{}]/g, '').replace(/\s{3,}/g, '  ').trim();
    }

    function appendReplyText(parent, text) {
        // 时间在日程回复中标蓝，普通文本始终走 textContent。
        const timePattern = /\b\d{1,2}:\d{2}(?:\s*[-—–~～至]\s*\d{1,2}:\d{2})?\b/g;
        let last = 0, matched;
        while ((matched = timePattern.exec(text)) !== null) {
            if (matched.index > last)
                parent.appendChild(document.createTextNode(text.slice(last, matched.index)));
            parent.appendChild(makeReplyNode('span', 'reply-time', matched[0]));
            last = matched.index + matched[0].length;
        }
        if (last < text.length) parent.appendChild(document.createTextNode(text.slice(last)));
    }

    function appendReplyInline(parent, text, mathNodes) {
        // 支持 Markdown 加粗、行内代码以及 \( ... \)，均不显示原始控制标记。
        const token = /(\\\([\s\S]*?\\\)|\*\*[^*\n]+?\*\*|__[^_\n]+?__|`[^`\n]+`)/g;
        let last = 0, match;
        while ((match = token.exec(text)) !== null) {
            if (match.index > last) appendReplyText(parent, text.slice(last, match.index));
            const value = match[0];
            if (value.startsWith('\\(')) {
                const node = makeReplyNode('span', 'reply-math-inline', value);
                node.dataset.texSource = value;
                mathNodes.push(node);
                parent.appendChild(node);
            } else if (value.startsWith('**') || value.startsWith('__')) {
                const node = makeReplyNode('strong', 'reply-strong');
                appendReplyText(node, value.slice(2, -2));
                parent.appendChild(node);
            } else {
                parent.appendChild(makeReplyNode('code', 'reply-inline-code', value.slice(1, -1)));
            }
            last = match.index + value.length;
        }
        if (last < text.length) appendReplyText(parent, text.slice(last));
    }

    function looksLikeEquation(line) {
        const s = line.trim();
        if (s.length < 3 || s.length > 180) return false;
        const chinese = (s.match(/[\u3400-\u9fff]/g) || []).length;
        const hasMath = /[=＝≠≤≥≈∑√∫]|\\(?:frac|sum|begin|sqrt|times)/.test(s);
        // 中文较多时不应把整段解释误识别成数学公式。
        return hasMath && chinese <= Math.max(3, s.length * 0.15);
    }

    function isMarkdownTableDivider(line) {
        const cells = line.trim().replace(/^\|/, '').replace(/\|$/, '').split('|');
        return cells.length >= 2 && cells.every(cell => /^:?-{3,}:?$/.test(cell.trim()));
    }

    function splitMarkdownCells(line) {
        return line.trim().replace(/^\|/, '').replace(/\|$/, '')
            .split('|').map(cell => cell.trim());
    }

    async function renderRichReply(container, reply) {
        container.replaceChildren();
        const lines = String(reply ?? '').replace(/\r\n?/g, '\n').split('\n');
        const mathNodes = [];
        let lastWasGap = false;

        function addGap() {
            if (container.childNodes.length && !lastWasGap) {
                container.appendChild(makeReplyNode('div', 'reply-gap'));
                lastWasGap = true;
            }
        }
        function appendBlock(block) {
            container.appendChild(block);
            lastWasGap = false;
        }
        function addMathBlock(value) {
            const node = makeReplyNode('div', 'reply-equation', value);
            node.dataset.texSource = value;
            mathNodes.push(node);
            appendBlock(node);
        }

        for (let i = 0; i < lines.length; i++) {
            const originalLine = lines[i];
            const trimmed = originalLine.trim();

            if (!trimmed) {
                addGap();
                continue;
            }

            // 代码围栏去掉 ``` 并渲染成可读的代码块。
            if (/^```/.test(trimmed)) {
                const codeLines = [];
                while (++i < lines.length && !/^```/.test(lines[i].trim())) {
                    codeLines.push(lines[i]);
                }
                appendBlock(makeReplyNode('pre', 'reply-code', codeLines.join('\n')));
                continue;
            }

            // 单独成行或跨多行的 LaTeX 公式，不再把 \[ 和 \] 原样显示。
            if (/^(\\\[|\$\$)/.test(trimmed)) {
                const closing = trimmed.startsWith('\\[') ? '\\]' : '$$';
                let formula = trimmed;
                while (!formula.endsWith(closing) && i + 1 < lines.length) {
                    formula += '\n' + lines[++i];
                }
                addMathBlock(formula);
                continue;
            }

            // Markdown 表格转成真正的表格（不再显示 |---|）。
            if (trimmed.includes('|') && i + 1 < lines.length &&
                isMarkdownTableDivider(lines[i + 1])) {
                const tableWrap = makeReplyNode('div', 'reply-table-wrap');
                const table = makeReplyNode('table', 'reply-table');
                const header = makeReplyNode('thead');
                const headerRow = makeReplyNode('tr');
                splitMarkdownCells(originalLine).forEach(cell => {
                    const th = makeReplyNode('th');
                    appendReplyInline(th, cell, mathNodes);
                    headerRow.appendChild(th);
                });
                header.appendChild(headerRow);
                table.appendChild(header);
                const tbody = makeReplyNode('tbody');
                i++; // 跳过 |---| 表头分隔线
                while (i + 1 < lines.length && lines[i + 1].trim().includes('|')) {
                    const row = makeReplyNode('tr');
                    splitMarkdownCells(lines[++i]).forEach(cell => {
                        const td = makeReplyNode('td');
                        appendReplyInline(td, cell, mathNodes);
                        row.appendChild(td);
                    });
                    tbody.appendChild(row);
                }
                table.appendChild(tbody);
                tableWrap.appendChild(table);
                appendBlock(tableWrap);
                continue;
            }

            // 兼容 "# 标题"、"## 标题"、"一、标题" 等写法。
            const markdownTitle = /^#{1,6}\s+/.exec(trimmed);
            const cleaned = markdownTitle
                ? trimmed.replace(/^#{1,6}\s+/, '')
                : originalLine.replace(/^\s*#{1,6}(?=\s|$)\s*/, '');
            const text = cleaned.trim();
            const chineseTitle = /^(?:[一二三四五六七八九十]+[、.．]|[（(][一二三四五六七八九十]+[）)])\s*\S/.test(text);

            if (markdownTitle || chineseTitle) {
                const level = markdownTitle ? Math.min(markdownTitle[0].trim().length, 3) : 2;
                const heading = makeReplyNode('div', 'reply-heading level-' + level);
                appendReplyInline(heading, text, mathNodes);
                appendBlock(heading);
                continue;
            }

            // 重要提醒独立着色。
            if (/^(?:提醒|注意|重要|警告|截止时间|建议|⚠️)\s*[：:]/.test(text)) {
                const alert = makeReplyNode('div', 'reply-alert');
                appendReplyInline(alert, text, mathNodes);
                appendBlock(alert);
                continue;
            }

            // 普通列表：- 内容、* 内容、1. 内容等。
            const bullet = /^[-*•]\s+(.+)$/.exec(text);
            const numbered = /^(\d+)[.)、]\s+(.+)$/.exec(text);
            if (bullet || numbered) {
                const item = makeReplyNode('div',
                    'reply-list-item' + (numbered ? ' numbered' : ''));
                if (numbered) {
                    item.appendChild(makeReplyNode('span', 'reply-list-marker',
                        numbered[1] + '. '));
                }
                appendReplyInline(item, numbered ? numbered[2] : bullet[1], mathNodes);
                appendBlock(item);
                continue;
            }

            // 对单独一行的公式突出显示；若是 TeX 源码自动尝试数学排版。
            if (looksLikeEquation(text)) {
                if (/\\(?:frac|sum|begin|sqrt|times|cdot)/.test(text)) {
                    addMathBlock('\\[' + text + '\\]');
                } else {
                    const equation = makeReplyNode('div', 'reply-equation');
                    appendReplyInline(equation, text, mathNodes);
                    appendBlock(equation);
                }
                continue;
            }

            const line = makeReplyNode('div', 'reply-line');
            appendReplyInline(line, text, mathNodes);
            appendBlock(line);
        }

        // 只排版一次。若 MathJax 尚未加载或加载失败，降级为可读的 Unicode。
        if (mathNodes.length) {
            const mathJax = window.MathJax;
            if (mathJax && typeof mathJax.typesetPromise === 'function') {
                try {
                    await mathJax.startup.promise;
                    await mathJax.typesetPromise([container]);
                    return;
                } catch (error) {
                    console.warn('公式引擎排版失败，已使用可读文本兜底：', error);
                }
            }
            mathNodes.forEach(node => {
                if (node.isConnected && node.dataset.texSource) {
                    node.textContent = readableMath(node.dataset.texSource);
                }
            });
        }
    }
