"""RG 会话写闸门电池：自给自足，空库即可跑。

用一次性账号「注册 → 建族（带始祖节点）→ 真实登录态写链路」跑 rg_session_gate 断言，
不依赖生产备份里的既有账号与家族数据，因此可在 scratch 上反复执行。
只允许打本地 scratch 环境。

@author Family-Tree
@date 2026-12-01
"""
import time

import ft_reg_common as reg

# 用户名/家族名带上时间戳，同一 scratch 库复跑不会被「用户名已存在」拦住
SUFFIX = time.strftime("%m%d%H%M")
RG_USER = "rgate" + SUFFIX
RG_FAMILY = "回归闸门族" + SUFFIX
RG_ANCESTOR = "回归始祖" + SUFFIX


def main(b):
    gate = b.session("GATE")

    # ---------- 自备数据：注册 → 建族 → 拿到可绑定节点 ----------
    res = gate.register(RG_USER)
    b.add(res.get("code") == 200, "RG", "GATE", "POST /api/auth/register",
          "闸门电池自注册一次性账号，空库可跑",
          "code=%s msg=%s" % (res.get("code"), str(res.get("message"))[:60]))
    b.check("RG", "GATE", "GET", "/api/auth/me", 200, note="新账号尚未加入家族",
            assert_fn=lambda d, r: (d or {}).get("hasFamily") is False)
    fam = b.check("RG", "GATE", "POST", "/api/family", 200,
                  {"name": RG_FAMILY, "initialNodeName": RG_ANCESTOR,
                   "initialNodeGender": 1, "initialNodeBirthDate": "1988-02-03"},
                  note="建族即建始祖节点并绑定创建者")
    b.val("gateFamily", ((fam or {}).get("data") or {}).get("familyId"))
    me = b.check("RG", "GATE", "GET", "/api/auth/me", 200, note="me 下发家族与绑定节点",
                 assert_fn=lambda d, r: (d or {}).get("nodeId") is not None)
    node_id = b.val("gateNode", ((me or {}).get("data") or {}).get("nodeId"))

    # ---------- 真实登录态的写闸门断言 ----------
    # 始祖节点就是当前绑定节点，标记为我无需还原
    reg.rg_session_gate(b, "GATE", node_id)


reg.run_main(main, "RG 会话写闸门电池")
