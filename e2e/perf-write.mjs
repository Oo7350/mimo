/**
 * 性能探针 · 写路径（v2.22.9）
 *
 * 为什么单独一个文件：读探针可以随便乱打（幂等、不改库），写探针会**真的改库**——
 * 它得能单独跑、单独清、单独看。混在一起最容易出的事故是"只想看看读接口，结果往演示库写了 50 条脏数据"。
 *
 * 量什么（每条都取 p50 / p95 / max）：
 *   1. 新建工作项   POST   /issues
 *   2. 更新工作项   PUT    /issues
 *   3. 移动工作项   PUT    /board/issue/move
 *   4. 加评论       POST   /comments
 *   5. 记工时       POST   /worklogs
 *   6. 删除工作项   DELETE /issues/{id}（这一步同时就是清理）
 *
 * 还量一件读探针量不到、但更值钱的事：**每条写产生几条活动日志**。
 * 活动日志表是唯一有量级的表（5000 行量级），而它身上挂了 6 个索引——
 * 每插一行就要维护 6 棵 B+ 树。写路径的成本有多少花在"记日志"上，只有这里能看出来。
 *
 * 用法：
 *   node e2e/perf-write.mjs                    # 默认 10 轮
 *   node e2e/perf-write.mjs --iters 30
 *   node e2e/perf-write.mjs --keep             # 保留写进去的工作项（默认删掉）
 *
 * 前置：库里得有 `tools/seed-load.sql` 造的「压测团队」。
 *      没有就直接退出——**绝不**往演示库写脏数据（这是这个脚本的第一条纪律）。
 *
 * 清理：标题统一是 `PERF-W-<时间戳>-<序号>`；万一中途崩了留下残骸，
 *      跑 `tools/perf-cleanup-write.sql`（按前缀删，连带评论/工时/活动日志）。
 */
const API = process.env.MIMO_API || "http://localhost:8080/api";
const USER = process.env.MIMO_PERF_USER || "admin";
const PASS = process.env.MIMO_PERF_PASSWORD || "123456";

const argv = process.argv.slice(2);
const argOf = (name, fallback) => {
  const i = argv.indexOf(`--${name}`);
  return i >= 0 && argv[i + 1] ? argv[i + 1] : fallback;
};
const ITERS = Number(argOf("iters", "10"));
const KEEP = argv.includes("--keep");
const PREFIX = `PERF-W-${Date.now()}`;

async function api(path, token, options = {}) {
  const res = await fetch(`${API}${path}`, {
    ...options,
    headers: {
      "Content-Type": "application/json",
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
      ...(options.headers || {}),
    },
  });
  const text = await res.text();
  let body = null;
  try {
    body = text ? JSON.parse(text) : null;
  } catch {
    body = null;
  }
  return { status: res.status, body };
}

const pct = (sorted, p) => sorted[Math.min(sorted.length - 1, Math.floor((p / 100) * sorted.length))];

/** 量一个写操作 N 次：返回耗时序列与失败信息（失败的轮次不进统计，但会打印）。 */
async function timeIt(label, fn) {
  const times = [];
  const errors = [];
  for (let i = 0; i < ITERS; i += 1) {
    const t0 = performance.now();
    let ok = true;
    let detail = "";
    try {
      const r = await fn(i);
      ok = r?.ok !== false;
      detail = r?.detail || "";
    } catch (e) {
      ok = false;
      detail = String(e?.message || e);
    }
    const ms = Math.round(performance.now() - t0);
    if (ok) times.push(ms);
    else errors.push(`第 ${i + 1} 轮：${detail}`);
  }
  const sorted = [...times].sort((a, b) => a - b);
  return {
    label,
    ok: errors.length === 0,
    count: times.length,
    p50: sorted.length ? pct(sorted, 50) : 0,
    p95: sorted.length ? pct(sorted, 95) : 0,
    max: sorted.length ? sorted[sorted.length - 1] : 0,
    errors,
  };
}

async function login() {
  const r = await api("/auth/login", null, {
    method: "POST",
    body: JSON.stringify({ username: USER, password: PASS }),
  });
  if (r.status !== 200 || !r.body?.data?.token) {
    console.error(`登录失败：HTTP ${r.status} ${JSON.stringify(r.body).slice(0, 200)}`);
    process.exit(2);
  }
  return r.body.data.token;
}

const token = await login();

// ---- 定位压测项目（没有就不干） ----
const teams = (await api("/teams/my", token)).body?.data || [];
const loadTeam = teams.find((t) => t.name === "压测团队");
if (!loadTeam) {
  console.error(
    "\n[退出] 没找到「压测团队」。写探针只打量级数据，绝不往演示库写脏数据。\n" +
      "       先跑：mysql -umimo -pmimo123 mimo < tools/seed-load.sql",
  );
  process.exit(2);
}
const projects = (await api(`/projects/team/${loadTeam.id}`, token)).body?.data || [];
const loadProject = projects.find((p) => String(p.key).startsWith("LOAD")) || projects[0];
if (!loadProject) {
  console.error("[退出] 压测团队里没有项目");
  process.exit(2);
}
const projectId = loadProject.id;

const board = (await api(`/board/${projectId}`, token)).body?.data;
const columns = board?.columns || [];
if (!columns.length) {
  console.error("[退出] 压测项目没有看板列");
  process.exit(2);
}
const columnId = columns[0].id;

console.log(`\n性能探针 · 写路径 · ${API}`);
console.log(`数据：团队=压测团队（${loadTeam.id}） 项目=${loadProject.name}（${projectId}） 轮次=${ITERS}`);
console.log(`标题前缀：${PREFIX}（跑完默认删掉，--keep 可保留）\n`);

const created = [];
const results = [];
// 时间窗要和库里 created_at 对齐：那是**本地时间**（后端 LocalDateTime.now()），
// 不能用 toISOString()——那是 UTC，在中国机器上等于把窗口往前挪 8 小时，
// 于是"本轮新增多少条日志"变成了"最近 8 小时有多少条"（第一次跑就踩了，见 bug-log BUG-155）。
const pad2 = (n) => String(n).padStart(2, "0");
const localStamp = (d) =>
  `${d.getFullYear()}-${pad2(d.getMonth() + 1)}-${pad2(d.getDate())} ` +
  `${pad2(d.getHours())}:${pad2(d.getMinutes())}:${pad2(d.getSeconds())}`;
const startedAt = localStamp(new Date(Date.now() - 5000));

// 1. 新建
results.push(
  await timeIt("新建工作项", async (i) => {
    const r = await api("/issues", token, {
      method: "POST",
      body: JSON.stringify({
        projectId,
        columnId,
        title: `${PREFIX}-${String(i + 1).padStart(2, "0")}`,
        type: "TASK",
        priority: "MEDIUM",
        description: "写路径探针自动创建，跑完即删",
      }),
    });
    const id = r.body?.data?.id;
    if (r.status !== 200 || !id) return { ok: false, detail: `HTTP ${r.status} ${JSON.stringify(r.body).slice(0, 120)}` };
    created.push(id);
    return { ok: true };
  }),
);

// 2. 更新 / 3. 移动 / 4. 评论 / 5. 工时：都打在第 1 步造出来的工作项上
const targetId = created[0];

results.push(
  await timeIt("更新工作项", async (i) => {
    const id = created[i % Math.max(1, created.length)];
    const r = await api("/issues", token, {
      method: "PUT",
      body: JSON.stringify({
        id,
        title: `${PREFIX}-${String((i % created.length) + 1).padStart(2, "0")}-改${i}`,
        priority: i % 2 === 0 ? "HIGH" : "MEDIUM",
        description: "写路径探针更新",
      }),
    });
    return { ok: r.status === 200, detail: `HTTP ${r.status}` };
  }),
);

results.push(
  await timeIt("移动工作项（换列）", async (i) => {
    const id = created[i % Math.max(1, created.length)];
    const target = columns[i % columns.length].id;
    const r = await api("/board/issue/move", token, {
      method: "PUT",
      body: JSON.stringify({ issueId: id, targetColumnId: target, sortOrder: i }),
    });
    return { ok: r.status === 200, detail: `HTTP ${r.status}` };
  }),
);

results.push(
  await timeIt("加评论", async (i) => {
    const id = created[i % Math.max(1, created.length)];
    const r = await api("/comments", token, {
      method: "POST",
      body: JSON.stringify({ issueId: id, content: `${PREFIX} 评论 #${i + 1}` }),
    });
    return { ok: r.status === 200, detail: `HTTP ${r.status}` };
  }),
);

results.push(
  await timeIt("记工时", async (i) => {
    const id = created[i % Math.max(1, created.length)];
    const r = await api("/worklogs", token, {
      method: "POST",
      body: JSON.stringify({
        issueId: id,
        workDate: new Date().toISOString().slice(0, 10),
        hours: 0.5,
        description: `${PREFIX} 工时`,
      }),
    });
    return { ok: r.status === 200, detail: `HTTP ${r.status}` };
  }),
);

// 6. 每条写产生几条活动日志（读探针量不到的那件事）
//    口径：数「本轮跑完之后新增的日志行数」÷「本轮写入接口调用次数」。
//    不要按单个工作项去数——移动/创建这类日志的 target_id 不一定是工作项 id，
//    按 target 数会漏掉一半（第一版就漏了，5 次写只数到 4 条）。
let logsPerWrite = null;
const writesSoFar = results.reduce((n, r) => n + r.count, 0);
if (startedAt) {
  const q = `/audit-logs?page=1&size=1&startTime=${encodeURIComponent(startedAt)}`;
  const total = (await api(q, token)).body?.data?.total;
  if (typeof total === "number" && writesSoFar > 0) {
    logsPerWrite = { total, writes: writesSoFar, perWrite: (total / writesSoFar).toFixed(2) };
  }
}

// 7. 删除（默认清掉自己造的东西；--keep 留着给人看）
if (!KEEP) {
  results.push(
    await timeIt("删除工作项（清场）", async (i) => {
      const id = created[i];
      if (!id) return { ok: true };
      const r = await api(`/issues/${id}`, token, { method: "DELETE" });
      return { ok: r.status === 200, detail: `HTTP ${r.status}` };
    }),
  );
}

const pad = (s, n) => String(s).padEnd(n);
const sorted = [...results].sort((a, b) => b.p95 - a.p95);
console.log(`${pad("写操作", 22)} ${pad("p50", 7)} ${pad("p95", 7)} ${pad("max", 7)} ${pad("样本", 6)} 状态`);
console.log("-".repeat(66));
for (const r of sorted) {
  console.log(
    `${pad(r.label, 22)} ${pad(`${r.p50}ms`, 7)} ${pad(`${r.p95}ms`, 7)} ${pad(`${r.max}ms`, 7)} ${pad(r.count, 6)} ${r.ok ? "OK" : `失败 ${r.errors.length} 轮`}`,
  );
}

if (logsPerWrite) {
  const per = Number(logsPerWrite.perWrite);
  const idxNote =
    per > 2
      ? "超过 2 就值得查：同一个动作是不是被切面和服务层各记了一遍？（v2.22.9 修的正是这个）"
      : per >= 1
        ? "1～2 之间属于正常：有的动作（比如改状态）一次会记两条。"
        : "低于 1 属于正常：记工时这类操作本来就不写活动日志，删除又排在这次统计之后。";
  console.log(
    `\n活动日志：本轮 ${logsPerWrite.writes} 次写 → 新增 ${logsPerWrite.total} 条日志` +
      `（平均每次写 ${logsPerWrite.perWrite} 条）。activity_logs 挂 5 个索引（v2.22.9 删掉纯交税的 idx_project），` +
      `每条日志都要维护 5 棵 B+ 树。${idxNote}`,
  );
}
void targetId;
console.log(`\n写入的工作项：${created.length} 个（${KEEP ? "--keep：留着了，记得手工删" : "已删除"}）`);

const failed = results.filter((r) => !r.ok);
if (failed.length) {
  console.error("\n[失败] 有写操作没跑通：");
  for (const f of failed) for (const e of f.errors.slice(0, 3)) console.error(`  ${f.label} — ${e}`);
  process.exit(1);
}
