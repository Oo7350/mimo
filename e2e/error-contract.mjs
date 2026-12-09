/**
 * 错误契约的尺子（v2.22.34 新增 / BUG-221）。
 *
 * 起因：`bounds-guard.mjs` 管"一次能要多少"、`authz.mjs` 管"能不能看"，但**没有一把尺子管
 * "失败到底长什么样"**。v2.22.34 动手前实测（后端把业务异常全包成 HTTP 200）：
 *
 *   | 请求                          | 修前                                  | 修后                          |
 *   |-------------------------------|---------------------------------------|-------------------------------|
 *   | 登录：密码错                   | **200** + code 1004                   | **401** + code 1004           |
 *   | 注册：用户名已存在              | **200** + code 1001                   | **409** + code 1001           |
 *   | 取不存在的工作项/项目/团队       | **200** + code 1301/1201/1101         | **404** + 同一个 code         |
 *   | 不带 token 访问                | **403 且没有响应体**                  | **401** + `{"code":401,…}`    |
 *   | 普通用户看审计日志              | **200** + code 403                    | **403** + code 403            |
 *   | 导出 CSV 到不存在的项目          | **200** + `application/json`          | **404** + `application/json`  |
 *
 * 判据有三条，缺一不可：
 *   1. **状态码按语义**：401 认证没过、403 没权限、404 不存在、409 冲突、400 参数不成立；
 *   2. **body 契约不变**：还是 `{code, message, data}`，`code` 一个都没改 ——
 *      只认 body 的老前端不用动，只认状态码的脚本/网关/浏览器下载也不再被骗；
 *   3. **成功路径照旧 200**（登录、列表、正常导出），否则就是把门焊死，同样是 bug。
 *
 * 会注册一个 `probe-contract-*` 临时账号来验"没权限"（`e2e/cleanup-residue.sql` 会清）；
 * 不建项目、不建任务，用完不留业务数据。
 *
 * 用法：node e2e/error-contract.mjs [apiBaseUrl]
 */

const API = (process.argv[2] || "http://localhost:8080/api").replace(/\/$/, "");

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
  // 注意：fetch 的 text() 会按 UTF-8 解码并**吃掉开头的 BOM**，
  // 所以"文件是不是 BOM 开头"必须看原始字节（以前这里差点写出一个永远为假的自检）。
  const bytes = Buffer.from(await res.arrayBuffer());
  const text = bytes.toString("utf8");
  let json = null;
  try {
    json = JSON.parse(text);
  } catch {
    /* 非 JSON（例如真的文件流） */
  }
  const hasBom = bytes.length >= 3 && bytes[0] === 0xef && bytes[1] === 0xbb && bytes[2] === 0xbf;
  return { status: res.status, json, text, bytes, hasBom, ctype: res.headers.get("content-type") || "" };
}

const STAMP = Date.now().toString(36).slice(-5);
const PROBE = {
  username: `probe-contract-${STAMP}`,
  password: "123456",
  email: `probe-contract-${STAMP}@example.com`,
};

/** 一条"失败"的响应必须满足：状态码对、body 能解析、body 里有 code 和 message。 */
function failedWith(r, wantStatus, wantCode) {
  const bodyOk = !!r.json && typeof r.json.code === "number" && typeof r.json.message === "string";
  return {
    ok: r.status === wantStatus && bodyOk && r.json.code === wantCode,
    detail:
      `HTTP ${r.status}（期望 ${wantStatus}）` +
      ` / code=${r.json?.code ?? "无 body"}（期望 ${wantCode}）` +
      (bodyOk ? "" : " / body 不符合 {code,message} 契约"),
  };
}

async function main() {
  const adminLogin = await call("POST", "/auth/login", { body: { username: "admin", password: "123456" } });
  if (adminLogin.json?.code !== 200) throw new Error("admin 登录不上：" + adminLogin.text.slice(0, 120));
  const admin = adminLogin.json.data.token;

  // ---------- 1. 认证类：401 而不是 200 / 403 ----------
  const reg = await call("POST", "/auth/register", { body: PROBE });
  record("注册临时账号（后面用它验「没权限」）", reg.status === 200 && reg.json?.code === 200, `HTTP ${reg.status}`);

  const dup = await call("POST", "/auth/register", { body: { ...PROBE, email: `other-${STAMP}@example.com` } });
  let c = failedWith(dup, 409, 1001);
  record("注册：用户名已存在 → 409 + code 1001", c.ok, c.detail);

  const badPwd = await call("POST", "/auth/login", { body: { username: PROBE.username, password: "wrong-password" } });
  c = failedWith(badPwd, 401, 1004);
  record("登录：密码错 → 401 + code 1004（不是 200，也不是 400）", c.ok, c.detail);

  const noToken = await call("GET", "/issues/1");
  c = failedWith(noToken, 401, 401);
  record("不带 token → 401 + 有 body（以前是 403 且响应体为空）", c.ok, c.detail);

  const badToken = await call("GET", "/issues/1", { token: "abc.def.ghi" });
  c = failedWith(badToken, 401, 401);
  record("坏 token → 401 + code 401", c.ok, c.detail);

  const probeLogin = await call("POST", "/auth/login", { body: { username: PROBE.username, password: PROBE.password } });
  const probe = probeLogin.json?.data?.token;
  const forbidden = await call("GET", "/audit-logs?page=1&size=20", { token: probe });
  c = failedWith(forbidden, 403, 403);
  record("普通用户看审计日志 → 403 + code 403（以前是 200 + code 403）", c.ok, c.detail);

  // ---------- 2. 不存在类：404 ----------
  const cases = [
    ["GET", "/issues/9999999", 1301, "取不存在的工作项"],
    ["GET", "/projects/9999999", 1201, "取不存在的项目"],
    ["GET", "/teams/9999999", 1101, "取不存在的团队"],
  ];
  for (const [m, p, code, name] of cases) {
    const r = await call(m, p, { token: admin });
    const cc = failedWith(r, 404, code);
    record(`${name} → 404 + code ${code}`, cc.ok, cc.detail);
  }

  // ---------- 3. 参数不成立：400 ----------
  const badParam = await call("POST", "/issues/query", { token: admin, body: { page: 1, size: 999999 } });
  c = failedWith(badParam, 400, 400);
  record("size 越界 → 400 + code 400（分页边界那一轮修的，别回退）", c.ok, c.detail);

  // ---------- 4. 下载失败：404 且是 JSON，不是"一个叫 csv 的文件" ----------
  const exportFail = await call("GET", "/data-port/issues/export?projectId=9999999&format=csv", { token: admin });
  c = failedWith(exportFail, 404, 1201);
  const notAFile = exportFail.ctype.includes("application/json") && !exportFail.hasBom;
  record(
    "导出到不存在的项目 → 404 + JSON（不是 200 + 一个坏文件）",
    c.ok && notAFile,
    c.detail + ` / content-type=${exportFail.ctype}`
  );

  // ---------- 5. 成功路径照旧（别把门焊死） ----------
  const my = await call("GET", "/projects/my", { token: admin });
  record("正常请求仍然是 200 + code 200", my.status === 200 && my.json?.code === 200, `HTTP ${my.status} code=${my.json?.code}`);

  const projects = my.json?.data || [];
  const projectId = projects[0]?.id;
  if (projectId) {
    const ok = await call("GET", `/data-port/issues/export?projectId=${projectId}&format=csv`, { token: admin });
    // BOM 看字节（fetch 的 text() 会把 BOM 吃掉），表头看文本
    const isCsv = /text\/csv|application\/octet-stream/.test(ok.ctype) && ok.hasBom && ok.text.includes("ID,Key,标题");
    record("正常导出仍然是 200 + 真正的 CSV（BOM 开头）", ok.status === 200 && isCsv, `HTTP ${ok.status} ${ok.ctype}`);
  } else {
    record("正常导出仍然是 200 + 真正的 CSV（BOM 开头）", false, "admin 没有任何项目");
  }

  // ---------- 6. 汇总：业务失败一条都不许回 200 ----------
  const samples = [dup, badPwd, noToken, badToken, forbidden, badParam, exportFail];
  const lied = samples.filter((r) => r.status === 200 && r.json && r.json.code !== 200);
  record(
    "业务失败没有再回 HTTP 200（这条是整件事的意义）",
    lied.length === 0,
    lied.length ? `${lied.length}/${samples.length} 条还在撒谎` : `${samples.length} 条失败样例全部非 200`
  );

  const failed = results.filter((r) => !r.ok);
  console.log(`\n=== ${results.length - failed.length}/${results.length} 通过 ===`);
  if (failed.length) {
    console.log("失败项（＝错误契约又漏了）：\n" + failed.map((f) => ` - ${f.name}: ${f.detail}`).join("\n"));
    process.exitCode = 1;
  }
}

main().catch((e) => {
  console.error("用例执行异常:", e?.stack || e);
  process.exitCode = 1;
});
