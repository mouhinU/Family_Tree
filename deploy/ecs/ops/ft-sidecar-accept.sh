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
grep -q 'api.js?v=20261130a' /tmp/ft-sidecar-response
check_status /admin.html 200
grep -q 'api.js?v=20261130a' /tmp/ft-sidecar-response
check_status /portal.html 200
check_status /family-setup.html 200
check_status /js/ft/api.js?v=20261130a 200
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
login_code=$(curl -sS -o /tmp/ft-sidecar-login-response -w '%{http_code}' --max-time 10 \
    -H 'Content-Type: application/json' \
    -d '{"username":"__v100_sidecar_missing__","password":"invalid-test-password"}' \
    "${base}/api/auth/login")
# v100 起统一 HTTP 语义：登录失败按 BusinessException 返回 HTTP 400（含限流 429），响应体仍保留 Result code/message 供 login.js 按 code 判定
if [ "$login_code" != "400" ] && [ "$login_code" != "429" ]; then
    echo "FAIL login expected=400|429 actual=${login_code}"
    exit 1
fi
grep -q '"message":"用户名或密码错误"\|"操作过于频繁"' /tmp/ft-sidecar-login-response
echo "OK invalid-login ${login_code}"
echo "FT_SIDECAR_ACCEPTANCE_OK port=${port}"
