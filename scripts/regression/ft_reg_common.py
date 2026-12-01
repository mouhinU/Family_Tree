"""回归电池公共骨架：会话、请求封装与结果记录。

只面向本地 scratch 环境（独立库 + 独立端口），脚本会在环境上建删测试账号、家族与节点，
禁止指向生产。地址与账号用环境变量覆盖，见同目录 README。

@author Family-Tree
@date 2026-11-17
"""
import http.cookiejar
import json
import os
import subprocess
import threading
import time
import urllib.error
import urllib.request

BASE = os.environ.get("FT_REG_BASE", "http://127.0.0.1:8093").rstrip("/")
OWNER_USER = os.environ.get("FT_REG_OWNER_USER", "admin")
OWNER_PWD = os.environ.get("FT_REG_OWNER_PWD", "123456")
MEMBER_USER = os.environ.get("FT_REG_MEMBER_USER", "蒙子羽")
MEMBER_PWD = os.environ.get("FT_REG_MEMBER_PWD", "123456")
# 电池内新建测试账号的统一口令（仅 scratch 库）
TEST_PWD = os.environ.get("FT_REG_TEST_PWD", "Reg@2026reg")

# 限流重试：写接口连续命中 429 时等待窗口重置后重试
RATE_LIMIT_CODE = 429
RATE_LIMIT_SLEEP = 63
RATE_LIMIT_TRIES = 4

# RG 段同一会话并发写请求数：够撞出闸门串行化，又不至于把限流窗口填满
RG_CONCURRENCY = 5

# 已知未修缺陷：用例带上 known 后，失败记为 KNOWN 不计入红字，
# 一旦意外通过则报 FIXED 并计入失败，提醒把用例改回正例断言
KNOWN_DEFECTS = {
    "D-08": "未知路径返回 HTTP 200 + code:500",
}

PASS, FAIL, KNOWN, FIXED, SKIP = "PASS", "FAIL", "KNOWN", "FIXED", "SKIP"

# 会话写锁键前缀，与服务端 SessionWriteGateFilter 对齐；直读 Redis 判「写完有没有留锁」
WRITE_LOCK_PATTERN = "session:write:*"
# 形如 `docker exec family-tree-redis redis-cli -n 12`；留空表示没有直读通道，锁键断言记 SKIP
REDIS_CLI = os.environ.get("FT_REG_REDIS_CLI", "").strip()


def redis_write_locks():
    """直读 Redis 列出留存的会话写锁键。

    HTTP 头只能证明「本次请求撞过锁」，证明不了「请求结束后锁已释放」——泄漏的表现是后续写
    请求被自己会话的旧锁挡住，v100 就是这样。要断言无残留必须看键空间本身。

    @return 锁键列表；未配置 FT_REG_REDIS_CLI 时返回 None，调用方记 SKIP
    """
    if not REDIS_CLI:
        return None
    argv = REDIS_CLI.split() + ["--scan", "--pattern", WRITE_LOCK_PATTERN]
    proc = subprocess.run(argv, capture_output=True, text=True, timeout=30)
    if proc.returncode != 0:
        raise RuntimeError("redis scan rc=%s %s" % (proc.returncode, (proc.stderr or "").strip()[:180]))
    return [line.strip() for line in (proc.stdout or "").splitlines() if line.strip()]


class Session:
    """带会话 Cookie 与 CSRF 令牌的最小 HTTP 客户端。"""

    def __init__(self, label):
        self.label = label
        self.jar = http.cookiejar.CookieJar()
        self.opener = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(self.jar))
        self.csrf = None
        self.user = None

    def raw(self, method, path, data=None, ctype=None, csrf=False):
        headers = {"Accept": "application/json"}
        if ctype:
            headers["Content-Type"] = ctype
        if csrf and self.csrf:
            headers["X-CSRF-TOKEN"] = self.csrf
        req = urllib.request.Request(BASE + path, data=data, headers=headers, method=method)
        try:
            with self.opener.open(req, timeout=90) as resp:
                return resp.status, resp.read(), dict(resp.headers)
        except urllib.error.HTTPError as exc:
            return exc.code, exc.read(), dict(exc.headers)
        except Exception as exc:  # noqa: BLE001
            return 0, "%s: %s" % (type(exc).__name__, exc), {}

    def call(self, method, path, body=None, csrf=False):
        data = json.dumps(body).encode("utf-8") if body is not None else None
        for _ in range(RATE_LIMIT_TRIES):
            st, raw, _ = self.raw(method, path, data, "application/json" if data else None, csrf)
            res = _json_envelope(raw)
            if res.get("code") != RATE_LIMIT_CODE:
                return st, res
            self.ensure_csrf()
            time.sleep(RATE_LIMIT_SLEEP)
        return st, res

    def multipart(self, path, filename, content, part_type="application/octet-stream",
                  field="file", extra=None):
        """提交 multipart 表单；part_type 即浏览器对该文件声明的 Content-Type。"""
        boundary = "----ftregboundary7mapo"
        chunks = []
        for key, value in (extra or {}).items():
            chunks.append(('--%s\r\nContent-Disposition: form-data; name="%s"\r\n\r\n%s\r\n'
                           % (boundary, key, value)).encode("utf-8"))
        chunks.append(('--%s\r\nContent-Disposition: form-data; name="%s"; filename="%s"\r\n'
                       "Content-Type: %s\r\n\r\n" % (boundary, field, filename, part_type)).encode("utf-8"))
        chunks.append(content)
        chunks.append(("\r\n--%s--\r\n" % boundary).encode("utf-8"))
        for _ in range(RATE_LIMIT_TRIES):
            st, raw, _ = self.raw("POST", path, b"".join(chunks),
                                  "multipart/form-data; boundary=%s" % boundary, csrf=True)
            res = _json_envelope(raw)
            if res.get("code") != RATE_LIMIT_CODE:
                return st, res
            self.ensure_csrf()
            time.sleep(RATE_LIMIT_SLEEP)
        return st, res

    def ensure_csrf(self):
        if self.user is None:
            return
        _, res = self.call("GET", "/api/auth/me")
        token = (res.get("data") or {}).get("csrfToken")
        if token:
            self.csrf = token

    def login(self, username, password):
        _, res = self.call("POST", "/api/auth/login", {"username": username, "password": password})
        if res.get("code") == 200:
            self.csrf = res["data"].get("csrfToken")
            self.user = res["data"]
        return res

    def register(self, username, password=TEST_PWD, **extra):
        """注册测试账号；注册响应即带会话与令牌，省一次登录。"""
        body = {"username": username, "password": password}
        body.update({k: v for k, v in extra.items() if v is not None})
        _, res = self.call("POST", "/api/auth/register", body)
        if res.get("code") == 200:
            self.csrf = (res.get("data") or {}).get("csrfToken")
            self.user = (res.get("data") or {}) or {}
            if not self.csrf:
                self.login(username, password)
        return res

    @property
    def family_id(self):
        return (self.user or {}).get("familyId")

    @property
    def user_id(self):
        return (self.user or {}).get("userId")


def _json_envelope(raw):
    if isinstance(raw, dict):
        return raw
    if isinstance(raw, str):
        # 传输层异常（连接被拒/超时）走这条路，raw 已是可读文本
        return {"code": None, "message": raw[:200], "data": None}
    try:
        return json.loads(raw.decode("utf-8", "replace"))
    except Exception:  # noqa: BLE001
        return {"code": None, "message": raw[:200].decode("utf-8", "replace"), "data": None}


def png_bytes():
    """1x1 透明 PNG，用作相册正例文件体。"""
    import struct
    import zlib

    def chunk(typ, payload):
        body = typ + payload
        return struct.pack(">I", len(payload)) + body + struct.pack(">I", zlib.crc32(body) & 0xFFFFFFFF)

    return (b"\x89PNG\r\n\x1a\n"
            + chunk(b"IHDR", struct.pack(">IIBBBBB", 1, 1, 8, 6, 0, 0, 0))
            + chunk(b"IDAT", zlib.compress(b"\x00\xff\x00\x00\x00\xff\xff\xff\xff"))
            + chunk(b"IEND", b""))


# 闸门在 409 冲突响应上透出的锁剩余秒数头，与服务端 SessionWriteGateFilter 对齐
LOCK_HEADER = "X-Session-Lock-Remaining"
# RG 段为「切换家族」断言临时多建一个家族，用完留在库里（仅 scratch），命名沿用「回归」前缀
RG_LOCK_FAMILY = "回归锁族RG"


def header_of(headers, name):
    """大小写不敏感地取响应头。

    @param headers 响应头字典
    @param name 目标头名
    @return 头值，缺失时返回 None
    """
    lowered = {str(key).lower(): value for key, value in (headers or {}).items()}
    return lowered.get(name.lower())


def call_retrying_lock(sess, method, path, body=None, tries=2, stats=None):
    """撞写锁时等锁落地再原样重发，默认tries=2与 api.js 的单次排队重发一致。

    闸门在业务层之前拒绝请求，因此重发不会重复执行写入；只重试有限次，避免长操作期间请求堆积。
    需要覆盖多路同会话写串行化时长的断言（如并发段）可显式加大 tries。

    @param sess 带会话与 CSRF 的 Session
    @param method HTTP 方法
    @param path 请求路径
    @param body JSON 请求体
    @param tries 总尝试次数（含首发）
    @param stats 可选列表，逐次追加每次尝试的状态码，用于统计真实撞锁次数
    @return (状态码, 原始响应体, 响应头) 三元组，409 头用于判定是否为写锁冲突
    """
    data = json.dumps(body).encode("utf-8") if body is not None else None
    ctype = "application/json" if data else None
    st, raw, hdr = 0, b"", {}
    for _ in range(tries):
        st, raw, hdr = sess.raw(method, path, data, ctype, csrf=True)
        if stats is not None:
            stats.append(st)
        remaining = header_of(hdr, LOCK_HEADER)
        if st != 409 or remaining is None:
            break
        time.sleep(min(int(remaining), 2) + 0.2)
    return st, raw, hdr


def me_family_id(sess):
    """读取 /me 下发的 familyId，作为「会话当前绑在哪个家族」的判定口径。

    @param sess 已登录会话
    @return 家族ID字符串，无家族时为空串
    """
    _, res = sess.call("GET", "/api/auth/me")
    return str(((res or {}).get("data") or {}).get("familyId") or "")


def rg_switch_family_step(b, who):
    """真实登录态下切家族：写完不留锁，随后的只读 /me 也不把会话踩回旧家族。

    v102 把 /api/auth/me 从写闸门 GET 例外里摘出来的依据是「/me 只在会话家族缺失或已失效时纠偏」。
    若它仍按 account.current_family_id 无条件覆写会话，切换与 /me 就会抢同一份会话状态，
    并发时把刚切过去的新家族踩回旧值——只能靠真实账号 + 真实会话测出来。

    @param b 结果登记表
    @param who 会话标签
    """
    sess = b.session(who)
    # POST /api/family 在控制器里就把会话切到新家族，所以 origin 必须在这之前取，
    # 否则补建第二个家族后 origin 变成无节点的新家族，后面的 my-node 会报节点不属于当前家族。
    origin = me_family_id(sess)
    _, listing = sess.call("GET", "/api/family/my-list")
    families = (listing or {}).get("data") or []
    if len(families) < 2:
        call_retrying_lock(sess, "POST", "/api/family", {"name": RG_LOCK_FAMILY})
        _, listing = sess.call("GET", "/api/family/my-list")
        families = (listing or {}).get("data") or []
        call_retrying_lock(sess, "PUT", "/api/family/switch/" + str(origin), {})
    if len(families) < 2:
        b.add(False, "RG", who, "PUT /api/family/switch/{id}",
              "切换回归需要两个可归属家族，建第二个家族未放行", "families=%d" % len(families))
        return

    origin = me_family_id(sess)
    target = next((str(item["id"]) for item in families if str(item["id"]) != origin), None)
    if not target:
        b.add(False, "RG", who, "PUT /api/family/switch/{id}",
              "归属家族里找不到与当前会话不同的目标",
              "origin=%s ids=%s" % (origin, [i.get("id") for i in families]))
        return

    st, raw, hdr = call_retrying_lock(sess, "PUT", "/api/family/switch/" + target, {})
    code = _json_envelope(raw).get("code")
    b.add(st == 200 and code == 200 and header_of(hdr, LOCK_HEADER) is None,
          "RG", who, "PUT /api/family/switch/%s" % target, "切换家族落定且响应不带锁头",
          "http=%s code=%s lock=%s" % (st, code, header_of(hdr, LOCK_HEADER)))
    b.add_lock_clean("RG", who, "PUT /api/family/switch/%s" % target, "切换家族之后键空间无写锁")

    after = me_family_id(sess)
    b.add(after == target, "RG", who, "GET /api/auth/me（切换后）",
          "只读 /me 保留刚切过去的新家族，不踩回旧值",
          "origin=%s target=%s me=%s" % (origin, target, after))
    b.add_lock_clean("RG", who, "GET /api/auth/me（切换后）", "纠偏读取同样不留写锁")

    call_retrying_lock(sess, "PUT", "/api/family/switch/" + origin, {})
    b.add(me_family_id(sess) == origin, "RG", who, "PUT /api/family/switch/%s（还原）" % origin,
          "切回原家族后会话还原，电池不污染环境", "me=%s" % me_family_id(sess))


def rg_my_node_step(b, who, node_id, origin_node=None):
    """标记为我（PUT /api/auth/my-node）落定后不留锁，且不改会话家族。

    该端点位于 /api/auth 豁免前缀内（P0 绕过点），绕开了 FamilyStatusInterceptor，
    写闸门是它唯一的服务端串行化，因此必须在真实登录态下测。

    @param b 结果登记表
    @param who 会话标签
    @param node_id 用于绑定测试的节点ID
    @param origin_node 跑完后要还原到的绑定节点，None 表示不还原
    """
    if not node_id:
        b.add(False, "RG", who, "PUT /api/auth/my-node",
              "标记为我需要可用节点，主链路未取到节点ID", "node=%s" % node_id)
        return
    sess = b.session(who)
    family_before = me_family_id(sess)
    st, raw, hdr = call_retrying_lock(sess, "PUT", "/api/auth/my-node", {"nodeId": node_id})
    code = _json_envelope(raw).get("code")
    b.add(st == 200 and code == 200 and header_of(hdr, LOCK_HEADER) is None,
          "RG", who, "PUT /api/auth/my-node", "标记为我落定且响应不带锁头",
          "http=%s code=%s lock=%s" % (st, code, header_of(hdr, LOCK_HEADER)))
    b.add_lock_clean("RG", who, "PUT /api/auth/my-node", "标记为我之后键空间无写锁")
    b.add(me_family_id(sess) == family_before, "RG", who, "GET /api/auth/me（标记为我后）",
          "绑定节点不改会话家族", "before=%s after=%s" % (family_before, me_family_id(sess)))

    if origin_node and str(origin_node) != str(node_id):
        st2, raw2, hdr2 = call_retrying_lock(sess, "PUT", "/api/auth/my-node", {"nodeId": origin_node})
        b.add(_json_envelope(raw2).get("code") == 200 and header_of(hdr2, LOCK_HEADER) is None,
              "RG", who, "PUT /api/auth/my-node（还原）", "还原原绑定节点后同样不留锁",
              "http=%s lock=%s" % (st2, header_of(hdr2, LOCK_HEADER)))


def rg_session_gate(b, who, node_id, origin_node=None):
    """会话写闸门端到端断言：写完不残留锁、撞锁能自愈、匿名请求不误伤。

    只有真实登录态才触发闸门：锁泄漏（v100）要让该会话在租约内所有写请求全部 409，
    模拟请求或匿名请求都测不出来，因此必须在 scratch 上以真实账号跑。

    @param b 结果登记表
    @param who 已登录会话标签
    @param node_id 该账号可绑定的节点ID（标记为我用）
    @param origin_node 断言跑完要还原的绑定节点，None 表示不还原
    """
    sess = b.session(who)

    # 此前已跑完一轮写（建族/建节点/改名），此刻仍有的锁键即上一请求没释放
    b.add_lock_clean("RG", who, "写主链路收尾", "整轮写请求跑完后 Redis 里没有 session:write:* 残留")

    st1, _, hdr1 = sess.raw("GET", "/api/auth/me", csrf=True)
    st2, body2, hdr2 = sess.raw("GET", "/api/auth/me", csrf=True)
    b.add(st1 == 200 and st2 == 200 and header_of(hdr1, LOCK_HEADER) is None
          and header_of(hdr2, LOCK_HEADER) is None,
          "RG", who, "GET /api/auth/me x2", "只读 /me 不占会话写锁，也不会撞自己的锁",
          "http=%s/%s lock=%s body=%s" % (st1, st2, header_of(hdr2, LOCK_HEADER), str(body2)[:70]))
    b.add_lock_clean("RG", who, "GET /api/auth/me x2", "两次只读 /me 之后键空间仍无写锁")

    _, lay_raw, _ = sess.raw("GET", "/api/generation/layout", csrf=True)
    try:
        layout = (json.loads(lay_raw.decode("utf-8")) or {}).get("data") or {}
    except (ValueError, UnicodeDecodeError):
        layout = {}
    cols = layout.get("cols") or 5
    rows = layout.get("rows") or 5
    stw, bodyw, hdrw = call_retrying_lock(sess, "PUT", "/api/generation/layout",
                                          {"cols": cols, "rows": rows})
    b.add(stw == 200 and header_of(hdrw, LOCK_HEADER) is None, "RG", who,
          "PUT /api/generation/layout", "/me 之后紧跟的写请求不被写锁挡住",
          "http=%s lock=%s body=%s" % (stw, header_of(hdrw, LOCK_HEADER), str(bodyw)[:70]))
    b.add_lock_clean("RG", who, "PUT /api/generation/layout", "单次写落定后锁键已删除")

    raced = []
    lock_hits = []
    # 同一会话的写在闸门里是串行的，线程若错开启动就测不到重叠；用栅栏把首发对齐
    barrier = threading.Barrier(RG_CONCURRENCY)

    def concurrent_write():
        attempts = []
        barrier.wait()
        raced.append(call_retrying_lock(sess, "PUT", "/api/generation/layout",
                                        {"cols": cols, "rows": rows},
                                        tries=RG_CONCURRENCY + 1, stats=attempts))
        lock_hits.append(sum(1 for st in attempts if st == 409))

    threads = [threading.Thread(target=concurrent_write) for _ in range(RG_CONCURRENCY)]
    for t in threads:
        t.start()
    for t in threads:
        t.join()
    conflicts = sum(lock_hits)
    settled = [st for st, _, _ in raced]
    # 前端 api.js 只排队重发一次（且锁剩余超过 LOCK_RETRY_MAX_WAIT 就放弃），
    # 这里给 RG_CONCURRENCY+1 次预算，是为了验证「同会话写串行化后每一个最终都能落定 + 不泄漏锁」，
    # 而不是复现前端的放弃策略。lock_hits 统计所有尝试（含首发）里真实撞到写锁的次数：
    # lock_hits=0 只说明这批请求没有真正重叠，不能当作闸门生效的证据。
    b.add(all(st == 200 for st in settled), "RG", who,
          "PUT /api/generation/layout x%d" % RG_CONCURRENCY,
          "并发写经排队重试后全部落定成功（冲突可自愈）",
          "statuses=%s lock_hits=%s" % (settled, conflicts))
    print("# RG concurrent writes=%d lock_hits=%d" % (len(raced), conflicts))
    b.add_lock_clean("RG", who, "PUT /api/generation/layout x%d" % RG_CONCURRENCY,
                     "并发写排队落定后键空间无锁残留")

    rg_switch_family_step(b, who)
    rg_my_node_step(b, who, node_id, origin_node)

    anon = b.session("ANON")
    sta, bodya, hdra = anon.raw("POST", "/api/auth/login",
                                json.dumps({"username": "__rg_gate_probe__",
                                            "password": "Reg@2026probe"}).encode("utf-8"),
                                "application/json")
    b.add(sta != 409 and header_of(hdra, LOCK_HEADER) is None,
          "RG", "ANON", "POST /api/auth/login", "匿名写请求不进写闸门，不留锁",
          "http=%s lock=%s body=%s" % (sta, header_of(hdra, LOCK_HEADER), str(bodya)[:70]))


class Battery:
    """结果登记表：记录用例、已知缺陷反查与最终报表。"""

    def __init__(self):
        self.rows = []
        self.ctx = {}
        self.sessions = {}

    def add(self, ok, section, who, api, note, detail="", known=None, status=None):
        if status is None:
            if ok:
                status = FIXED if known else PASS
                if status == FIXED:
                    ok = False
                    detail = "缺陷 %s 疑似已修复：%s，请把用例改回正例断言" % (known, KNOWN_DEFECTS.get(known, ""))
            else:
                status = KNOWN if known else FAIL
        self.rows.append({"status": status, "section": section, "who": who, "api": api,
                          "note": note, "detail": detail, "known": known})
        show_detail = detail and status in (FAIL, SKIP)
        print("%-5s [%-4s] [%-9s] %-48s %s%s" % (status, section, who, api[:48], note,
                                                 ("  :: " + detail) if show_detail else ""))

    def add_lock_clean(self, section, who, api, note):
        """直读 Redis 断言此刻没有任何留存的会话写锁键。

        HTTP 头只能证明「这次请求撞了锁」，证明不了「请求结束后锁已释放」，而泄漏（v100）恰恰
        只在结束后体现。未配置 FT_REG_REDIS_CLI 时记 SKIP，让报表显式区分「断言过」与「没读到」。

        @param section 用例分段
        @param who 会话标签
        @param api 触发残留的用例名
        @param note 断言说明
        """
        keys = redis_write_locks()
        if keys is None:
            self.add(True, section, who, api, note, "未配置 FT_REG_REDIS_CLI，未直读 session:write:*",
                     status=SKIP)
            return
        self.add(not keys, section, who, api, note, "residual=%s" % keys[:5])

    def raw_call(self, section, who, method, path, ok, note, detail="", known=None):
        self.add(ok, section, who, "%s %s" % (method, path), note, detail, known)

    def check(self, section, who, method, path, expect, body=None, note="",
              assert_fn=None, csrf=True, files=None, known=None):
        """发起一次调用并按 Result.code 判定；assert_fn(data, res) 可进一步断言。

        返回响应体（失败返回 None），便于链式取上下文。
        """
        sess = self.sessions[who]
        if csrf and method in ("POST", "PUT", "DELETE", "PATCH"):
            sess.ensure_csrf()
        if files is not None:
            st, res = sess.multipart(path, files[0], files[1],
                                     part_type=(files[3] if len(files) > 3 else "application/octet-stream"),
                                     extra=(files[2] if len(files) > 2 else None))
        else:
            st, res = sess.call(method, path, body, csrf)
        code = res.get("code")
        expected = expect if isinstance(expect, (list, tuple)) else [expect]
        ok = code in expected
        detail = ""
        if ok and assert_fn is not None:
            try:
                ok = bool(assert_fn(res.get("data"), res))
            except Exception as exc:  # noqa: BLE001
                ok, detail = False, "assert_ex:%s" % exc
        if not ok and not detail:
            detail = "expected=%s got=%s http=%s msg=%s" % (
                expected, code, st, (res.get("message") or "")[:70])
        self.add(ok, section, who, "%s %s" % (method, path), note, detail, known)
        return res if ok else None

    def session(self, label):
        if label not in self.sessions:
            self.sessions[label] = Session(label)
        return self.sessions[label]

    def val(self, key, value):
        self.ctx[key] = value
        return value

    def get(self, key, default=None):
        return self.ctx.get(key, default)

    def summary(self, title):
        counts = {PASS: 0, FAIL: 0, KNOWN: 0, FIXED: 0, SKIP: 0}
        for r in self.rows:
            counts[r["status"]] += 1
        print("\n# %s：共 %d 项，PASS %d / FAIL %d / KNOWN %d / FIXED %d / SKIP %d"
              % (title, len(self.rows), counts[PASS], counts[FAIL], counts[KNOWN],
                 counts[FIXED], counts[SKIP]))
        for r in self.rows:
            if r["status"] in (FAIL, FIXED):
                print("  %s [%s] %s %s :: %s | %s" % (r["status"], r["section"], r["who"],
                                                      r["api"], r["note"], r["detail"]))
        for r in self.rows:
            if r["status"] == KNOWN:
                print("  KNOWN [%s] %s %s :: %s（%s）" % (r["section"], r["who"], r["api"],
                                                         r["note"], KNOWN_DEFECTS.get(r["known"], "")))
        return counts[FAIL]


def run_main(main_fn, title):
    """统一入口：脚本自身异常也要落地为退出码非 0，避免电池静默半跑。"""
    battery = Battery()
    try:
        main_fn(battery)
    except Exception as exc:  # noqa: BLE001
        import traceback
        traceback.print_exc()
        battery.add(False, "ABORT", "-", "script", "电池脚本自身异常",
                    "%s: %s" % (type(exc).__name__, exc))
    failures = battery.summary(title)
    raise SystemExit(1 if failures else 0)
