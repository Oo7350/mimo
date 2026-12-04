/**
 * 并发写探针（v2.22.14）——把「一个人点得很顺」变成「二十个人同时点还站得住吗」。
 *
 * 为什么单独一支：`perf-write.mjs` 量的是**串行**写延迟（一次一个请求），
 * 它证明的是"单次写多快"，证明不了任何跟并发有关的事：抢号、抢排序位、
 * 抢同一份快照行、连接池打满、MySQL 死锁。这些只在同时发生时才出现。
 *
 * 四个场景，每个都先量数字、再断言"该成立的事有没有成立"：
 *
 *   S1 抢任务编号    20 并发在同一项目建卡 → 编号是否唯一、有没有被 409 挡回去
 *   S2 抢排序位      20 张卡同时拖进同一列 → 该列内 sortOrder 是否重复
 *   S3 抢同一张卡    同一张卡被 20 个请求同时拖 → 最终状态是否自洽、有没有 500
 *   S4 抢快照行      40 个移动同时进同一项目 → 死锁/锁等待、p95、日志放大
 *
 * 跑法：
 *   node e2e/perf-concurrent.mjs                     # 默认 20 并发
 *   node e2e/perf-concurrent.mjs --concurrency 40 --rounds 3
 *   node e2e/perf-concurrent.mjs --keep              # 保留造出来的卡片，便于手工看现场
 *
 * 前置：库里得有 `tools/seed-load.sql` 造的「压测团队」（和 perf-write 同一个约定）——
 * 没找到就 exit 2，**绝不往演示项目里灌脏数据**。
 *
 * 环境变量：MIMO_API / MIMO_PERF_USER / MIMO_PERF_PASSWORD，
 * 以及读库用的 MYSQL_BIN / MIMO_DB_*（默认值与 query-probe 一致）。
 */
import { execFileSync } from "node:child_process";

const API = process.env.MIMO_API || "http://localhost:8080/api";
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

// 无人值守运行时（CI）最怕"exit 1 但不知道为什么"：Actions 的日志要鉴权，
// 匿名只能读到注解。所以**任何**未捕获的异常都要打成人话 + 非零退出，
// 让注解里的前几行就是原因（run #64 就是只拿到一个 exit 1）。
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
// 毫秒后 6 位约 16.7 分钟就重复一次，而 S1 现在按标题前缀回查库（以库为准），
// 撞上上一轮的标题会把"这批落了几行"算错，所以再拼一小段随机。
const STAMP = Date.now().toString().slice(-6) + Math.random().toString(36).slice(2, 5);

// 开场先把"我在连谁"打一行：CI 上红的时候，这一行就能区分
// "后端没起来" / "连错库" / "探针参数没传进去"。
console.log(
  `[env] api=${API} mysql=${MYSQL_BIN} ${DB_USER}@${DB_HOST}:${DB_PORT}/${DB_NAME} ` +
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
  const n = Number(out.split(/\r?\n/)[0]);
  return Number.isFinite(n) ? n : fallback;
}

/** InnoDB 的两个"并发疼点"计数器：锁等待与死锁 */
function innodbCounters() {
  const out = sqlRaw(
    "SHOW GLOBAL STATUS WHERE Variable_name IN " +
      "('Innodb_row_lock_waits','Innodb_row_lock_time','Innodb_deadlocks')",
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
 * 一次 HTTP 调用。
 *
 * `Connection: close`：**每个请求一条新连接**。原因是量出来的（BUG-180，CI run #67）：
 * Node 20 的 fetch（undici）会复用 keep-alive 连接，如果服务端正好在这一刻把空闲连接关了
 * （Tomcat 的 maxKeepAliveRequests / keepAliveTimeout），客户端拿到的是
 * `TypeError: terminated`——**跟并发写本身没关系**，却会被算成"建卡失败"。
 * 关掉复用之后每个请求都要重新握手，对服务端只会更苛刻，不是把测试放水。
 */
async function api(path, token, options = {}) {
  const started = process.hrtime.bigint();
  const res = await fetch(`${API}${path}`, {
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
  return { status: res.status, body, ms };
}

async function login() {
  const res = await api("/auth/login", null, {
    method: "POST",
    body: { username: USER, password: PASS },
  });
  const token = res.body?.data?.token;
  if (!token) {
    console.error(`[退出] 登录失败：status=${res.status} ${JSON.stringify(res.body).slice(0, 160)}`);
    process.exit(2);
  }
  return token;
}

/**
 * 同时放 N 个请求出去，全部收回来再算账。
 *
 * 用 `Promise.allSettled` 而不是 `Promise.all`：一个请求失败不该让整轮数据丢掉——
 * 失败率本身就是这个探针要量的东西。
 */
async function runPool(tasks) {
  const outcomes = await Promise.allSettled(tasks.map((fn) => fn()));
  return outcomes.map((o) => (o.status === "fulfilled" ? o.value : { status: 0, error: String(o.reason) }));
}

/** 网络层断开（连不上、连接被重置、响应没读完）——不是产品回的错，要单独算 */
const isTransport = (o) => !o || !o.status;

/** 产品真的回了错误码（4xx/5xx）：这类才算"并发写失败" */
const isHttpFailure = (o) => !!o && o.status >= 400;

/** 读库拿行，返回二维数组（`mysql -N -B` 的制表符输出） */
function sqlRows(sql) {
  const out = sqlRaw(sql);
  return out ? out.split(/\r?\n/).map((line) => line.split("\t")) : [];
}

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

// ---------------------------------------------------------------- 主流程

const token = await login();

const teams = (await api("/teams/my", token)).body?.data || [];
const loadTeam = teams.find((t) => t.name === "压测团队");
if (!loadTeam) {
  console.error(
    "\n[退出] 没找到「压测团队」。并发探针只打量级数据，绝不往演示库写脏数据。\n" +
      "  先跑：mysql -u mimo -p mimo < tools/seed-load.sql\n",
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
const columns = (board?.columns || []).filter((c) => c.isTerminal !== true);
if (columns.length < 2) {
  console.error("[退出] 压测项目至少要有两列（一列放卡、一列当目标）");
  process.exit(2);
}
const [srcColumn, dstColumn] = columns;

console.log(`\n并发写探针 · ${API}`);
console.log(`数据：团队=${loadTeam.name}（${loadTeam.id}） 项目=${loadProject.name}（${projectId}）`);
console.log(`并发=${CONCURRENCY} 轮次=${ROUNDS} 源列=「${srcColumn.name}」 目标列=「${dstColumn.name}」\n`);

const createdIssueIds = [];

// ------------------------------------------------ S1 抢任务编号
console.log("── S1 抢任务编号：同一项目里同时建卡 ──");
{
  const before = innodbCounters();
  const keys = [];
  const failures = [];
  const transport = [];
  let okResponses = 0;
  let stats = null;

  for (let round = 0; round < ROUNDS; round++) {
    const tasks = Array.from({ length: CONCURRENCY }, (_, i) => () =>
      api("/issues", token, {
        method: "POST",
        body: {
          projectId,
          type: "TASK",
          title: `PERF-C-${STAMP}-r${round}-${i}`,
          priority: "MEDIUM",
          status: "TODO",
          columnId: srcColumn.id,
        },
      }),
    );
    const outcomes = await runPool(tasks);
    if (!stats) stats = summarize("  建卡", outcomes);
    for (const o of outcomes) {
      if (isTransport(o)) {
        // 响应没回来 —— 不能直接算"产品失败"，也别猜，下面以库里为准
        transport.push(String(o.error).slice(0, 60));
      } else if (o.status >= 200 && o.status < 300) {
        okResponses++;
      } else {
        failures.push(`${o.status}:${o.body?.message || "?"}`);
      }
    }
  }

  // **以库为准**（BUG-180）：并发下面"响应丢了但写成功"是会发生的，
  // 只看响应会把一次连接重置说成"建卡失败"，还会让"连号"看起来有洞。
  // 这里把这一批的落库结果读回来，唯一性/连号都按真实数据判。
  const dbRows = sqlRows(
    `SELECT id, issue_key FROM issues WHERE project_id = ${projectId} ` +
      `AND title LIKE 'PERF-C-${STAMP}-%' AND deleted = 0 ORDER BY issue_key`,
  );
  for (const [id, key] of dbRows) {
    createdIssueIds.push(Number(id));
    keys.push(key);
  }

  const after = innodbCounters();
  const unique = new Set(keys).size;
  const dup = keys.length - unique;
  // 连号：序列表是"取一个走一个"，所以这一批必须是一段连续区间。
  // 老办法（MAX+1 撞了就重取）会跳过被撞掉的那些号 —— 这条就是盯它别再回来。
  const seqs = keys
    .map((k) => Number(String(k).split("-").pop()))
    .filter((n) => Number.isFinite(n))
    .sort((a, b) => a - b);
  const contiguous = seqs.length > 0 && seqs[seqs.length - 1] - seqs[0] + 1 === seqs.length;
  const expectRows = CONCURRENCY * ROUNDS;
  record(
    "并发建卡全部成功（没有被编号冲突挡回去）",
    failures.length === 0 && dbRows.length >= expectRows,
    `库里 ${dbRows.length}/${expectRows} 行（产品回 200 的 ${okResponses} 次），` +
      `产品回错误 ${failures.length} 个` +
      (failures.length ? `（前 3 个：${failures.slice(0, 3).join(" ｜ ")}）` : ""),
  );
  if (transport.length) {
    // 观察项：不判红。连接被重置是客户端/中间层的事，产品有没有写成功由上面的库核对回答。
    console.log(
      `  （观察）网络层断开 ${transport.length} 个：${transport[0]} —— 已按库里为准核对${""}`,
    );
  }
  record(
    "并发建出来的任务编号不重复",
    dup === 0,
    `编号 ${keys.length} 个，去重后 ${unique} 个${dup ? `（重复 ${dup} 个）` : ""}`,
  );
  record(
    "编号是连号的（没有因为重试被跳号）",
    contiguous,
    seqs.length
      ? `${seqs[0]} … ${seqs[seqs.length - 1]}，共 ${seqs.length} 个` +
        (contiguous ? "（连续）" : "（中间有空洞 —— 取号被跳过了）")
      : "没造出编号",
  );
  console.log(
    `  InnoDB：锁等待 +${(after.Innodb_row_lock_waits ?? 0) - (before.Innodb_row_lock_waits ?? 0)}，` +
      `死锁 +${(after.Innodb_deadlocks ?? 0) - (before.Innodb_deadlocks ?? 0)}`,
  );
}

// ------------------------------------------------ S2 抢排序位
console.log("\n── S2 抢排序位：多张卡同时拖进同一列 ──");
{
  const ids = createdIssueIds.slice(0, CONCURRENCY);
  const tasks = ids.map((id) => () =>
    api("/board/issue/move", token, {
      method: "PUT",
      // 每个客户端都以为自己是"插到第 0 位"——这就是真实里两个人同时往列顶拖的样子
      body: { issueId: id, targetColumnId: dstColumn.id, sortOrder: 0 },
    }),
  );
  const outcomes = await runPool(tasks);
  const stats = summarize("  移动", outcomes);
  const okIds = outcomes
    .map((o, i) => (o.status >= 200 && o.status < 300 ? ids[i] : null))
    .filter(Boolean);
  const landed = okIds.length
    ? sqlScalar(`SELECT COUNT(1) FROM issues WHERE id IN (${okIds.join(",")}) AND column_id = ${dstColumn.id}`)
    : 0;
  record(
    "并发拖拽的卡都落到了目标列",
    landed === okIds.length && okIds.length > 0,
    `目标列里找到 ${landed}/${okIds.length} 张`,
  );
  // 并发同时钉在同一个位置会不会留下并列排序位（v2.22.15 起是**断言**）。
  // 以前这里是"如实报数字但不判红"，因为两张卡同时看到"列里没别人"、都写 0 是必然的；
  // 服务端"给别人腾地方"那句区间 UPDATE 会把同列的插入串行化，所以这件事不该发生——
  // 用户看到的是自己那张没上去。
  const batchedDup = okIds.length
    ? sqlScalar(
        `SELECT IFNULL(SUM(c - 1), 0) FROM (SELECT sort_order, COUNT(1) c FROM issues ` +
          `WHERE column_id = ${dstColumn.id} AND deleted = 0 AND id IN (${okIds.join(",")}) ` +
          `GROUP BY sort_order HAVING c > 1) t`,
      )
    : 0;
  record(
    "并发拖到列顶不留并列排序位（同列插入被区间锁串行化）",
    okIds.length > 0 && batchedDup === 0,
    `${okIds.length} 张卡，并列排序位 ${batchedDup} 个`,
  );
  record(
    "并发移动没有因为抢排序位而失败",
    outcomes.every((o) => o.status >= 200 && o.status < 300),
    `${okIds.length}/${ids.length} 成功`,
  );
  console.log(`  ${stats.line}`);
}

// ------------------------------------------------ S2b 串行拖到列顶：必须真的到最上面
console.log("\n── S2b 串行「拖到最上面」：卡片得真的排第一 ──");
{
  // v2.22.14 之前服务端把 sortOrder 原样写库、不挪别人，于是拖到顶上会和原位那张并列，
  // 列内排序是稳定的 → 用户看到卡片还在下面。这条盯的就是这个"界面撒谎"。
  const victim = createdIssueIds[createdIssueIds.length - 1];
  if (!victim) {
    record("拖到列顶后排第一", false, "S1 没造出卡片，跳过");
  } else {
    const res = await api("/board/issue/move", token, {
      method: "PUT",
      body: { issueId: victim, targetColumnId: dstColumn.id, sortOrder: 0 },
    });
    const boardAfter = (await api(`/board/${projectId}`, token)).body?.data;
    const col = (boardAfter?.columns || []).find((c) => c.id === dstColumn.id);
    const first = (col?.issues || [])[0];
    record(
      "拖到列顶后确实排在第一位",
      res.status === 200 && first?.id === victim,
      first?.id === victim
        ? `列内第一张就是刚拖的那张（${first.issueKey}）`
        : `列内第一张是 ${first?.issueKey ?? "空"}，不是刚拖的（期望 id=${victim}）`,
    );
  }
}

// ------------------------------------------------ S3 抢同一张卡
console.log("\n── S3 抢同一张卡：20 个请求同时拖同一张 ──");
{
  const victim = createdIssueIds[0];
  if (!victim) {
    record("同一张卡被并发拖动", false, "S1 没造出卡片，跳过");
  } else {
    const before = sqlScalar(`SELECT in_progress_seconds FROM issues WHERE id = ${victim}`);
    const tasks = Array.from({ length: CONCURRENCY }, (_, i) => () =>
      api("/board/issue/move", token, {
        method: "PUT",
        body: {
          issueId: victim,
          targetColumnId: i % 2 === 0 ? dstColumn.id : srcColumn.id,
          sortOrder: i,
        },
      }),
    );
    const outcomes = await runPool(tasks);
    summarize("  抢卡", outcomes);
    const after = sqlScalar(`SELECT in_progress_seconds FROM issues WHERE id = ${victim}`);
    const row = sqlRaw(
      `SELECT column_id, sort_order, status FROM issues WHERE id = ${victim}`,
    ).split("\t");
    const colId = Number(row[0]);
    const fiveHundreds = outcomes.filter((o) => o.status >= 500).length;
    const broken = outcomes.filter(isTransport).length;
    record(
      "同一张卡被并发拖动时不 500、不死锁",
      fiveHundreds === 0 && broken === 0,
      `500 ${fiveHundreds} 个 / 连接被断开 ${broken} 个，` +
        `状态码 ${JSON.stringify(outcomes.reduce((a, o) => ((a[o.status] = (a[o.status] || 0) + 1), a), {}))}`,
    );
    record(
      "最终状态自洽（列与状态对得上）",
      Number.isFinite(colId) &&
        ((colId === dstColumn.id && /DONE|IN_PROGRESS/.test(row[2] ?? "")) ||
          (colId === srcColumn.id && /TODO|IN_PROGRESS/.test(row[2] ?? ""))),
      `最终 column_id=${colId} status=${row[2]} sort_order=${row[1]}（起点列 ${srcColumn.id} / 目标列 ${dstColumn.id}）`,
    );
    record(
      "计时没被并发写坏（in_progress_seconds 不变负）",
      Number.isFinite(after) && after >= 0 && after - before < 3600,
      `${before}s → ${after}s（并发拖动只该累计一小段，不该跳成小时级）`,
    );
  }
}

// ------------------------------------------------ S4 抢快照行（整体吞吐 + 日志放大）
console.log("\n── S4 抢快照行：一批移动同时进同一项目 ──");
{
  const ids = createdIssueIds.slice(0, CONCURRENCY);
  const logBefore = sqlScalar(
    `SELECT COUNT(1) FROM activity_logs WHERE project_id = ${projectId} AND action = 'MOVE'`,
  );
  const before = innodbCounters();
  const tasks = ids.map((id, i) => () =>
    api("/board/issue/move", token, {
      method: "PUT",
      body: { issueId: id, targetColumnId: i % 2 === 0 ? dstColumn.id : srcColumn.id, sortOrder: i },
    }),
  );
  const outcomes = await runPool(tasks);
  const stats = summarize("  混合移动", outcomes);
  const after = innodbCounters();
  const logAfter = sqlScalar(
    `SELECT COUNT(1) FROM activity_logs WHERE project_id = ${projectId} AND action = 'MOVE'`,
  );
  const okCount = stats.ok.length;
  const logDelta = logAfter - logBefore;
  const deadlocks = (after.Innodb_deadlocks ?? 0) - (before.Innodb_deadlocks ?? 0);
  const lockWaits = (after.Innodb_row_lock_waits ?? 0) - (before.Innodb_row_lock_waits ?? 0);
  const httpFails = outcomes.filter(isHttpFailure).length;
  record(
    "并发移动全部成功（没有因为抢同一份快照行而失败）",
    httpFails === 0,
    `成功 ${okCount}/${outcomes.length}（产品回错误 ${httpFails} 个），死锁 +${deadlocks}，锁等待 +${lockWaits}`,
  );
  const brokenMoves = outcomes.filter(isTransport).length;
  record(
    "一次移动仍然只落一条活动日志（并发下也不能放大）",
    logDelta >= okCount && logDelta <= outcomes.length,
    `MOVE 日志 +${logDelta}，成功 ${okCount} / 请求 ${outcomes.length}` +
      (brokenMoves ? `（其中 ${brokenMoves} 个连接被断开，响应丢了但可能已写成功）` : ""),
  );
  record(
    "并发移动 p95 在可接受范围（< 1500ms）",
    pct(stats.times, 95) < 1500,
    `p95 ${pct(stats.times, 95)}ms / max ${pct(stats.times, 100)}ms（并发 ${CONCURRENCY}）`,
  );
}

// ------------------------------------------------ 收尾
if (!KEEP && createdIssueIds.length) {
  const outs = await runPool(
    createdIssueIds.map((id) => () => api(`/issues/${id}`, token, { method: "DELETE" })),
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
