/**
 * 分页边界的尺子（v2.22.33 新增 / BUG-218）。
 *
 * 起因：`authz.mjs` 管"能不能看"，`cross-team-guard.mjs` 管"能不能写"，但**没有一把尺子管
 * "一次能要多少"**。v2.22.33 动手前实测（开发库，522 张工作项 / 9784 条审计日志）：
 *
 *   | 请求                                   | 修前                                        | 修后                    |
 *   |----------------------------------------|---------------------------------------------|-------------------------|
 *   | `POST /issues/query {"size":100000}`   | 200，**522 行 / 231 620 字节 / 363ms**       | 400「size 最大 200…」    |
 *   | `POST /issues/query {"size":-1}`       | 200，522 行（MP 把负数当成"不分页"）          | 400「size 至少 1」       |
 *   | `POST /issues/query {"size":null}`     | **500「服务器内部错误」**（拆箱 NPE）         | 400「size 不能为空」     |
 *   | `GET /audit-logs?size=-1`              | 200，**9784 行 / 2 234 813 字节 / 785ms**    | 400                     |
 *   | `GET /notifications?limit=100000`      | 200，把该用户的全部通知一次返回                | 400                     |
 *
 * 分页那几段是只读的；CSV 那段会建 4 张卡来验证导出，用完自己删、并断言删净
 * （探针造的数据探针自己收——这条和 cross-team-guard 一样）。
 *
 * 判据有两条，缺一不可：
 *   1. 越界/为空的参数**被拒**（不接 200，也不接 5xx —— 500 说明异常没被接住，还是把
 *      "你参数写错了"说成"我们崩了"）；
 *   2. **边界内的值照旧能用**（size=20 / 200 上限本身 / 审计页的 100），
 *      否则就是把门焊死，同样是 bug。
 *
 * 用法：node e2e/bounds-guard.mjs [baseUrl]
 */

const BASE = process.argv[2] || "http://localhost:5173";
const API = (process.env.MIMO_API || "http://localhost:8080/api").replace(/\/$/, "");
const ADMIN = { username: "admin", password: "123456" };

const results = [];
function record(name, ok, detail) {
  results.push({ name, ok, detail });
  // 失败详情和 FAIL 同一行：CI 注解只捞以 FAIL 开头的行
  console.log(`${ok ? "PASS" : "FAIL"}  ${name}${detail ? " — " + detail : ""}`);
}

async function call(method, path, { token, body } = {}) {
  const headers = {};
  if (token) headers.Authorization = `Bearer ${token}`;
  let payload;
  if (body !== undefined) {
    headers["Content-Type"] = "application/json";
    payload = JSON.stringify(body);
  }
  const res = await fetch(API + path, { method, headers, body: payload });
  const text = await res.text();
  let json = null;
  try {
    json = JSON.parse(text);
  } catch {
    /* 非 JSON：保留 text 供断言 */
  }
  return { status: res.status, json, text };
}

/** 被拒的判定：不是 200，而且**不能是 5xx**（5xx 是"我们崩了"，不是"你参数错了"） */
function rejected(r) {
  const code = r.json?.code;
  const okStatus = r.status !== 200 && r.status < 500;
  const okCode = code === undefined || code !== 200;
  return { ok: okStatus && okCode, detail: `HTTP ${r.status} code=${code ?? "-"} ${(r.json?.message || "").slice(0, 40)}` };
}

function rows(r) {
  const d = r.json?.data;
  if (Array.isArray(d)) return d.length;
  if (Array.isArray(d?.records)) return d.records.length;
  return null;
}

async function main() {
  console.log(`分页边界探针：API=${API}`);
  const login = await call("POST", "/auth/login", { body: ADMIN });
  if (login.json?.code !== 200) throw new Error("管理员登录失败：" + login.text.slice(0, 160));
  const token = login.json.data.token;

  const before = rows(await call("POST", "/issues/query", { token, body: { page: 1, size: 1 } }));

  // ---------- 1. /issues/query：四种坏参数 ----------
  const cases = [
    ["size=100000（以前整表拉回内存）", { page: 1, size: 100000 }, "200"],
    ["size=2147483647（int 上限）", { page: 1, size: 2147483647 }, "200"],
    ["size=-1（MP 把负数当不分页）", { page: 1, size: -1 }, "1"],
    ["size=0", { page: 1, size: 0 }, "1"],
    ["size=null（以前是 500 拆箱 NPE）", { page: 1, size: null }, "不能为空"],
    ["page=null（以前也是 500）", { page: null, size: 20 }, "不能为空"],
    ["page=0", { page: 0, size: 20 }, "1 开始"],
    ["page=-5", { page: -5, size: 20 }, "1 开始"],
  ];
  for (const [name, body, hint] of cases) {
    const r = await call("POST", "/issues/query", { token, body });
    const verdict = rejected(r);
    const msg = (r.json?.message || "") + "";
    record(
      `POST /issues/query ${name} 被拒且有话说`,
      verdict.ok && msg.includes(hint),
      verdict.ok ? `HTTP ${r.status}「${msg.slice(0, 46)}」` : verdict.detail
    );
  }

  // ---------- 2. 边界内的值照旧能用（别把门焊死）----------
  const ok20 = await call("POST", "/issues/query", { token, body: { page: 1, size: 20 } });
  const n20 = rows(ok20);
  record(
    "size=20 照旧能用（返回 ≤20 行）",
    ok20.json?.code === 200 && n20 !== null && n20 <= 20,
    `code=${ok20.json?.code} 行数=${n20}`
  );
  const ok200 = await call("POST", "/issues/query", { token, body: { page: 1, size: 200 } });
  const n200 = rows(ok200);
  record(
    "size=200（上限本身）必须放行",
    ok200.json?.code === 200 && n200 !== null && n200 <= 200,
    `code=${ok200.json?.code} 行数=${n200}`
  );

  // ---------- 3. 其它分页接口：同一族的洞 ----------
  const auditBad = await call("GET", "/audit-logs?page=1&size=-1", { token });
  const auditVerdict = rejected(auditBad);
  record(
    "GET /audit-logs?size=-1 被拒（以前返回全表 9784 行 / 2.2 MB）",
    auditVerdict.ok,
    auditVerdict.detail
  );

  const auditOver = await call("GET", "/audit-logs?page=1&size=101", { token });
  record(
    "GET /audit-logs?size=101 被拒（审计页上限 100）",
    rejected(auditOver).ok,
    rejected(auditOver).detail + `（前端 page-sizes 最大 100）`
  );

  const auditOk = await call("GET", "/audit-logs?page=1&size=100", { token });
  const auditRows = rows(auditOk);
  record(
    "GET /audit-logs?size=100 照旧能用（前端最大档）",
    auditOk.json?.code === 200 && auditRows !== null && auditRows <= 100,
    `code=${auditOk.json?.code} 行数=${auditRows}`
  );

  const notifyBad = await call("GET", "/notifications?limit=100000", { token });
  record("GET /notifications?limit=100000 被拒", rejected(notifyBad).ok, rejected(notifyBad).detail);

  const notifyOk = await call("GET", "/notifications?limit=20", { token });
  const notifyRows = rows(notifyOk);
  record(
    "GET /notifications?limit=20 照旧能用",
    notifyOk.json?.code === 200 && notifyRows !== null && notifyRows <= 20,
    `code=${notifyOk.json?.code} 行数=${notifyRows}`
  );

  const annBad = await call("GET", "/announcements?page=1&size=100000", { token });
  record("GET /announcements?size=100000 被拒", rejected(annBad).ok, rejected(annBad).detail);

  const hookBad = await call("GET", "/webhooks?page=1&size=100000", { token });
  record("GET /webhooks?size=100000 被拒", rejected(hookBad).ok, rejected(hookBad).detail);

  // ---------- 4. CSV 导出：公式注入（BUG-219）----------
  // 修前实测：建四张标题以 = + - @ 开头的卡，导出后原样落进 CSV：
  //   12693,"DEMO-939","=1+1注入自检","TASK",...
  // 用 Excel/WPS 打开会被当公式执行；换成 =cmd|'/c calc'!A1 就是 DDE 命令执行。
  const myProjects = await call("GET", "/projects/my", { token });
  const project = Array.isArray(myProjects.json?.data) ? myProjects.json.data[0] : null;
  const FORMULAS = ["=1+1", "@SUM(1+1)", "+86", "-2+3"];
  const madeIssueIds = [];
  if (project) {
    const tag = "zzbounds" + Date.now().toString().slice(-6);
    for (const f of FORMULAS) {
      const r = await call("POST", "/issues", {
        token,
        body: {
          projectId: project.id,
          title: `${f}注入自检-${tag}`,
          type: "TASK",
          priority: "MEDIUM",
          status: "TODO",
        },
      });
      if (r.json?.code === 200) madeIssueIds.push(r.json.data?.id ?? r.json.data);
    }
    const csvRes = await fetch(`${API}/data-port/issues/export?projectId=${project.id}&format=csv`, {
      headers: { Authorization: `Bearer ${token}` },
    });
    const csv = await csvRes.text();
    const raw = FORMULAS.filter((f) => csv.includes(`"${f}注入自检-${tag}"`));
    const safe = FORMULAS.filter((f) => csv.includes(`"'${f}注入自检-${tag}"`));
    record(
      "CSV 导出：4 个公式标题全部转义（Excel 不会执行）",
      csvRes.status === 200 && safe.length === 4 && raw.length === 0,
      `HTTP ${csvRes.status} 已转义=${safe.length}/4 裸露=${raw.length}` +
        (raw.length ? `（${raw.join(", ")}）` : "")
    );
    // 收尾：探针自己建的卡要自己删干净
    for (const id of madeIssueIds) await call("DELETE", `/issues/${id}`, { token });
    const left = await call("POST", "/issues/query", { token, body: { page: 1, size: 200, keyword: tag } });
    const leftRows = rows(left);
    record(
      "CSV 自检用完的 4 张卡删干净了",
      madeIssueIds.length === 4 && leftRows === 0,
      `建了 ${madeIssueIds.length} 张，残留 ${leftRows === null ? "?" : leftRows}`
    );
  } else {
    record("CSV 导出：库里没有项目，跳过", false, "找不到 /projects/my 的第一个项目");
  }

  // ---------- 5. 收尾：除上面 4 张卡外，这个探针不该留东西 ----------
  const after = rows(await call("POST", "/issues/query", { token, body: { page: 1, size: 1 } }));
  record(
    "除自检卡片外没有残留（前后行数一致）",
    before === after,
    `before=${before} after=${after}`
  );

  const failed = results.filter((r) => !r.ok);
  console.log(`\n=== ${results.length - failed.length}/${results.length} 通过 ===`);
  if (failed.length) {
    console.log("失败项（＝分页边界又漏了）：\n" + failed.map((f) => ` - ${f.name}: ${f.detail}`).join("\n"));
    process.exitCode = 1;
  }
}

main().catch((e) => {
  console.error("用例执行异常:", e?.stack || e);
  process.exitCode = 1;
});
