/**
 * 族谱前端 - API 模块
 * 统一请求封装（401 跳登录、写锁 409 排队重发）、主动登出跳转与族谱/辈分数据加载。
 *
 * @author Family-Tree
 * @date 2026-08-02
 */
(function () {
    'use strict';

    const FT = window.FT;

    /** CSRF Token（登录时从服务端获取） */
    var csrfToken = null;

    /** 主动登出的落地页 */
    var LOGOUT_TARGET = '/home';

    /** 登出请求的最长等待：超过则直接导航，避免 Redis 异常时用户卡在退出按钮上 */
    var LOGOUT_NAV_TIMEOUT = 1500;

    /**
     * 初始化 CSRF Token（登录成功后调用）
     */
    FT.initCsrfToken = function (token) {
        csrfToken = token;
    };

    /**
     * 获取当前 CSRF Token（multipart 上传等自定义请求使用）
     */
    FT.getCsrfToken = function () {
        return csrfToken;
    };

    /**
     * multipart 文件上传（FormData 不能携带 Content-Type 头，故不复用 api）
     */
    async function uploadFile(url, formData) {
        var headers = {};
        if (csrfToken) {
            headers['X-CSRF-TOKEN'] = csrfToken;
        }
        async function sendUpload() {
            try {
                return await fetch(url, {method: 'POST', headers: headers, body: formData});
            } catch (networkErr) {
                FT.toast('网络连接失败，请检查网络后重试', 'error');
                throw new Error('network.error');
            }
        }
        var res = await gateRetry(sendUpload(), sendUpload);
        if (res.status === 401) {
            FT.toast('登录已过期，请重新登录', 'warning');
            window.location.href = '/login.html';
            throw new Error('unauthorized');
        }
        var errMsg = '上传失败 (' + res.status + ')';
        var body = null;
        try {
            body = await res.json();
        } catch (parseErr) {
            // 非 JSON 响应，使用默认错误信息
        }
        if (!res.ok) {
            if (body && body.message) { errMsg = body.message; }
            FT.toast(errMsg, 'error');
            throw new Error(errMsg);
        }
        // 与 api() 一致：HTTP 200 但业务 code 非 200 时统一弹出错误
        if (body && typeof body.code === 'number' && body.code !== 200) {
            FT.toast(body.message || '上传失败', 'error');
        }
        return body;
    }

    /**
     * 写锁冲突排队重试后交出响应：闸门 409 等锁落地原样重发一次，业务 409 直接进状态判定。
     *
     * <p>重试判定与等待时长由 FT.retryAfterLock 统一维护，与本模块共用的提示通道（toast）在此处理。</p>
     *
     * @param {Promise<Response>} pending 首次响应
     * @param {Function} resend 重发请求的函数
     * @returns {Promise<Response>} 最终交由 respond 处理的响应
     */
    async function gateRetry(pending, resend) {
        var outcome = await FT.retryAfterLock(pending, resend);
        if (outcome.res === null) {
            FT.toast(FT.lockQueueMessage(outcome.waitMs), 'warning');
            throw new Error('session.locked');
        }
        return outcome.res;
    }

    async function request(url, options) {
        var headers = {'Content-Type': 'application/json'};
        if (csrfToken) {
            headers['X-CSRF-TOKEN'] = csrfToken;
        }
        var opts = options || {};
        var mergedHeaders = Object.assign({}, headers, opts.headers || {});
        try {
            return await fetch(url, Object.assign({}, opts, {headers: mergedHeaders}));
        } catch (networkErr) {
            FT.toast('网络连接失败，请检查网络后重试', 'error');
            throw new Error('network.error');
        }
    }

    async function api(url, options) {
        return respond(await gateRetry(request(url, options), function () {
            return request(url, options);
        }));
    }

    async function respond(res) {
        if (res.status === 401) {
            FT.toast('登录已过期，请重新登录', 'warning');
            window.location.href = '/login.html';
            throw new Error('unauthorized');
        }
        if (res.status === 403) {
            var forbiddenMessage = '无权执行该操作';
            try {
                var forbiddenBody = await res.clone().json();
                if (forbiddenBody && forbiddenBody.message) {
                    forbiddenMessage = forbiddenBody.message;
                }
            } catch (parseErr) {
                // 非 JSON 响应按权限拒绝处理
            }
            if (forbiddenMessage.indexOf('CSRF') === 0) {
                FT.toast('安全校验失败，页面将刷新', 'warning');
                window.location.href = '/login.html';
                throw new Error('csrf.invalid');
            }
            FT.toast(forbiddenMessage, 'error');
            throw new Error(forbiddenMessage);
        }
        if (res.status === 429) {
            var retryAfter = res.headers.get('Retry-After') || '60';
            FT.toast('操作过于频繁，请 ' + retryAfter + ' 秒后重试', 'warning');
            throw new Error('rate_limited');
        }
        if (!res.ok) {
            var errMsg = '请求失败 (' + res.status + ')';
            try {
                var errBody = await res.json();
                if (errBody && errBody.message) {
                    errMsg = errBody.message;
                }
            } catch (parseErr) {
                // 非 JSON 响应，使用默认错误信息
            }
            FT.toast(errMsg, 'error');
            throw new Error(errMsg);
        }
        var body = await res.json();
        // 后端统一返回业务码，同时保留 HTTP 状态供调用方区分权限、冲突和系统错误。
        if (body && typeof body.code === 'number' && body.code !== 200) {
            FT.toast(body.message || '操作失败', 'error');
        }
        return body;
    }

    /**
     * 主动登出并跳到 Home。
     * 不复用 api()：401/403 分支会把用户送去登录页并弹「登录已过期」，
     * 与登出这个主动动作竞争同一次导航。
     * 导航要等登出请求落定：落地页若与 POST /logout 并发，服务端会在响应提交处抛
     * IllegalStateException("Session was invalidated")（RedisSessionRepository.save），
     * 整页变成 500；超时兜底保证 Redis 异常时仍能离开当前页。
     */
    function logout() {
        var headers = {};
        if (csrfToken) {
            headers['X-CSRF-TOKEN'] = csrfToken;
        }
        var navigated = false;
        function finish() {
            csrfToken = null;
            sessionStorage.removeItem('csrfToken');
            if (navigated) {
                return;
            }
            navigated = true;
            clearTimeout(timer);
            window.location.href = LOGOUT_TARGET;
        }
        var timer = setTimeout(finish, LOGOUT_NAV_TIMEOUT);
        fetch('/api/auth/logout', {method: 'POST', headers: headers, keepalive: true})
            .then(function (res) {
                if (res.status === 409) {
                    clearTimeout(timer);
                    FT.toast('有请求正在处理，请稍后再试登出', 'warning');
                    return;
                }
                finish();
            })
            .catch(function () {
                finish();
            });
    }

    async function loadTree() {
        const res = await api('/api/tree/full');
        if (res.code === 200) {
            FT.state.treeData = res.data || [];
            await Promise.all([loadDetailScope(), loadGenerationNames()]);
            FT.buildGenerationWatermark();
            FT.renderTree();
        }
    }

    // 拉取当前用户可详情的节点白名单：null=不受限（管理员/拉取失败时放行，后端仍独立校验）
    async function loadDetailScope() {
        FT.state.detailVisibleIds = null;
        const res = await api('/api/tree/detail-scope');
        if (res.code === 200 && res.data) {
            FT.state.detailVisibleIds = res.data.unrestricted
                ? null
                : new Set(res.data.nodeIds || []);
        }
    }

    // 加载辈分名（世代名称）映射与行列布局
    async function loadGenerationNames() {
        FT.state.generationNames = {};
        const res = await api('/api/generation');
        if (res.code === 200 && res.data) {
            res.data.forEach(function (g) {
                FT.state.generationNames[g.generation] = g.name;
            });
        }
        // 加载行列布局
        const layoutRes = await api('/api/generation/layout');
        if (layoutRes.code === 200 && layoutRes.data) {
            FT.state.generationCols = layoutRes.data.cols || 5;
            FT.state.generationRows = layoutRes.data.rows || 5;
        }
    }

    FT.api = api;
    FT.logout = logout;
    FT.uploadFile = uploadFile;
    FT.loadTree = loadTree;
    FT.loadDetailScope = loadDetailScope;
    FT.loadGenerationNames = loadGenerationNames;
})();
