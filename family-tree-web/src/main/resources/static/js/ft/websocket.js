/**
 * 族谱前端 - WebSocket 实时推送模块
 * 连接服务端 WebSocket，接收家族成员变动、节点创建等实时通知。
 *
 * 重连策略：断开后按指数退避（1s 起倍增，60s 封顶）加等量抖动重试，封顶后仍按该间隔
 * 持续低频重试而非放弃；服务端以 POLICY_VIOLATION（1008）关闭时终止，等下次登录重新初始化。
 * 心跳策略：连接期每 30s 发送 "ping"，10s 内未收到 "pong" 即判定链路半开并主动断开走退避重连。
 * 兜底退化：本通道不可用时，站内信仍由 60s 轮询（message-carousel.js）刷新。
 *
 * @author Family-Tree
 * @date 2026-08-27
 */
(function () {
    'use strict';

    var FT = window.FT;

    /** WebSocket 实例 */
    var ws = null;

    /** 重连定时器 */
    var reconnectTimer = null;

    /** 心跳定时器 */
    var heartbeatTimer = null;

    /** pong 超时定时器 */
    var pongTimer = null;

    /** 重连退避基数（毫秒），第 n 次重连等待 min(上限, 基数 × 2^(n-1)) */
    var RECONNECT_BASE_INTERVAL = 1000;

    /** 重连退避上限（毫秒），退避到该值后按此间隔持续低频重试 */
    var RECONNECT_MAX_INTERVAL = 60000;

    /** 心跳发送间隔（毫秒） */
    var HEARTBEAT_INTERVAL = 30000;

    /** pong 等待超时（毫秒），超时视为半开连接 */
    var PONG_TIMEOUT = 10000;

    /** 服务端 CloseStatus.POLICY_VIOLATION 的关闭码，成员关系或家族绑定失效 */
    var POLICY_VIOLATION_CODE = 1008;

    /** 是否终止重连（显式关闭或策略拒绝） */
    var stopped = false;

    /** 当前重连轮次 */
    var reconnectCount = 0;

    /**
     * 初始化 WebSocket 连接
     */
    function init() {
        var user = FT.state && FT.state.currentUser;
        var familyId = user && user.familyId;
        if (!familyId) {
            return;
        }
        stopped = false;
        reconnectCount = 0;
        connect(familyId);
    }

    /**
     * 建立 WebSocket 连接
     */
    function connect(familyId) {
        if (ws && ws.readyState === WebSocket.OPEN) {
            return;
        }

        var protocol = window.location.protocol === 'https:' ? 'wss:' : 'ws:';
        var url = protocol + '//' + window.location.host + '/ws/family';

        try {
            ws = new WebSocket(url);
        } catch (e) {
            scheduleReconnect(familyId);
            return;
        }

        ws.onopen = function () {
            reconnectCount = 0;
            // 注册家族
            ws.send(JSON.stringify({ type: 'register', familyId: familyId }));
            startHeartbeat();
        };

        ws.onmessage = function (event) {
            try {
                var msg = JSON.parse(event.data);
                handleMessage(msg);
            } catch (e) {
                // 忽略非 JSON 消息
            }
        };

        ws.onclose = function (event) {
            stopHeartbeat();
            ws = null;
            if (event && event.code === POLICY_VIOLATION_CODE) {
                // 家族未绑定或成员关系已撤销：重连必然再次被拒，终止到下次登录初始化
                stopped = true;
                cancelPendingReconnect();
                return;
            }
            scheduleReconnect(familyId);
        };

        ws.onerror = function () {
            if (ws) { ws.close(); }
        };
    }

    /**
     * 处理收到的 WebSocket 消息
     */
    function handleMessage(msg) {
        switch (msg.type) {
            case 'pong':
                // 心跳应答，仅用于撤销 pong 超时定时器
                clearPongTimeout();
                break;
            case 'registered':
                // 注册成功，加载未读通知数
                loadUnreadCount();
                break;
            case 'NODE_CREATED':
                handleNodeCreated(msg.data);
                break;
            case 'MEMBER_JOINED':
                handleMemberJoined(msg.data);
                break;
            default:
                break;
        }
    }

    /**
     * 处理节点创建事件
     */
    function handleNodeCreated(data) {
        if (data && data.nodeName) {
            FT.toast('家族新增了成员: ' + data.nodeName, 'info', 3000);
        }
        // 刷新族谱树
        if (FT.loadTree) {
            FT.loadTree();
        }
        // 更新未读通知数
        loadUnreadCount();
    }

    /**
     * 处理成员加入事件
     */
    function handleMemberJoined(data) {
        FT.toast('有新成员加入了家族', 'info', 3000);
        // 更新未读通知数
        loadUnreadCount();
    }

    /**
     * 定时重连
     *
     * 按 reconnectDelay 的退避结果排队，退避封顶后仍按该间隔持续重试，不再静默放弃。
     */
    function scheduleReconnect(familyId) {
        if (stopped) {
            return;
        }
        cancelPendingReconnect();
        reconnectCount++;
        reconnectTimer = setTimeout(function () {
            reconnectTimer = null;
            connect(familyId);
        }, reconnectDelay(reconnectCount));
    }

    /**
     * 撤销排队中的重连
     */
    function cancelPendingReconnect() {
        if (reconnectTimer) {
            clearTimeout(reconnectTimer);
            reconnectTimer = null;
        }
    }

    /**
     * 第 round 次重连应等待的毫秒数
     *
     * 基数按 2 的幂倍增后夹到上限，再取一半做等量抖动，避免同批掉线的客户端同时重连。
     */
    function reconnectDelay(round) {
        var growth = RECONNECT_BASE_INTERVAL * Math.pow(2, round - 1);
        var ceiling = Math.min(RECONNECT_MAX_INTERVAL, growth);
        return ceiling / 2 + Math.random() * (ceiling / 2);
    }

    /**
     * 启动应用层心跳
     *
     * 浏览器无法探测半开连接（本地 readyState 仍为 OPEN 但链路已断），故定时发送 ping，
     * 在 PONG_TIMEOUT 内未收到 pong 即主动断开，由 onclose 走退避重连。
     */
    function startHeartbeat() {
        stopHeartbeat();
        heartbeatTimer = setInterval(function () {
            if (!ws || ws.readyState !== WebSocket.OPEN) {
                return;
            }
            try {
                ws.send(JSON.stringify({ type: 'ping' }));
            } catch (e) {
                dropHalfOpenSocket();
                return;
            }
            clearPongTimeout();
            pongTimer = setTimeout(dropHalfOpenSocket, PONG_TIMEOUT);
        }, HEARTBEAT_INTERVAL);
    }

    /**
     * 停止心跳与 pong 超时定时器
     */
    function stopHeartbeat() {
        if (heartbeatTimer) {
            clearInterval(heartbeatTimer);
            heartbeatTimer = null;
        }
        clearPongTimeout();
    }

    /**
     * 撤销 pong 超时定时器
     */
    function clearPongTimeout() {
        if (pongTimer) {
            clearTimeout(pongTimer);
            pongTimer = null;
        }
    }

    /**
     * 断开疑似半开的连接
     */
    function dropHalfOpenSocket() {
        clearPongTimeout();
        if (ws) {
            ws.close();
        }
    }

    /**
     * 加载未读通知数
     */
    async function loadUnreadCount() {
        try {
            var res = await FT.api('/api/notification/unread-count');
            if (res.code === 200) {
                updateBadge(res.data || 0);
            }
        } catch (e) {
            // 忽略
        }
    }

    /**
     * 更新通知徽标
     */
    function updateBadge(count) {
        var badge = document.getElementById('notification-badge');
        if (!badge) {
            return;
        }
        if (count > 0) {
            badge.textContent = count > 99 ? '99+' : count;
            badge.style.display = 'inline-flex';
        } else {
            badge.style.display = 'none';
        }
    }

    /**
     * 关闭 WebSocket 连接
     */
    function close() {
        stopped = true;
        stopHeartbeat();
        cancelPendingReconnect();
        if (ws) {
            ws.close();
            ws = null;
        }
    }

    // 暴露公共方法
    FT.wsInit = init;
    FT.wsClose = close;
    FT.wsLoadUnreadCount = loadUnreadCount;
})();
