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
 *   6. 提交验收     POST   /issues/{id}/reviews        （用压测账号 load001 提交）
 *   7. 通过验收     PUT    /issue-reviews/{id}/approve （用 admin 通过）
 *   8. 删除工作项   DELETE /issues/{id}（这一步同时就是清理）
 *
 * 第 6/7 条为什么要两个身份：后端的规则是「不能验收自己提交的结果」，
 * 同一个账号先提交再通过必被拦（`IssueReviewService` 里那句 403）。
 * 所以这一组工作项都指派给 load001：load001 提交、admin 通过，
 * 跟真实流程一致（做完的人交、能管项目的人验收）。
 *
 * 还量一件读探针量不到、但更值钱的事：**每条写产生几条活动日志**。
 * v2.22.9 之前这里写的是"表上挂 6 个索引"，现在是 **5 个**（V26 删了纯交税的 idx_project，
 * V27 又把 idx_target / idx_user 换成带 created_at 的覆盖索引——条数没变，形状变了）。
 * 口径按 (action, targetType) 分项，不按 action 汇总：评论写的是 `CREATE + COMMENT`，
 * 跟"新建工作项"撞在同一个 action 上，只按 action 数会漏掉它（BUG-158）。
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

/** 压测账号（`tools/seed-load.sql` 建的 load001…load100，口令同演示账号）——验收要用两个身份 */
async function loginLoadUser() {
  for (const name of ["load001", "load002", "load003"]) {
    const r = await api("/auth/login", null, {
      method: "POST",
      body: JSON.stringify({ username: name, password: PASS }),
    });
    if (r.status === 200 && r.body?.data?.token) {
      return { username: name, token: r.body.data.token, id: r.body.data.userInfo?.id };
    }
  }
  return null;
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

// 6/7. 验收：提交（load001）→ 通过（admin）
//      这一组单独造一批工作项并指派给 load001，因为「不能验收自己提交的结果」是硬规则。
const loadUser = await loginLoadUser();
if (!loadUser) {
  console.log("跳过验收两项：压测账号 load001 登录不上（先跑 tools/seed-load.sql）\n");
} else {
  const reviewIssues = [];
  for (let i = 0; i < ITERS; i += 1) {
    const r = await api("/issues", token, {
      method: "POST",
      body: JSON.stringify({
        projectId,
        columnId,
        title: `${PREFIX}-RV-${String(i + 1).padStart(2, "0")}`,
        type: "TASK",
        priority: "MEDIUM",
        description: "写路径探针（验收组）",
        assigneeId: loadUser.id,
      }),
    });
    const id = r.body?.data?.id;
    if (id) {
      reviewIssues.push(id);
      created.push(id);
    }
  }

  const reviewIds = [];
  results.push(
    await timeIt("提交验收", async (i) => {
      const id = reviewIssues[i];
      if (!id) return { ok: false, detail: "没有可用工作项" };
      const r = await api(`/issues/${id}/reviews`, loadUser.token, {
        method: "POST",
        body: JSON.stringify({ completionNote: `${PREFIX} 完工说明`, evidenceUrls: [`https://example.com/${PREFIX}.png`] }),
      });
      const reviewId = r.body?.data?.id;
      if (r.body?.code !== 200 || !reviewId) {
        return { ok: false, detail: `HTTP ${r.status} ${JSON.stringify(r.body).slice(0, 120)}` };
      }
      reviewIds[i] = reviewId;
      return { ok: true };
    }),
  );

  results.push(
    await timeIt("通过验收", async (i) => {
      const id = reviewIds[i];
      if (!id) return { ok: false, detail: "提交那步没拿到验收 id" };
      const r = await api(`/issue-reviews/${id}/approve`, token, {
        method: "PUT",
        body: JSON.stringify({ note: `${PREFIX} 验收通过` }),
      });
      return { ok: r.body?.code === 200, detail: `HTTP ${r.status} ${JSON.stringify(r.body).slice(0, 100)}` };
    }),
  );
}


// 8. 写放大：分到每个 (action, targetType) 上，而不是只给一个总数
//    为什么不用「总日志数 ÷ 总写次数」：一个比值会把三件事糊在一起——
//    记工时**本来就不写日志**（分母里有它）、加评论写的是 `action=CREATE + targetType=COMMENT`
//    （跟新建工作项撞在同一个 action 上）、删除又排在统计之后（分子里还没有它）。
//    第一条是实测踩出来的：第一版把评论算成 `action=COMMENT`，查出来是 0 条，
//    差点写成"评论不写日志"——实际它是 `CREATE + COMMENT`（`CommentController` 上的注解）。
const logSteps = [
  { label: "新建（含验收组的前置创建）", action: "CREATE", targetType: "ISSUE", calls: created.length },
  { label: "加评论", action: "CREATE", targetType: "COMMENT", calls: ITERS },
  { label: "更新", action: "UPDATE", targetType: "ISSUE", calls: ITERS },
  { label: "移动", action: "MOVE", targetType: "ISSUE", calls: ITERS },
  { label: "提交验收", action: "REVIEW_SUBMIT", targetType: "ISSUE", calls: loadUser ? ITERS : 0 },
  { label: "通过验收", action: "REVIEW_APPROVED", targetType: "ISSUE", calls: loadUser ? ITERS : 0 },
  { label: "记工时（预期 0）", action: "WORKLOG", targetType: "ISSUE", calls: ITERS },
  { label: "删除（逻辑删除）", action: "DELETE", targetType: "ISSUE", calls: KEEP ? 0 : created.length },
];

/** 数本轮时间窗内每个 (action, targetType) 的日志条数。必须在删除之后调，否则 DELETE 永远是 0。 */
async function countLogs() {
  for (const s of logSteps) {
    const q =
      `/audit-logs?page=1&size=1&startTime=${encodeURIComponent(startedAt)}` +
      `&action=${s.action}&targetType=${s.targetType}`;
    const total = (await api(q, token)).body?.data?.total;
    s.logs = typeof total === "number" ? total : 0;
  }
}

// 9. 删除（默认清掉自己造的东西；--keep 留着给人看）
//    注意：验收那组也进了 created，所以这里要删**全部**，但只把前 ITERS 个计入耗时样本。
if (!KEEP) {
  const deleted = [];
  for (const [i, id] of created.entries()) {
    const t0 = performance.now();
    const r = await api(`/issues/${id}`, token, { method: "DELETE" });
    const ms = Math.round(performance.now() - t0);
    if (i < ITERS && r.status === 200) deleted.push(ms);
  }
  const sortedDel = [...deleted].sort((a, b) => a - b);
  results.push({
    label: "删除工作项（清场）",
    ok: deleted.length > 0,
    count: deleted.length,
    p50: sortedDel.length ? pct(sortedDel, 50) : 0,
    p95: sortedDel.length ? pct(sortedDel, 95) : 0,
    max: sortedDel.length ? sortedDel[sortedDel.length - 1] : 0,
    errors: deleted.length ? [] : ["删除全部失败"],
  });
}

// 统计放在删除之后：DELETE 的日志是这一步产生的，先数就会永远读到 0
await countLogs();

const pad = (s, n) => String(s).padEnd(n);
const sorted = [...results].sort((a, b) => b.p95 - a.p95);
console.log(`${pad("写操作", 22)} ${pad("p50", 7)} ${pad("p95", 7)} ${pad("max", 7)} ${pad("样本", 6)} 状态`);
console.log("-".repeat(66));
for (const r of sorted) {
  console.log(
    `${pad(r.label, 22)} ${pad(`${r.p50}ms`, 7)} ${pad(`${r.p95}ms`, 7)} ${pad(`${r.max}ms`, 7)} ${pad(r.count, 6)} ${r.ok ? "OK" : `失败 ${r.errors.length} 轮`}`,
  );
}

{
  console.log("\n写放大（本轮时间窗内，activity_logs 按 action + targetType）：");
  console.log(`  ${pad("步骤", 26)} ${pad("请求数", 8)} ${pad("日志数", 8)} ${pad("每条请求", 9)} 判据`);
  console.log("  " + "-".repeat(80));
  let sumWrites = 0;
  let sumLogs = 0;
  for (const s of logSteps) {
    const per = s.calls > 0 ? (s.logs / s.calls).toFixed(2) : "-";
    const verdict =
      s.calls === 0
        ? "本轮没跑（--keep 或没有压测账号）"
        : s.action === "WORKLOG"
          ? "记工时确实不写活动日志"
          : s.logs > s.calls
            ? "**> 1：有重复记账**（查是不是切面 + 服务层各写一条）"
            : s.logs === s.calls
              ? "1.0：一次请求一条日志"
              : "少于请求数，正常";
    console.log(`  ${pad(s.label, 26)} ${pad(s.calls, 8)} ${pad(s.logs, 8)} ${pad(per, 9)} ${verdict}`);
    sumWrites += s.calls;
    sumLogs += s.logs;
  }
  console.log(`  ${pad("合计", 26)} ${pad(sumWrites, 8)} ${pad(sumLogs, 8)} ${pad((sumLogs / Math.max(1, sumWrites)).toFixed(2), 9)}`);
  console.log(
    `\nactivity_logs 挂 5 个索引（v2.22.9 删掉纯交税的 idx_project），每条日志要维护 5 棵 B+ 树。` +
      `\n上一轮修掉的那个 bug（切面 + 服务层各记一条 = 一次写两条）如果回来，这里会看到某一行的「每条请求」> 1。`,
  );
}
console.log(`\n写入的工作项：${created.length} 个（${KEEP ? "--keep：留着了，记得手工删" : "已删除"}）`);

const failed = results.filter((r) => !r.ok);
if (failed.length) {
  console.error("\n[失败] 有写操作没跑通：");
  for (const f of failed) for (const e of f.errors.slice(0, 3)) console.error(`  ${f.label} — ${e}`);
  process.exit(1);
}
