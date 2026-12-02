/**
 * 性能探针 · 查询计数（v2.22.10）
 *
 * 干什么：量「一个请求到底查了几次库」。对每个读接口打 N 次，用
 * `SHOW GLOBAL STATUS` 的 `Com_select / Com_insert / Com_update / Com_delete` 前后差值，
 * 算出每次请求的 query 数，按 query 数倒序列出来。
 *
 * 为什么单独一个探针：`perf-probe.mjs` 量的是**快不快**，这个量的是**做了多少事**。
 * 两者不是一回事——接口可以很快但每次打 60 条 SQL（数据再长一点就塌），
 * 也可以很慢但只查 2 条（那是索引或计算的问题）。上轮写路径就是"快不快"看不出问题、
 * 换成"干了几件事"才看见一条写落了两次日志。
 *
 * 判据（经验阈值，写在每行末尾）：
 *   ≤ 1.2      一枪打完
 *   ≤ 5        正常：鉴权 + 主查询 + 几个计数，一个请求五条内不算事
 *   ≤ 9        偏多：能说清是哪几条，但值得看一眼
 *   ≥ 10       ⚠ 要解释：要么是 N+1（列表里每条又查一次），要么是权限判定被反复调用
 *
 * 阈值是量出来的不是拍的：v2.22.10 修完三个 N+1 之后，剩下的大多数接口落在 2~5，
 * 唯一的两个「要解释」是 `/workbench/team`（22）和 `/workbench/my`（21）——它们的成本在
 * 权限判定（`filterTeamAdmins` 固定 4+2×团队 条）和十几条各不相同的单条查询，不是 N+1。
 *
 * 为什么用「全局状态差值」而不是慢查询日志：慢日志只有"超过阈值的"，N+1 单条都很快；
 * 而全局计数在**单请求串行**的前提下差值就是这次请求的开销，不用改代码、不用开 general_log。
 * 前提是探针跑的时候没有别的客户端在写库（本机压测时成立，CI 里也一样）。
 *
 * 用法：
 *   node e2e/query-probe.mjs                    # 默认 5 轮
 *   node e2e/query-probe.mjs --iters 10
 *   node e2e/query-probe.mjs --only workbench   # 只量名字/路径匹配的
 *   node e2e/query-probe.mjs --budget 5         # 任一接口 > 5 次查询就退出码 1（默认不设门槛）
 *
 * 环境变量：
 *   MIMO_API（默认 http://localhost:8080/api）、MIMO_PERF_USER / MIMO_PERF_PASSWORD
 *   MYSQL_BIN（默认 `mysql`，本机要指到装 MySQL 的目录，见仓库外的 LOCAL-ENV.md）
 *   MIMO_DB_HOST（默认 127.0.0.1）、MIMO_DB_PORT（3306）、MIMO_DB_NAME（mimo）
 *   MIMO_DB_USERNAME / MIMO_DB_PASSWORD（和起后端时用的是同一组；密码走 MYSQL_PWD 传，不落命令行）
 *
 * 数据：要大数量基线先跑 `tools/seed-load.sql`，量完 `tools/cleanup-load.sql` 清掉。
 * 这是探针不是用例——**慢/多不报错**（除非给了 --budget），但登录失败、连不上 MySQL、
 * `--only` 没匹配会退出码非 0（尺子自己坏了要喊出来）。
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
const ITERS = Math.max(1, Number(argOf("iters", "5")));
const BUDGET = Number(argOf("budget", "0"));
const ONLY = argOf("only", "");

const COUNTERS = ["Com_select", "Com_insert", "Com_update", "Com_delete"];

function readCounters() {
  const sql = `SHOW GLOBAL STATUS WHERE Variable_name IN (${COUNTERS.map((c) => `'${c}'`).join(",")})`;
  let out;
  try {
    out = execFileSync(
      MYSQL_BIN,
      ["-u", DB_USER, "-h", DB_HOST, "-P", DB_PORT, "-N", "-B", "-e", sql, DB_NAME],
      // 密码走 MYSQL_PWD：既不出现在进程列表里，也不会在 stderr 里刷一句 warning
      { encoding: "utf8", env: { ...process.env, MYSQL_PWD: DB_PASS } },
    );
  } catch (e) {
    console.error(`读不到 MySQL 全局状态：${e.message.split("\n")[0]}`);
    console.error(`  MYSQL_BIN=${MYSQL_BIN}  ${DB_USER}@${DB_HOST}:${DB_PORT}/${DB_NAME}`);
    console.error("  本机的 mysql 路径见仓库外的 LOCAL-ENV.md；密码用 MIMO_DB_PASSWORD 传。");
    process.exit(2);
  }
  const counters = {};
  for (const line of out.split(/\r?\n/)) {
    const [k, v] = line.split("\t");
    if (k && v !== undefined) counters[k.trim()] = Number(v.trim());
  }
  const missing = COUNTERS.filter((c) => !Number.isFinite(counters[c]));
  if (missing.length) {
    console.error(`MySQL 没返回这些计数器：${missing.join(", ")}（权限不够？）`);
    process.exit(2);
  }
  return counters;
}

const diff = (after, before) =>
  COUNTERS.reduce((acc, c) => {
    acc[c] = after[c] - before[c];
    return acc;
  }, {});

const totalQueries = (d) => d.Com_select + d.Com_insert + d.Com_update + d.Com_delete;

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

let fail = 0;

async function count(label, path, token) {
  // 先空跑一次：第一枪常带连接池/统计缓存，计进去会偏高
  const warm = await api(path, token);
  if (warm.status >= 400) {
    fail += 1;
    return { label, path, status: warm.status, perCall: NaN, samples: [], err: `HTTP ${warm.status}` };
  }
  const samples = [];
  for (let i = 0; i < ITERS; i += 1) {
    const before = readCounters();
    const r = await api(path, token);
    const after = readCounters();
    if (r.status >= 400) {
      fail += 1;
      return { label, path, status: r.status, perCall: NaN, samples, err: `HTTP ${r.status}` };
    }
    samples.push(totalQueries(diff(after, before)));
  }
  const perCall = samples.reduce((a, b) => a + b, 0) / samples.length;
  return { label, path, status: 200, perCall, samples };
}

const verdict = (n) => {
  if (!Number.isFinite(n)) return "?";
  if (n <= 1.2) return "一枪";
  if (n <= 5) return "正常";
  if (n <= 9) return "偏多";
  return "⚠ 要解释";
};

const token = await login();

// 和 perf-probe 一样：优先压测数据，没有就退回演示数据
const teams = await api("/teams/my", token);
const teamList = teams.body?.data || [];
const loadTeam = teamList.find((t) => t.name === "压测团队") || teamList[0];
const projects = loadTeam ? await api(`/projects/team/${loadTeam.id}`, token) : { body: { data: [] } };
const projectList = projects.body?.data || [];
const loadProject = projectList.find((p) => String(p.key).startsWith("LOAD")) || projectList[0];
const projectId = loadProject?.id || 1;
const teamId = loadTeam?.id || 1;

const board = await api(`/board/${projectId}`, token);
const someIssueId = board.body?.data?.columns?.flatMap?.((c) => c.issues || [])?.[0]?.id || null;
const someSprintId = (await api(`/sprints/project/${projectId}`, token)).body?.data?.[0]?.id || null;
const myUserId = (await api("/user/profile", token)).body?.data?.id || null;

const targets = [
  // 基线：这个接口只读一行自己，用它标定「每条请求固定要花几次查询」（鉴权/拦截器等）
  { label: "〔基线〕我的资料", path: "/user/profile" },
  { label: "看板（列+全部卡片）", path: `/board/${projectId}` },
  { label: "全员任务流（分页 8 人）", path: "/workbench/team?memberPage=1&pageSize=8" },
  { label: "我的工作台", path: "/workbench/my" },
  { label: "团队成员列表", path: `/teams/${teamId}/members` },
  { label: "在线人数", path: `/teams/${teamId}/presence` },
  { label: "项目列表（团队）", path: `/projects/team/${teamId}` },
  { label: "项目统计卡片", path: `/reports/stats/${projectId}` },
  { label: "速率图（velocity）", path: `/analytics/project/${projectId}/velocity` },
  { label: "累积流图（CFD）", path: `/analytics/project/${projectId}/cfd` },
  { label: "甘特图", path: `/gantt/project/${projectId}` },
  { label: "工作流配置", path: `/workflow/project/${projectId}/type/STORY` },
  { label: "用户搜索（100 命中）", path: "/user/search?keyword=load" },
  { label: "未读通知数", path: "/notifications/unread-count" },
  ...(someIssueId
    ? [
        { label: "工作项详情", path: `/issues/${someIssueId}` },
        { label: "评论列表", path: `/comments/issue/${someIssueId}` },
        { label: "附件列表", path: `/attachments/issue/${someIssueId}` },
        { label: "历史动态（按对象）", path: `/audit-logs/target?targetType=ISSUE&targetId=${someIssueId}&limit=50` },
      ]
    : []),
  ...(someSprintId
    ? [
        { label: "燃尽图", path: `/sprints/${someSprintId}/burndown` },
        { label: "迭代概览", path: `/sprints/${someSprintId}/stats` },
      ]
    : []),
  { label: "审计日志（默认翻页）", path: "/audit-logs?page=1&size=20" },
  ...(myUserId ? [{ label: "审计日志（按操作人）", path: `/audit-logs?page=1&size=20&userId=${myUserId}` }] : []),
  { label: "项目列表（我参与的）", path: "/projects/my" },
  { label: "我的通知（分页）", path: "/notifications?page=1&size=20" },
  { label: "团队列表", path: "/teams/my" },
];

const picked = ONLY ? targets.filter((t) => t.label.includes(ONLY) || t.path.includes(ONLY)) : targets;
if (!picked.length) {
  console.error(`--only "${ONLY}" 没匹配到任何接口`);
  process.exit(2);
}

console.log(`\n查询计数探针 · ${API}`);
console.log(`数据：团队=${loadTeam?.name || "?"}（${teamId}） 项目=${loadProject?.name || "?"}（${projectId}） 轮次=${ITERS}`);
console.log(`计数：${DB_USER}@${DB_HOST}:${DB_PORT}/${DB_NAME} 的 Com_select/insert/update/delete 差值`);
console.log(`提示：要大数量基线先跑 tools/seed-load.sql；跑完用 tools/cleanup-load.sql 清掉。\n`);

const rows = [];
for (const t of picked) rows.push(await count(t.label, t.path, token));
rows.sort((a, b) => (Number.isFinite(b.perCall) ? b.perCall : -1) - (Number.isFinite(a.perCall) ? a.perCall : -1));

const pad = (s, n) => String(s).padEnd(n);
const padL = (s, n) => String(s).padStart(n);
console.log(`${pad("接口", 26)} ${padL("查询/请求", 9)} ${padL("最少", 5)} ${padL("最多", 5)}  ${pad("判定", 12)} 状态`);
console.log("-".repeat(78));
for (const r of rows) {
  const mn = r.samples.length ? Math.min(...r.samples) : "?";
  const mx = r.samples.length ? Math.max(...r.samples) : "?";
  const per = Number.isFinite(r.perCall) ? r.perCall.toFixed(1) : "?";
  console.log(
    `${pad(r.label, 26)} ${padL(per, 9)} ${padL(mn, 5)} ${padL(mx, 5)}  ${pad(verdict(r.perCall), 12)} ${r.status}` +
      (r.err ? ` ${r.err}` : ""),
  );
}

const worst = rows.filter((r) => Number.isFinite(r.perCall)).slice(0, 5);
if (worst.length) {
  console.log(`\n前五名（查询次数）：`);
  for (const r of worst) console.log(`  ${r.perCall.toFixed(1)} 次/请求  ${r.label}`);
}

if (fail) {
  console.error(`\n有 ${fail} 个接口没跑通（HTTP 4xx/5xx）——探针自己坏了要先修，别把数字当真。`);
  process.exit(2);
}

if (BUDGET > 0) {
  const over = rows.filter((r) => Number.isFinite(r.perCall) && r.perCall > BUDGET);
  if (over.length) {
    console.error(`\n超出预算（> ${BUDGET} 次/请求）：`);
    for (const r of over) console.error(`  ${r.perCall.toFixed(1)}  ${r.label}`);
    process.exit(1);
  }
  console.log(`\n全部接口都在预算内（≤ ${BUDGET} 次/请求）。`);
}
