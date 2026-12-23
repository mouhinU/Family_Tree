#!/bin/sh
set -eu
port=${1:?usage: ft-sidecar-accept.sh PORT}
base="http://127.0.0.1:${port}"
check_status() {
    path=$1
    expected=$2
    actual=$(curl -sS -o /tmp/ft-sidecar-response -w '%{http_code}' --max-time 10 "${base}${path}")
    if [ "$actual" != "$expected" ]; then
        echo "FAIL ${path} expected=${expected} actual=${actual}"
        return 1
    fi
    echo "OK ${path} ${actual}"
}
check_method() {
    method=$1
    path=$2
    expected=$3
    actual=$(curl -sS -o /tmp/ft-sidecar-response -w '%{http_code}' --max-time 10 -X "$method" \
        -H 'Content-Type: application/json' -d '{"nodeId":1}' "${base}${path}")
    if [ "$actual" != "$expected" ]; then
        echo "FAIL ${method} ${path} expected=${expected} actual=${actual}"
        return 1
    fi
    echo "OK ${method} ${path} ${actual}"
}
check_status /actuator/health 200
grep -q '"status":"UP"' /tmp/ft-sidecar-response
check_status /api/auth/config 200
grep -q '"smsLoginEnabled":true' /tmp/ft-sidecar-response
grep -q '"registerEnabled":true' /tmp/ft-sidecar-response
grep -q '"registerSmsVerify":true' /tmp/ft-sidecar-response
check_status /home 200
check_status /login.html 200
grep -q 'login.js?v=' /tmp/ft-sidecar-response
check_status /index.html 200
grep -q 'api.js?v=20261201a' /tmp/ft-sidecar-response
grep -q 'core.js?v=20261201a' /tmp/ft-sidecar-response
# v109 农历口径批：index.html 的 birth-calendar.js 与 modal-family/anniversary/tools 三个模块 bump 到 20261222a；
# v110 婚姻双历法 + 生日弹窗单行化批把 modal-node / modal-birthday 再 bump 到 20261223a（弹窗列宽样式随 style.css 同批）；
# 断言「页面引用的版本串 = 磁盘实值」，防止 bump 漏改让旧缓存常驻
grep -q 'birth-calendar.js?v=20261222a' /tmp/ft-sidecar-response
grep -q 'modal-node.js?v=20261223a' /tmp/ft-sidecar-response
grep -q 'modal-family.js?v=20261222a' /tmp/ft-sidecar-response
grep -q 'modal-anniversary.js?v=20261222a' /tmp/ft-sidecar-response
grep -q 'modal-birthday.js?v=20261223a' /tmp/ft-sidecar-response
grep -q 'modal-tools.js?v=20261222a' /tmp/ft-sidecar-response
grep -q 'style.css?v=20261223a' /tmp/ft-sidecar-response
check_status /js/ft/birth-calendar.js?v=20261222a 200
grep -q 'getCalendarCode' /tmp/ft-sidecar-response
grep -q 'buildField' /tmp/ft-sidecar-response
# v110 本批 delta 的正向断言：婚姻/离异历法字段与生日弹窗的单行表格须实际下发到磁盘那份
check_status /css/style.css?v=20261223a 200
grep -qF '.birthday-list' /tmp/ft-sidecar-response
check_status /js/ft/modal-node.js?v=20261223a 200
grep -q 'buildDatePayload' /tmp/ft-sidecar-response
check_status /js/ft/modal-birthday.js?v=20261223a 200
grep -q 'birthday-row' /tmp/ft-sidecar-response
check_status /admin.html 200
grep -q 'api.js?v=20261201a' /tmp/ft-sidecar-response
# portal/family-setup 不加载 api.js，写锁排队靠 core.js 的 FT.retryAfterLock，故版本串与内容都要断言
check_status /portal.html 200
grep -q 'core.js?v=20261201a' /tmp/ft-sidecar-response
grep -q 'portal.js?v=20261201a' /tmp/ft-sidecar-response
check_status /family-setup.html 200
grep -q 'core.js?v=20261201a' /tmp/ft-sidecar-response
grep -q 'family-setup.js?v=20261201a' /tmp/ft-sidecar-response
grep -q 'birth-calendar.js?v=20261222a' /tmp/ft-sidecar-response
check_status /js/ft/core.js?v=20261201a 200
grep -q 'X-Session-Lock-Remaining' /tmp/ft-sidecar-response
check_status /js/ft/api.js?v=20261201a 200
grep -q 'FT.retryAfterLock' /tmp/ft-sidecar-response
check_status /js/ft/portal.js?v=20261201a 200
grep -q 'FT.retryAfterLock' /tmp/ft-sidecar-response
check_status /js/ft/family-setup.js?v=20261201a 200
grep -q 'FT.retryAfterLock' /tmp/ft-sidecar-response
check_status /js/ft/modal-node.js 200
check_status /js/ft/modal-biography.js 200
check_status /api/menu/current 401
check_method GET /api/auth/my-node 405
check_method PUT /api/auth/my-node 403
check_status /api/notification/list 401
# v100 起 /actuator/prometheus 走 PrometheusController + @RequireSystemAdmin，匿名由切面抛 AccessDeniedException 转 403
# v99 该路径无 Controller，落到静态资源 404 分支：HTTP 200 包裹 code:500 且每次探测打满 ERROR 堆栈
check_status /actuator/prometheus 403
grep -q '"code":403' /tmp/ft-sidecar-response
if grep -q 'jvm_memory_used_bytes' /tmp/ft-sidecar-response; then
    echo 'FAIL prometheus leaked metrics'
    exit 1
fi
check_status /api/auth/config 200
grep -q '"smsLoginEnabled":true' /tmp/ft-sidecar-response
login_code=$(curl -sS -o /tmp/ft-sidecar-login-response -D /tmp/ft-sidecar-login-headers -w '%{http_code}' --max-time 10 \
    -H 'Content-Type: application/json' \
    -d '{"username":"__v110_sidecar_missing__","password":"invalid-test-password"}' \
    "${base}/api/auth/login")
# v100 起统一 HTTP 语义：登录失败按 BusinessException 返回 HTTP 400（含限流 429），响应体仍保留 Result code/message 供 login.js 按 code 判定
if [ "$login_code" != "400" ] && [ "$login_code" != "429" ]; then
    echo "FAIL login expected=400|429 actual=${login_code}"
    exit 1
fi
grep -q '"message":"用户名或密码错误"\|"操作过于频繁"' /tmp/ft-sidecar-login-response
echo "OK invalid-login ${login_code}"
# v102 写锁自愈断言：匿名写请求不进会话写闸门，因此既不会 409，也不得带 X-Session-Lock-Remaining。
# 旁路验收阶段禁止对生产发起已认证写请求，锁泄漏的写后残留断言由 scratch 电池 RG 段覆盖。
if [ "$login_code" = "409" ]; then
    echo "FAIL anonymous write gated as session conflict"
    exit 1
fi
if grep -qi 'X-Session-Lock-Remaining' /tmp/ft-sidecar-login-headers; then
    echo 'FAIL lock header leaked on anonymous write'
    exit 1
fi
echo "OK ungated-anonymous-write ${login_code}"
echo "FT_SIDECAR_ACCEPTANCE_OK port=${port}"
