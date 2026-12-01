/**
 * 族谱前端 - 核心模块
 * 定义全局命名空间 FT：共享常量、共享状态与纯工具函数。
 * 其余 ft 模块均须在本文件之后加载，运行时通过 FT.* 互相调用。
 *
 * @author Family-Tree
 * @date 2026-08-02
 */
(function () {
    'use strict';

    window.FT = window.FT || {};
    const FT = window.FT;

    // ========== 常量 ==========
    // 竖排窄高节点（古典牌位式）
    FT.NODE_WIDTH = 64;
    FT.NODE_HEIGHT = 132;
    FT.SPOUSE_GAP = 14;
    FT.H_GAP = 36;
    FT.V_GAP = 48;

    // 古典配色（作为节点绶带/边框的强调色）
    FT.COLOR_MAP = {
        'default': '#5b6b7c',       // 藏青
        'paternal': '#a63a2b',      // 朱砂
        'maternal': '#a0522d',      // 赭石
        'spouse_family': '#6b4f8a', // 紫
        'adopted': '#3a6b4f',       // 松绿
        'highlight': '#a63d5c'      // 胭脂
    };

    // 已故节点：墨灰（覆盖 colorLabel）
    FT.DECEASED_COLOR = '#9a968c';
    // 宣纸底色与墨色
    FT.PAPER_COLOR = '#faf5e6';
    FT.PAPER_DECEASED = '#ddd9cd';
    FT.INK_COLOR = '#2b2622';
    FT.INK_DECEASED = '#77736a';

    // 楷体字体栈：导出 SVG 为独立文档不携带页面 CSS，文本需内联 font-family
    FT.FONT_KAI = '"Kaiti SC", "STKaiti", "KaiTi", "BiauKai", "Noto Serif SC", "Songti SC", "SimSun", serif';

    // 配偶连线爱心（24x24 视图坐标）
    FT.HEART_PATH = 'M12 21.35l-1.45-1.32C5.4 15.36 2 12.28 2 8.5 ' +
        '2 5.42 4.42 3 7.5 3c1.74 0 3.41.81 4.5 2.09C13.09 3.81 14.76 3 16.5 3 ' +
        '19.58 3 22 5.42 22 8.5c0 3.78-3.4 6.86-8.55 11.54L12 21.35z';
    // 离异：爱心上的锯齿裂痕
    FT.HEART_CRACK = 'M12 4.5 L10 9 L14 12 L9.5 15.5 L12 20';

    FT.COLOR_OPTIONS = [
        {code: 'default', label: '默认'},
        {code: 'paternal', label: '父系'},
        {code: 'maternal', label: '母系'},
        {code: 'spouse_family', label: '姻亲'},
        {code: 'adopted', label: '过继'},
        {code: 'highlight', label: '高亮'}
    ];

    // 祭奠动效持续时长（毫秒），与 CSS 动画时长保持一致
    FT.OFFERING_FX_DURATION = 2400;

    // ========== 状态 ==========
    // 全部可变状态集中于此，各模块经 FT.state 读写，避免跨文件闭包共享
    FT.state = {
        treeData: [],
        currentUser: null,
        contextNodeId: null,
        collapsedNodes: new Set(),
        // 世代号 → 辈分名（字辈）映射，loadTree 时刷新
        generationNames: {},
        // 辈分管理行列布局
        generationCols: 5,
        generationRows: 5,
        // 当前被点击高亮的辈分（世代号），null 表示未高亮
        highlightedGeneration: null,
        // 只看健在（隐藏已故节点）开关
        hideDeceased: false,
        // 隐藏外嫁开关：女性（女儿）外嫁后配偶与子女归属夫家，隐藏其家支不显示
        hideMarryOut: false,
        // 布局方向：'tb' 上下（世代从上到下） | 'lr' 左→右（始祖居最左） | 'rl' 右→左（始祖居最右，传统阅读方向）
        layoutDirection: 'tb',
        // 后代计数记忆化缓存（每次渲染前清空）
        descendantMemo: new Map(),
        // D3 主绘制组（导出时临时指向导出组）
        gMain: null,
        // D3 缩放行为
        zoom: null
    };

    // 当前用户是否族长/管理员：登录后由 /api/auth/current 的 familyRole 判定，
    // 仅用于隐藏"整族级"入口（智能录入/问答/OCR/快照管理）；
    // 后端各接口仍独立强校验，此处仅优化体验，不作为安全边界。
    FT.state.isManager = false;

    // 是否横向布局（世代沿水平方向展开，同代成员竖向堆叠）
    function isHorizontal() {
        return FT.state.layoutDirection !== 'tb';
    }

    // ========== XSS 防护：HTML 转义 ==========
    // 将用户数据插入 HTML 文本节点前必须经 escapeHtml；插入属性值前必须经 escapeAttr。
    function escapeHtml(value) {
        return String(value == null ? '' : value)
            .replace(/&/g, '&amp;')
            .replace(/</g, '&lt;')
            .replace(/>/g, '&gt;')
            .replace(/"/g, '&quot;')
            .replace(/'/g, '&#39;');
    }

    function escapeAttr(value) {
        return escapeHtml(value);
    }

    // 构建颜色标注下拉选项 HTML；selectedCode 可选，传入时对应选项标记 selected。
    function buildColorOptions(selectedCode) {
        return FT.COLOR_OPTIONS.map(function (c) {
            const sel = c.code === selectedCode ? ' selected' : '';
            return '<option value="' + c.code + '"' + sel + '>' + c.label + '</option>';
        }).join('');
    }

    function isDeceased(node) {
        return node.deathDate != null && node.deathDate !== '';
    }

    // 在树中按 ID 查找节点
    function findNodeById(nodes, id) {
        for (let i = 0; i < nodes.length; i++) {
            if (nodes[i].id === id) { return nodes[i]; }
            const found = findNodeById(nodes[i].children || [], id);
            if (found) { return found; }
        }
        return null;
    }

    // 按 id 查找节点，查找范围覆盖主节点、其配偶（spouses）及递归子女。
    // 用于"添加配偶"等场景：右键目标可能是主节点，也可能是配偶节点。
    function findNodeIncludeSpouseById(nodes, id) {
        for (let i = 0; i < nodes.length; i++) {
            const node = nodes[i];
            if (node.id === id) { return node; }
            const spouses = node.spouses || [];
            for (let j = 0; j < spouses.length; j++) {
                if (spouses[j].id === id) { return spouses[j]; }
            }
            const found = findNodeIncludeSpouseById(node.children || [], id);
            if (found) { return found; }
        }
        return null;
    }

    // 排次转中文称谓（1=老大 2=老二 ... 10=老十，其余显示 第N）
    function birthOrderText(order) {
        const cn = ['', '老大', '老二', '老三', '老四', '老五', '老六', '老七', '老八', '老九', '老十'];
        return order >= 1 && order <= 10 ? cn[order] : '第' + order;
    }

    // 后代计数记忆化：layoutSubTree 对每个有子女的节点都会调用 countDescendants，
    // 朴素递归在整树渲染时退化为 O(n²)。按节点 id 记忆化（每次渲染前清空）降为 O(n)。
    function countDescendants(node) {
        const memo = FT.state.descendantMemo;
        const cached = memo.get(node.id);
        if (cached !== undefined) { return cached; }
        if (!node.children || node.children.length === 0) {
            memo.set(node.id, 0);
            return 0;
        }
        let count = node.children.length;
        node.children.forEach(function (child) {
            count += countDescendants(child);
        });
        memo.set(node.id, count);
        return count;
    }

    // 递归统计各世代人数（含配偶），返回 {世代号: 人数}
    function collectGenerationCounts(nodes, acc) {
        nodes.forEach(function (n) {
            if (n.generation != null) {
                acc[n.generation] = (acc[n.generation] || 0) + 1;
            }
            (n.spouses || []).forEach(function (sp) {
                if (sp.generation != null) {
                    acc[sp.generation] = (acc[sp.generation] || 0) + 1;
                }
            });
            collectGenerationCounts(n.children || [], acc);
        });
        return acc;
    }

    /**
     * 登录人在当前家族中的世代序号（第几世）。
     *
     * <p>辈分按家族维护，唯一权威来源是当前家族树中「标记为我」节点的 generation。
     * 账号级 sys_user.generation 副本因多家族覆写串辈（罗梦桃案例）已于 V39 删除，
     * 未绑定节点的登录人不高亮任何辈分字。</p>
     */
    function getMyGeneration() {
        const me = FT.state.currentUser;
        if (!me || !me.nodeId || !FT.state.treeData || !FT.state.treeData.length) { return null; }
        const mine = findNodeIncludeSpouseById(FT.state.treeData, me.nodeId);
        return mine && mine.generation != null ? mine.generation : null;
    }

    // ========== 轻提示（Toast） ==========
    // 非阻塞式消息提示，替代 alert()。支持 success/error/warning/info 四种类型。
    // 用法：FT.toast('操作成功', 'success') 或 FT.toast('操作失败')（默认 error）
    (function () {
        var container = null;
        // 相同文案的重复提示去重：api.js 会集中弹出业务错误，历史调用点的 else 分支
        // 可能对同一结果再次弹出，短时窗内相同 message+type 只展示一条，避免叠加。
        var lastToastKey = '';
        var lastToastTs = 0;
        var DEDUP_WINDOW_MS = 2000;
        function ensureContainer() {
            if (container && document.body.contains(container)) { return container; }
            container = document.createElement('div');
            container.id = 'toast-container';
            document.body.appendChild(container);
            return container;
        }

        function toast(message, type) {
            type = type || 'error';
            if (type === 'error') {
                var now = Date.now();
                var key = message + '|' + type;
                if (key === lastToastKey && now - lastToastTs < DEDUP_WINDOW_MS) {
                    lastToastTs = now;
                    return;
                }
                lastToastKey = key;
                lastToastTs = now;
            }
            var c = ensureContainer();
            var el = document.createElement('div');
            el.className = 'toast toast-' + type;
            el.textContent = message;
            c.appendChild(el);
            // 触发 reflow 后添加 show 类（CSS transition 需要）
            requestAnimationFrame(function () {
                el.classList.add('show');
            });
            // 3秒后自动消失
            setTimeout(function () {
                el.classList.remove('show');
                el.classList.add('fade-out');
                setTimeout(function () {
                    if (el.parentNode) { el.parentNode.removeChild(el); }
                }, 300);
            }, 3000);
        }

        FT.toast = toast;
    })();

    // ========== 会话写锁冲突排队重试 ==========
    // 各页面请求封装不同（api.js 用 FT.toast，portal/family-setup 用页面提示条），
    // 故只在此集中判定与等待，提示通道由调用方的 onQueue 回调与返回值决定。

    /** 闸门 409 透出的会话写锁剩余秒数头，与服务端 SessionWriteGateFilter 对齐 */
    var LOCK_REMAINING_HEADER = 'X-Session-Lock-Remaining';

    /** 锁剩余时间不超过该值才自动排队重试，否则说明确有长操作在跑，重试只会反复撞锁 */
    var LOCK_RETRY_MAX_WAIT = 2000;

    /** 锁释放到重发之间的缓冲，覆盖服务端写回会话的耗时 */
    var LOCK_RETRY_PAD = 200;

    /**
     * 读取 409 响应里的锁剩余毫秒数。
     *
     * @param {Response} res 首次响应
     * @returns {number|null} 没有该头说明是业务 409（数据冲突），返回 null 表示不该重试
     */
    function lockWaitMs(res) {
        var raw = res.headers.get(LOCK_REMAINING_HEADER);
        if (raw === null) {
            return null;
        }
        var seconds = parseInt(raw, 10);
        return isNaN(seconds) || seconds < 0 ? 0 : seconds * 1000;
    }

    /**
     * 写锁冲突时排队重试一次：等锁落地再原样重发，调用方的处理态因此不会提前结束。
     *
     * <p>闸门在业务层之前拒绝请求，重发不会重复执行任何写操作；只重试一次，避免慢操作期间请求堆积。</p>
     *
     * @param {Response|Promise<Response>} pending 首次响应，可直接传 fetch 的 Promise
     * @param {Function} resend 重发请求的函数
     * @param {Function} [onQueue] 开始排队时的回调，供调用方展示处理态
     * @returns {Promise<{res: Response|null, waitMs: number}>} res 为 null 表示未重试，waitMs 为建议等待时长
     */
    async function retryAfterLock(pending, resend, onQueue) {
        var res = await pending;
        if (res.status !== 409) {
            return {res: res, waitMs: 0};
        }
        var wait = lockWaitMs(res);
        if (wait === null) {
            return {res: res, waitMs: 0};
        }
        if (wait > LOCK_RETRY_MAX_WAIT) {
            return {res: null, waitMs: wait};
        }
        if (onQueue) {
            onQueue();
        }
        await new Promise(function (resolve) { setTimeout(resolve, wait + LOCK_RETRY_PAD); });
        return {res: await resend(), waitMs: 0};
    }

    /** 放弃排队时的用户提示文案：锁由长操作持有，需用户自行择机重试 */
    function lockQueueMessage(waitMs) {
        return '上一个操作仍在处理中，请约 ' + Math.ceil(waitMs / 1000) + ' 秒后再试';
    }

    FT.isHorizontal = isHorizontal;
    FT.escapeHtml = escapeHtml;
    FT.escapeAttr = escapeAttr;
    FT.buildColorOptions = buildColorOptions;
    FT.isDeceased = isDeceased;
    FT.findNodeById = findNodeById;
    FT.findNodeIncludeSpouseById = findNodeIncludeSpouseById;
    FT.birthOrderText = birthOrderText;
    FT.countDescendants = countDescendants;
    FT.collectGenerationCounts = collectGenerationCounts;
    FT.getMyGeneration = getMyGeneration;
    FT.retryAfterLock = retryAfterLock;
    FT.lockQueueMessage = lockQueueMessage;
})();
