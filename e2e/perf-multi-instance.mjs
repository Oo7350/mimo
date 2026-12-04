/**
 * 跨实例并发写探针（v2.22.15）——两个后端进程、一个库，"二十个人"分别连在两台机器上同时点。
 *
 * 为什么另起一支：`perf-concurrent.mjs` 量的是**单实例**并发（同一个进程里 20 个请求抢同一资源）。
 * 那种情况下序列化有一半靠进程内的行缓存/代理兜着；真实部署是**两个前端连到两个后端、共用一个 MySQL**，
 * 这时候能帮你的只剩数据库自己（唯一键、行锁、`LAST_INSERT_ID` 的会话归属）。
 * 线上"接口 500 但单机复现不出来"，多数就落在这条缝里。
 *
 * 四个场景：
 *
 *   S1 抢任务编号（跨实例）  一半请求打 A、一半打 B → 编号是否唯一、是否连号、库里是否真有这么多行
 *   S2 抢排序位（跨实例）    20 张卡分别从两台机器同时拖进同一列的不同位置 → 列内 sortOrder 是否重复
 *   S3 抢同一张卡（跨实例）  同一张卡被两边同时拖 → 有没有 500、最终列与状态是否自洽
 *   S4 快照行（跨实例）      混合移动后派生快照是否仍被刷新、日志有没有被放大、死锁是否为 0
 *
 * 跑法：
 *   node e2e/perf-multi-instance.mjs                  # 默认 20 并发
 *   node e2e/perf-multi-instance.mjs --concurrency 40 --rounds 2
 *   node e2e/perf-multi-instance.mjs --keep           # 留现场，方便手工看
 *
 * 前置：
 *   - 两个后端（默认 :8080 / :8081）指向**同一个** MySQL；
 *   - 库里已有 `tools/seed-load.sql` 造的「压测团队」——没找到就 exit 2，**绝不往演示项目写脏数据**。
 *
 * 环境变量：MIMO_API_A / MIMO_API_B（两个实例的 /api 地址）、MIMO_PERF_USER / MIMO_PERF_PASSWORD，
 * 读库用 MYSQL_BIN / MIMO_DB_*（与 perf-concurrent、query-probe 同一套约定）。
 */
import { execFileSync } from "node:child_process";

const API_A = process.env.MIMO_API_A || "http://localhost:8080/api";
const API_B = process.env.MIMO_API_B || "http://localhost:8081/api";
const USER = process.env.MIMO_PERF_USER || "admin";
const PASS = process.env.MIMO_PERF_PASSWORD || "123456";

const MYSQL_BIN = process.env.MYSQL_BIN || "mysql";
const DB_HOST = process.env.MIMO_DB_HOST || "127.0.0.1";
const DB_PORT = process.env.MIMO_DB_PORT || "3306";
const DB_NAME = process.env.MIMO_DB_NAME || "mimo";
const DB_USER = process.env.MIMO_DB_USERNAME || "mimo";
const DB_PASS = process.env.MIMO_DB_PASSWORD || "mimo123";

const argv = process.argv.slice(2);
const argOf = (name, fallback) => {
  const i = argv.indexOf(`--${name}`);
  return i >= 0 && argv[i + 1] ? argv[i + 1] : fallback;
};

// 无人值守跑的时候最怕"exit 1 但不知道为什么"（CI 的日志要鉴权，匿名只有注解可读），
// 所以任何未捕获异常都打成人话 + 非零退出。
process.on("uncaughtException", (e) => {
  console.error(`[异常] ${e?.stack || e}`);
  process.exit(2);
});
process.on("unhandledRejection", (e) => {
  console.error(`[异常] ${e?.stack || e}`);
  process.exit(2);
});

const CONCURRENCY = Math.max(2, Number(argOf("concurrency", "20")));
const ROUNDS = Math.max(1, Number(argOf("rounds", "2")));
const KEEP = argv.includes("--keep");
// 毫秒后 6 位约 16.7 分钟重复一次，而 S1 要按标题回查库，所以再拼一小段随机
const STAMP = Date.now().toString().slice(-6) + Math.random().toString(36).slice(2, 5);

console.log(
  `[env] A=${API_A} B=${API_B} mysql=${MYSQL_BIN} ${DB_USER}@${DB_HOST}:${DB_PORT}/${DB_NAME} ` +
    `并发=${CONCURRENCY} 轮次=${ROUNDS} node=${process.version}`,
);

const results = [];
function record(name, ok, detail) {
  results.push({ name, ok, detail });
  console.log(`${ok ? "PASS" : "FAIL"}  ${name}  — ${detail}`);
}

// ---------------------------------------------------------------- SQL 侧

function sqlRaw(sql) {
  try {
    return execFileSync(
      MYSQL_BIN,
      ["-u", DB_USER, "-h", DB_HOST, "-P", DB_PORT, "-N", "-B", "-e", sql, DB_NAME],
      { encoding: "utf8", env: { ...process.env, MYSQL_PWD: DB_PASS } },
    ).trim();
  } catch (e) {
    console.error(`读不到数据库：${String(e.message).split("\n")[0]}`);
    console.error(`  MYSQL_BIN=${MYSQL_BIN}  ${DB_USER}@${DB_HOST}:${DB_PORT}/${DB_NAME}`);
    console.error("  本机的 mysql 路径见仓库外的 LOCAL-ENV.md；密码用 MIMO_DB_PASSWORD 传。");
    process.exit(2);
  }
}

function sqlScalar(sql, fallback = 0) {
  const out = sqlRaw(sql);
  return out === "" ? fallback : Number(out.split(/\r?\n/)[0]);
}

function sqlRows(sql) {
  const out = sqlRaw(sql);
  return out ? out.split(/\r?\n/).map((line) => line.split("\t")) : [];
}

/** InnoDB 的两个"并发疼点"计数器：锁等待与死锁 */
function innodbCounters() {
  const out = sqlRaw(
    "SHOW GLOBAL STATUS WHERE Variable_name IN " +
      "('Innodb_row_lock_waits','Innodb_deadlocks')",
  );
  const counters = {};
  for (const line of out.split(/\r?\n/)) {
    const [k, v] = line.split("\t");
    if (k) counters[k] = Number(v);
  }
  return counters;
}

// ---------------------------------------------------------------- HTTP 侧

/**
 * 一次调用。`Connection: close` 的理由同 perf-concurrent（BUG-180）：
 * Node 的 fetch 会复用 keep-alive 连接，服务端关空闲连接时客户端拿到 `TypeError: terminated`，
 * 那是客户端/中间层的事，不该算成"并发写失败"。关掉复用对服务端只会更苛刻。
 */
async function apiOn(base, path, token, options = {}) {
  const started = process.hrtime.bigint();
  const res = await fetch(`${base}${path}`, {
    method: options.method || "GET",
    headers: {
      "Content-Type": "application/json",
      Connection: "close",
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
    },
    body: options.body ? JSON.stringify(options.body) : undefined,
  });
  const text = await res.text();
  let body = null;
  try {
    body = text ? JSON.parse(text) : null;
  } catch {
    body = { raw: text.slice(0, 200) };
  }
  const ms = Number(process.hrtime.bigint() - started) / 1e6;
  return { status: res.status, body, ms, base };
}

async function loginOn(base, label) {
  const res = await apiOn(base, "/auth/login", null, {
    method: "POST",
    body: { username: USER, password: PASS },
  });
  const token = res.body?.data?.token;
  if (!token) {
    console.error(
      `[退出] ${label} 登录失败：status=${res.status} ${JSON.stringify(res.body).slice(0, 160)}`,
    );
    process.exit(2);
  }
  return token;
}

/** 同时放 N 个请求出去，全部收回来再算账（一个失败不该让整轮数据丢掉） */
async function runPool(tasks) {
  const outcomes = await Promise.allSettled(tasks.map((fn) => fn()));
  return outcomes.map((o) =>
    o.status === "fulfilled" ? o.value : { status: 0, error: String(o.reason) },
  );
}

const isTransport = (o) => !o || !o.status;
const isHttpFailure = (o) => !!o && o.status >= 400;

const pct = (values, p) => {
  if (!values.length) return 0;
  const sorted = [...values].sort((a, b) => a - b);
  return Math.round(sorted[Math.min(sorted.length - 1, Math.floor((p / 100) * sorted.length))] * 10) / 10;
};

function summarize(label, outcomes) {
  const ok = outcomes.filter((o) => o.status >= 200 && o.status < 300);
  const times = ok.map((o) => o.ms);
  const codes = {};
  for (const o of outcomes) codes[o.status] = (codes[o.status] || 0) + 1;
  const line =
    `${label}: ${ok.length}/${outcomes.length} 成功，p50 ${pct(times, 50)}ms / ` +
    `p95 ${pct(times, 95)}ms / max ${pct(times, 100)}ms，状态码 ${JSON.stringify(codes)}`;
  console.log(`  ${line}`);
  return { ok, times, codes, line };
}

/** 把任务按 i 的奇偶分给 A / B —— 一半一半，避免"其实只有一个实例在干活" */
const pickBase = (i) => (i % 2 === 0 ? API_A : API_B);

// ---------------------------------------------------------------- 主流程

const tokenA = await loginOn(API_A, "实例 A");
const tokenB = await loginOn(API_B, "实例 B");
const tokenOf = (base) => (base === API_B ? tokenB : tokenA);

const teams = (await apiOn(API_A, "/teams/my", tokenA)).body?.data || [];
const loadTeam = teams.find((t) => t.name === "压测团队");
if (!loadTeam) {
  console.error(
    "\n[退出] 没找到「压测团队」。跨实例探针只打量级数据，绝不往演示库写脏数据。\n" +
      "  先跑：mysql -u mimo -p mimo < tools/seed-load.sql\n",
  );
  process.exit(2);
}
const projects = (await apiOn(API_A, `/projects/team/${loadTeam.id}`, tokenA)).body?.data || [];
const loadProject = projects.find((p) => String(p.key).startsWith("LOAD")) || projects[0];
if (!loadProject) {
  console.error("[退出] 压测团队里没有项目");
  process.exit(2);
}
const projectId = loadProject.id;
const board = (await apiOn(API_A, `/board/${projectId}`, tokenA)).body?.data;
const columns = (board?.columns || []).filter((c) => c.isTerminal !== true);
if (columns.length < 2) {
  console.error("[退出] 压测项目至少要有两列（一列放卡、一列当目标）");
  process.exit(2);
}
const [srcColumn, dstColumn] = columns;

console.log(`\n跨实例并发写探针 · A=${API_A} · B=${API_B}`);
console.log(`数据：团队=${loadTeam.name}（${loadTeam.id}） 项目=${loadProject.name}（${projectId}）`);
console.log(
  `并发=${CONCURRENCY} 轮次=${ROUNDS} 源列=「${srcColumn.name}」 目标列=「${dstColumn.name}」\n`,
);

const createdIssueIds = [];

// ------------------------------------------------ S1 抢任务编号（跨实例）
console.log("── S1 抢任务编号：一半请求打 A、一半打 B，同时建卡 ──");
{
  const before = innodbCounters();
  const failures = [];
  const transport = [];
  let okResponses = 0;
  let stats = null;

  for (let round = 0; round < ROUNDS; round++) {
    const tasks = Array.from({ length: CONCURRENCY }, (_, i) => {
      const base = pickBase(i);
      return () =>
        apiOn(base, "/issues", tokenOf(base), {
          method: "POST",
          body: {
            projectId,
            type: "TASK",
            title: `PERF-X-${STAMP}-r${round}-${i}`,
            priority: "MEDIUM",
            status: "TODO",
            columnId: srcColumn.id,
          },
        });
    });
    const outcomes = await runPool(tasks);
    if (!stats) stats = summarize("  建卡", outcomes);
    for (const o of outcomes) {
      if (isTransport(o)) transport.push(String(o.error).slice(0, 60));
      else if (o.status >= 200 && o.status < 300) okResponses++;
      else failures.push(`${o.status}:${o.body?.message || "?"}`);
    }
  }

  // 以库为准（BUG-180 的教训）：响应丢了不等于没写进去，编号的唯一/连号都按真实行判。
  const rows = sqlRows(
    `SELECT id, issue_key FROM issues WHERE project_id = ${projectId} ` +
      `AND title LIKE 'PERF-X-${STAMP}-%' AND deleted = 0 ORDER BY id`,
  );
  for (const [id] of rows) createdIssueIds.push(Number(id));
  const keys = rows.map(([, key]) => key);
  const unique = new Set(keys).size;
  const seqs = keys
    .map((k) => Number(String(k).split("-").pop()))
    .filter((n) => Number.isFinite(n))
    .sort((a, b) => a - b);
  const contiguous = seqs.length > 0 && seqs[seqs.length - 1] - seqs[0] + 1 === seqs.length;
  const expectRows = CONCURRENCY * ROUNDS;
  const after = innodbCounters();

  record(
    "跨实例建卡：库里行数对得上（没人被挡回去）",
    failures.length === 0 && rows.length >= expectRows,
    `库里 ${rows.length}/${expectRows} 行（产品回 200 的 ${okResponses} 次），回错误 ${failures.length} 个` +
      (failures.length ? `（前 3 个：${failures.slice(0, 3).join(" ｜ ")}）` : ""),
  );
  record(
    "跨实例建出来的编号唯一（两台机器不会取到同一个号）",
    unique === keys.length && keys.length > 0,
    `编号 ${keys.length} 个，去重后 ${unique} 个`,
  );
  record(
    "跨实例建出来的编号连号（没有空洞）",
    contiguous,
    seqs.length
      ? `${seqs[0]} … ${seqs[seqs.length - 1]}，共 ${seqs.length} 个` + (contiguous ? "（连续）" : "（中间有空洞）")
      : "没取到编号",
  );
  if (transport.length) {
    console.log(`  （观察）网络层断开 ${transport.length} 个：${transport[0]} —— 已按库里为准核对`);
  }
  console.log(
    `  InnoDB：锁等待 +${(after.Innodb_row_lock_waits ?? 0) - (before.Innodb_row_lock_waits ?? 0)}，` +
      `死锁 +${(after.Innodb_deadlocks ?? 0) - (before.Innodb_deadlocks ?? 0)}`,
  );
}

// ------------------------------------------------ S2 抢排序位（跨实例）
console.log("\n── S2 抢排序位：两台机器同时把卡拖进同一列的不同位置 ──");
{
  const ids = createdIssueIds.slice(0, Math.min(CONCURRENCY, createdIssueIds.length));
  const positions = ids.map((_, i) => i); // 0 .. N-1，一个位置一张卡
  const tasks = ids.map((id, i) => {
    const base = pickBase(i);
    return () =>
      apiOn(base, "/board/issue/move", tokenOf(base), {
        method: "PUT",
        body: { issueId: id, targetColumnId: dstColumn.id, sortOrder: positions[i] },
      });
  });
  const outcomes = await runPool(tasks);
  const stats = summarize("  并发拖拽", outcomes);
  const httpFails = outcomes.filter(isHttpFailure).length;
  const broken = outcomes.filter(isTransport).length;

  const rows = sqlRows(
    `SELECT id, sort_order FROM issues WHERE column_id = ${dstColumn.id} AND deleted = 0 ` +
      `AND id IN (${ids.join(",")})`,
  );
  const orderOf = new Map(rows.map(([id, so]) => [Number(id), Number(so)]));
  const landed = ids.filter((id) => orderOf.has(id)).length;
  const sortOrders = rows.map(([, so]) => Number(so));
  const dupCount = sortOrders.length - new Set(sortOrders).size;
  const inPlace = ids.filter((id, i) => orderOf.get(id) === positions[i]).length;

  record(
    "跨实例拖拽：这批卡都落到目标列（没被挡回去）",
    httpFails === 0 && landed === ids.length,
    `落库 ${landed}/${ids.length}，产品回错误 ${httpFails} 个 / 连接断开 ${broken} 个，` +
      `p95 ${pct(stats.times, 95)}ms`,
  );
  record(
    "跨实例拖拽：列内排序位不重复（界面顺序不会打架）",
    dupCount === 0,
    `列内 ${sortOrders.length} 个排序位，去重后 ${new Set(sortOrders).size} 个` +
      (dupCount ? `（重复 ${dupCount} 个：${sortOrders.sort((a, b) => a - b).join(",")}）` : ""),
  );
  // "每张卡最终就在它被要求的位置上"**不是**该成立的事，也别拿它判红：
  // 二十个人同时往同一列的不同位置拖，每一次挪动都会把别人挤开，谁的位置都只能是
  // "某个串行化顺序下的结果"。真正该成立的是上面的"列内不重号"。
  console.log(
    `  （观察）位置对得上 ${inPlace}/${ids.length} —— 并发挪动互相挤，位置必然漂移，这不是 bug`,
  );
}

// ------------------------------------------------ S2b 抢同一个位置（跨实例）
console.log("\n── S2b 抢同一个位置：两台机器同时把卡拖到第 0 位 ──");
{
  // 以前这里是"必然并列"（两张卡各自看到列里没别人，都写 0）；
  // 两个进程同时钉第 0 位：服务端"给别人腾地方"那句区间 UPDATE 会把同列插入串行化，
  // 所以并列不该出现（v2.22.15 量过：摘掉任何额外列锁，40 并发 × 2 轮并列仍是 0）。
  const ids = createdIssueIds.slice(0, Math.min(CONCURRENCY, createdIssueIds.length));
  const tasks = ids.map((id, i) => {
    const base = pickBase(i);
    return () =>
      apiOn(base, "/board/issue/move", tokenOf(base), {
        method: "PUT",
        body: { issueId: id, targetColumnId: dstColumn.id, sortOrder: 0 },
      });
  });
  const outcomes = await runPool(tasks);
  const stats = summarize("  抢列顶", outcomes);
  const httpFails = outcomes.filter(isHttpFailure).length;
  const dup = ids.length
    ? sqlScalar(
        `SELECT IFNULL(SUM(c - 1), 0) FROM (SELECT sort_order, COUNT(1) c FROM issues ` +
          `WHERE column_id = ${dstColumn.id} AND deleted = 0 AND id IN (${ids.join(",")}) ` +
          `GROUP BY sort_order HAVING c > 1) t`,
      )
    : 0;
  record(
    "跨实例抢列顶：全部成功且不留并列排序位",
    httpFails === 0 && dup === 0 && ids.length > 0,
    `${ids.length} 张卡，产品回错误 ${httpFails} 个，并列排序位 ${dup} 个，p95 ${pct(stats.times, 95)}ms`,
  );
}

// ------------------------------------------------ S3 抢同一张卡（跨实例）
console.log("\n── S3 抢同一张卡：同一张卡被两台机器同时拖 ──");
{
  const victim = createdIssueIds[0];
  if (!victim) {
    record("同一张卡被跨实例并发拖动", false, "S1 没造出卡片，跳过");
  } else {
    const before = sqlScalar(`SELECT in_progress_seconds FROM issues WHERE id = ${victim}`);
    const ATTEMPTS = Math.max(6, Math.min(12, CONCURRENCY));
    const tasks = Array.from({ length: ATTEMPTS }, (_, i) => {
      const base = pickBase(i);
      return () =>
        apiOn(base, "/board/issue/move", tokenOf(base), {
          method: "PUT",
          body: {
            issueId: victim,
            targetColumnId: i % 2 === 0 ? dstColumn.id : srcColumn.id,
            sortOrder: 0,
          },
        });
    });
    const outcomes = await runPool(tasks);
    summarize("  抢卡", outcomes);
    const fiveHundreds = outcomes.filter((o) => o.status >= 500).length;
    const broken = outcomes.filter(isTransport).length;
    const row = sqlRaw(
      `SELECT column_id, sort_order, status FROM issues WHERE id = ${victim}`,
    ).split("\t");
    const colId = Number(row[0]);
    const after = sqlScalar(`SELECT in_progress_seconds FROM issues WHERE id = ${victim}`);
    record(
      "跨实例抢同一张卡：不 500、连接不断",
      fiveHundreds === 0 && broken === 0,
      `500 ${fiveHundreds} 个 / 连接断开 ${broken} 个，` +
        `状态码 ${JSON.stringify(outcomes.reduce((a, o) => ((a[o.status] = (a[o.status] || 0) + 1), a), {}))}`,
    );
    record(
      "跨实例抢同一张卡：最终列与状态自洽",
      Number.isFinite(colId) &&
        ((colId === dstColumn.id && /DONE|IN_PROGRESS/.test(row[2] ?? "")) ||
          (colId === srcColumn.id && /TODO|IN_PROGRESS/.test(row[2] ?? ""))),
      `最终 column_id=${colId} status=${row[2]} sort_order=${row[1]}（起点列 ${srcColumn.id} / 目标列 ${dstColumn.id}）`,
    );
    record(
      "跨实例抢同一张卡：计时没被写坏",
      Number.isFinite(after) && after >= 0 && after - before < 3600,
      `${before}s → ${after}s`,
    );
  }
}

// ------------------------------------------------ S4 快照行 + 日志放大（跨实例）
console.log("\n── S4 快照行与日志：混合移动之后派生数据还准不准 ──");
{
  const ids = createdIssueIds.slice(0, Math.min(CONCURRENCY, createdIssueIds.length));
  const logTable = sqlRaw("SHOW TABLES LIKE 'activity_logs'") ? "activity_logs" : null;
  const logBefore = logTable
    ? sqlScalar(
        `SELECT COUNT(1) FROM activity_logs WHERE project_id = ${projectId} AND action = 'MOVE'`,
      )
    : 0;
  const before = innodbCounters();
  const tasks = ids.map((id, i) => {
    const base = pickBase(i);
    return () =>
      apiOn(base, "/board/issue/move", tokenOf(base), {
        method: "PUT",
        body: {
          issueId: id,
          targetColumnId: i % 2 === 0 ? dstColumn.id : srcColumn.id,
          sortOrder: i,
        },
      });
  });
  const outcomes = await runPool(tasks);
  const stats = summarize("  混合移动", outcomes);
  const after = innodbCounters();
  const logAfter = logTable
    ? sqlScalar(
        `SELECT COUNT(1) FROM activity_logs WHERE project_id = ${projectId} AND action = 'MOVE'`,
      )
    : 0;
  const logDelta = logAfter - logBefore;
  const okCount = stats.ok.length;
  const broken = outcomes.filter(isTransport).length;
  const httpFails = outcomes.filter(isHttpFailure).length;
  const deadlocks = (after.Innodb_deadlocks ?? 0) - (before.Innodb_deadlocks ?? 0);
  const lockWaits = (after.Innodb_row_lock_waits ?? 0) - (before.Innodb_row_lock_waits ?? 0);

  record(
    "跨实例混合移动全部成功",
    httpFails === 0,
    `成功 ${okCount}/${outcomes.length}（产品回错误 ${httpFails} 个 / 连接断开 ${broken} 个），` +
      `死锁 +${deadlocks}，锁等待 +${lockWaits}`,
  );
  record(
    "跨实例移动：一次移动仍只落一条活动日志",
    logTable ? logDelta >= okCount && logDelta <= outcomes.length : true,
    logTable
      ? `MOVE 日志 +${logDelta}，成功 ${okCount} / 请求 ${outcomes.length}`
      : "没有 activity_logs 表，跳过",
  );
  // 派生快照：两台实例都该在提交后刷新它，且不该把行写丢
  const snapRows = sqlRows(
    "SELECT COUNT(1) FROM information_schema.tables " +
      `WHERE table_schema = '${DB_NAME}' AND table_name = 'delivery_analytics_snapshots'`,
  );
  if (snapRows.length && Number(snapRows[0][0]) > 0) {
    const snap = sqlRows(
      `SELECT COUNT(1), COUNT(DISTINCT snapshot_date) FROM delivery_analytics_snapshots ` +
        `WHERE project_id = ${projectId}`,
    );
    record(
      "跨实例移动后派生快照仍在（没有被并发写丢）",
      Number(snap[0]?.[0] ?? 0) > 0,
      `该项目快照 ${snap[0]?.[0]} 行 / ${snap[0]?.[1]} 个日期`,
    );
  } else {
    console.log("  （跳过）库里没有 delivery_analytics_snapshots 表");
  }
}

// ------------------------------------------------ S5 AI 每日额度（跨实例）
console.log("\n── S5 AI 每日额度：两台机器必须报同一个数 ──");
{
  // 为什么这条在"跨实例"里：用量原来记在 `AiService` 的进程内 Map 里，两台实例各算一份 ——
  // 用户实际能用 2 倍额度，而 `/api/ai/usage` 报的「剩余次数」还随"问到哪个实例"变，
  // 界面上那个数字就是假的。现在用量落在 `ai_usage_daily`（迁移 V31）。
  const hasTable = sqlRows("SHOW TABLES LIKE 'ai_usage_daily'").length > 0;
  const adminId = sqlScalar("SELECT id FROM users WHERE username = 'admin' AND deleted = 0 LIMIT 1", 0);
  record(
    "AI 用量存在库里（跨实例只有一份账）",
    hasTable,
    hasTable
      ? "ai_usage_daily 存在"
      : "库里没有 ai_usage_daily —— 用量还在进程内存里，两台机器各算一份",
  );
  if (hasTable && adminId) {
    // 直接把"今天已用 3 次"写进库（模拟用户已经在别处用过），再看两台实例各报什么
    sqlRaw(
      `INSERT INTO ai_usage_daily (user_id, usage_date, used) VALUES (${adminId}, CURRENT_DATE, 3) ` +
        "ON DUPLICATE KEY UPDATE used = 3",
    );
    const a = (await apiOn(API_A, "/ai/usage", tokenA)).body?.data || {};
    const b = (await apiOn(API_B, "/ai/usage", tokenB)).body?.data || {};
    record(
      "AI 额度：两台实例报的「已用」都等于库里那 3 次",
      Number(a.used) === 3 && Number(b.used) === 3,
      `A used=${a.used}/remaining=${a.remaining}，B used=${b.used}/remaining=${b.remaining}，库里 used=3`,
    );
    sqlRaw(`DELETE FROM ai_usage_daily WHERE user_id = ${adminId} AND usage_date = CURRENT_DATE`);
  } else if (hasTable) {
    record("AI 额度：拿不到 admin 用户 id", false, "库里有表但查不到 admin");
  }
}

// ------------------------------------------------ 收尾
if (!KEEP && createdIssueIds.length) {
  const outs = await runPool(
    createdIssueIds.map((id) => () => apiOn(API_A, `/issues/${id}`, tokenA, { method: "DELETE" })),
  );
  const failed = outs.filter((o) => o.status >= 300).length;
  console.log(
    `\n清理：删除 ${createdIssueIds.length - failed}/${createdIssueIds.length} 张压测卡` +
      (failed ? `（${failed} 张没删掉，用 tools/cleanup-load.sql 兜底）` : ""),
  );
} else if (KEEP) {
  console.log(`\n保留：造出来的 ${createdIssueIds.length} 张卡留在压测项目里（--keep）`);
}

const failed = results.filter((r) => !r.ok);
console.log(`\n=== ${results.length - failed.length}/${results.length} 通过 ===`);
if (failed.length) {
  console.log("失败项：\n" + failed.map((f) => ` - ${f.name}: ${f.detail}`).join("\n"));
  process.exitCode = 1;
}
