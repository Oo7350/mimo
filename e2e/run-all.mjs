/**
 * 一条命令跑完全部 e2e 套件。
 *
 * 为什么有它：以前每次回归要手敲 7~12 条命令，还得记住每个脚本吃的参数不一样
 * （浏览器套件吃前端地址，`authz.mjs` 吃的是 API 地址），漏跑一套自己都不知道。
 * 对应用 bug-log 里的 KNOWN-024「e2e 未接 CI」。
 *
 * 用法：
 *   node e2e/run-all.mjs                                   # 跑全部套件
 *   node e2e/run-all.mjs --probes                           # 连版面/配色探针一起跑
 *   node e2e/run-all.mjs --only admin-flow,review-matrix    # 只跑指定几套
 *   node e2e/run-all.mjs --base http://localhost:5173 --api http://localhost:8080/api
 *
 * 退出码：全部通过 = 0，有失败 = 1（可以直接当 CI 的判据）。
 *
 * 依赖：后端 :8080、前端 :5173 已启动；PLAYWRIGHT_MODULE / PLAYWRIGHT_BROWSERS_PATH 指向装好的 playwright。
 * 注意：套件里有一部分会注册临时账号 / 造测试数据，跑完请执行 e2e/cleanup-residue.sql。
 */
import { spawn } from "node:child_process";
import { fileURLToPath } from "node:url";
import { dirname, join } from "node:path";

const HERE = dirname(fileURLToPath(import.meta.url));

const args = process.argv.slice(2);
const flag = (name) => args.includes(name);
const opt = (name, fallback) => {
  const i = args.indexOf(name);
  return i >= 0 && args[i + 1] ? args[i + 1] : fallback;
};

const BASE = opt("--base", "http://localhost:5173");
const API = opt("--api", process.env.MIMO_API || "http://localhost:8080/api").replace(/\/+$/, "");
const only = opt("--only", "");
const withProbes = flag("--probes");

/**
 * 单套超时（毫秒）。**这是看门狗，不是判据**：本机最慢的一套约 90 秒，
 * 给 6 分钟已经非常宽松；超过就杀掉并明确说是"卡住了"而不是"断言失败"。
 *
 * 为什么要有（CI run #66，v2.22.14 收尾时真遇到）：只改文档的那次推送里，
 * 「跑全部 e2e」这一步在 runner 上跑了 20 多分钟还在 in_progress（同一份代码前一轮只要 5m55s），
 * 而这支脚本的 `run()` 只等子进程 `close`，**没有超时**——于是整套 CI 卡到 job 的 45 分钟上限，
 * 期间没有任何一行输出说明是哪一套卡住了。看门狗把"45 分钟后才知道"变成"6 分钟内指名道姓"。
 */
const SUITE_TIMEOUT_MS = Math.max(
  30000,
  Number(opt("--suite-timeout-ms", process.env.MIMO_E2E_SUITE_TIMEOUT_MS || "360000")),
);

/**
 * 套件清单。
 * 顺序有意义：主链路在前（它挂了，后面的意义就不大），接口级越权在最后（最慢也最独立）。
 */
const SUITES = [
  { file: "main-chain.mjs", name: "主链路", arg: BASE, kind: "suite" },
  { file: "core-flows.mjs", name: "核心流程", arg: BASE, kind: "suite" },
  { file: "review-matrix.mjs", name: "验收矩阵", arg: BASE, kind: "suite" },
  { file: "next-step.mjs", name: "下一步建议", arg: BASE, kind: "suite" },
  { file: "chain-links.mjs", name: "链路口径", arg: BASE, kind: "suite" },
  { file: "workflow-guard.mjs", name: "工作流守卫", arg: BASE, kind: "suite" },
  { file: "workflow-canvas.mjs", name: "工作流画布", arg: BASE, kind: "suite" },
  // 看板列设置（v2.22.16）：改名 / 终态开关在看板上就能改，且"改名不改变语义"要有断言钉着
  { file: "board-column-settings.mjs", name: "看板列设置", arg: BASE, kind: "suite" },
  // 看板列顺序（v2.22.17）：拖动换列序，落库（sort_order）、刷新仍在，并且不能抢走卡片拖拽
  { file: "board-column-order.mjs", name: "看板列顺序", arg: BASE, kind: "suite" },
  { file: "sprint-plan-empty.mjs", name: "迭代空态", arg: BASE, kind: "suite" },
  { file: "admin-flow.mjs", name: "管理员视角", arg: BASE, kind: "suite" },
  // 普通成员主流程（v2.22.31）：仓库里 17 套用例用的都是 admin / zhangsan / lisi，
  // 而 zhangsan、lisi 在开发库里都是**团队管理员** —— "普通成员"这条路其实一直没人走过。
  // 它自己注册账号、造两张卡（一张指派给自己、一张指派给别人），走完主流程后自己删干净。
  { file: "member-flow.mjs", name: "普通成员主流程", arg: BASE, kind: "suite" },
  { file: "presence.mjs", name: "在线状态", arg: BASE, kind: "suite" },
  // 在线人数的"口径"是否写在界面上（KNOWN-002）：用拦截接口覆盖"仅本实例/跨实例"两种口径
  { file: "presence-source-label.mjs", name: "在线口径文案", arg: BASE, kind: "suite" },
  { file: "tour.mjs", name: "新手引导", arg: BASE, kind: "suite" },
  { file: "ai-degrade.mjs", name: "AI 降级", arg: BASE, kind: "suite" },
  { file: "xss-markdown.mjs", name: "Markdown XSS", arg: BASE, kind: "suite" },
  { file: "authz.mjs", name: "接口越权", arg: API, kind: "suite" },
  { file: "issue-recovery.mjs", name: "工作项恢复", arg: BASE, kind: "probe" },
  { file: "completion-gate.mjs", name: "验收与完成", arg: BASE, kind: "probe" },
  { file: "probe-text.mjs", name: "版面探针", arg: BASE, kind: "probe" },
  { file: "probe-layout.mjs", name: "布局探针", arg: BASE, kind: "probe" },
  { file: "theme-audit.mjs", name: "配色审计", arg: BASE, kind: "probe" },
  // 触屏能不能拖列（v2.22.21）：用真的触摸事件（CDP），不是鼠标事件伪装。
  // 它自己会关掉新手引导——遮罩会把触摸事件吃掉，第一版就是这么误判的。
  { file: "probe-touch-drag.mjs", name: "触屏拖列", arg: BASE, kind: "probe" },
  // 跨团队的**写**接口（v2.22.30）：authz.mjs 一直只打读接口，写路径从没量过 ——
  // 一量就发现上传附件/写评论/删工作流/改别人报告/跨项目列/审批混淆代理全都不校验归属。
  { file: "cross-team-guard.mjs", name: "跨团队写越权", arg: BASE, kind: "probe" },
  // 控制台噪声（v2.22.30）：以前**每个页面**都报 unload 权限策略违规，多到没人看。
  { file: "console-clean.mjs", name: "控制台噪声", arg: BASE, kind: "probe" },
  // 分页边界（v2.22.33 / BUG-218）：`authz` 管"能不能看"、`cross-team-guard` 管"能不能写"，
  // 但没人管"一次能要多少"——`size=-1` 一次拉回 9784 条审计日志 / 2.2 MB，`size=null` 直接 500。
  { file: "bounds-guard.mjs", name: "分页边界", arg: BASE, kind: "probe" },
  // 错误契约（v2.22.34 / BUG-221）：业务失败以前一律 HTTP 200 + body code，只认状态码的地方
  // （脚本、网关、浏览器下载）全被骗；现在 401/403/404/409/400 按语义，body 契约一个字没改。
  { file: "error-contract.mjs", name: "错误契约", arg: API, kind: "probe" },
  // 导出这条路（v2.22.34 / BUG-220）：从有 UI 起就没真正下载成功过（把 AxiosResponse 当 Blob），
  // 而且没人量过 —— 这里真点按钮、真收 download 事件、真去读文件头。
  { file: "export-flow.mjs", name: "导出下载", arg: BASE, kind: "probe" },
  // 401 这条路（v2.22.34 / BUG-223）：密码错 vs 会话过期，以前是同一句「登录已过期」，
  // 而真过期时人被守卫弹回首页、什么都没说，还一次弹 7 条提示。
  { file: "session-401.mjs", name: "会话过期", arg: BASE, kind: "probe" },
  // 下载文件名（v2.22.34 / BUG-224）：中文名附件以前会让整个 Content-Disposition 被容器丢掉，
  // 前端退回 "file"（没扩展名）—— 这里同时验响应头和浏览器最后存成什么名字。
  { file: "attachment-name.mjs", name: "附件文件名", arg: BASE, kind: "probe" },
  { file: "project-members.mjs", name: "项目成员闭环", arg: BASE, kind: "probe" },
  // 迭代删除 + 我的申请（v2.22.36）：同一把"闭环"尺子量出来的另外两处断点 ——
  // `sprints` 只有建/改/开始/完成、**没有删除**（建错了只能一直挂着）；
  // 变更申请提完**没有任何"我提交的"入口**（只能回那张卡的版本页签里翻），
  // 审批申请的「我的申请」页签又藏在管理员的「审批管理」页里，普通成员菜单上看不见。
  { file: "sprint-delete-my-requests.mjs", name: "迭代删除 + 我的申请", arg: BASE, kind: "probe" },
  { file: "project-visibility.mjs", name: "项目级可见性", arg: BASE, kind: "probe" },
  { file: "account-lifecycle.mjs", name: "账号生命周期", arg: BASE, kind: "probe" },
  { file: "handover.mjs", name: "离职交接", arg: BASE, kind: "probe" },
  { file: "sprint-close.mjs", name: "迭代收场", arg: BASE, kind: "probe" },
  { file: "recycle-bin.mjs", name: "回收站", arg: BASE, kind: "probe" },
  { file: "recycle-retention.mjs", name: "保留期策略", arg: BASE, kind: "probe" },
  { file: "change-request-loop.mjs", name: "变更申请闭环", arg: BASE, kind: "probe" },
  { file: "change-request-resubmit.mjs", name: "基于这条重提", arg: BASE, kind: "probe" },
  { file: "delete-restore-history.mjs", name: "删卡恢复历史", arg: BASE, kind: "probe" },
  { file: "my-requests-paging.mjs", name: "我的申请分页", arg: BASE, kind: "probe" },
];

const selected = SUITES.filter((s) => {
  if (s.kind === "probe" && !withProbes) return false;
  if (!only) return true;
  return only.split(",").map((x) => x.trim()).some((x) => x === s.file || x === s.file.replace(".mjs", ""));
});

if (!selected.length) {
  console.error(`没有匹配到套件（--only ${only}）`);
  process.exit(1);
}

/** 套件各自打印风格不同，这里把两种都认了：`=== 19/19 通过 ===` 和 `通过 25/25` */
function parseCounts(text) {
  const patterns = [/通过\s*(\d+)\s*\/\s*(\d+)/g, /(\d+)\s*\/\s*(\d+)\s*通过/g];
  let passed = 0;
  let total = 0;
  for (const re of patterns) {
    let m;
    while ((m = re.exec(text)) !== null) {
      passed += Number(m[1]);
      total += Number(m[2]);
    }
    if (total > 0) break;
  }
  return { passed, total };
}

function run(suite) {
  return new Promise((resolve) => {
    const started = Date.now();
    const child = spawn(process.execPath, [join(HERE, suite.file), suite.arg], {
      cwd: join(HERE, ".."),
      // 浏览器套件的位置参数是前端地址，造数和登录也必须指向本轮选择的后端。
      env: { ...process.env, MIMO_API: API },
      // 输出要抓回来统计，所以这里必须 pipe —— 沙箱下若报 EPERM，说明不允许捕获子进程输出
      stdio: ["ignore", "pipe", "pipe"],
    });
    let out = "";
    let timedOut = false;
    child.stdout.on("data", (d) => {
      out += d.toString();
    });
    child.stderr.on("data", (d) => {
      out += d.toString();
    });
    const watchdog = setTimeout(() => {
      timedOut = true;
      // SIGKILL 而不是 SIGTERM：卡在多半是等一个永远不来的事件，SIGTERM 也可能不被处理
      child.kill("SIGKILL");
    }, SUITE_TIMEOUT_MS);
    const finish = (code) => {
      clearTimeout(watchdog);
      if (timedOut) {
        resolve({
          code: 1,
          out: `${out}\n⏱ 超时 ${Math.round(SUITE_TIMEOUT_MS / 1000)} 秒被杀——这套卡住了（不是断言失败）`,
          ms: Date.now() - started,
          timedOut: true,
        });
        return;
      }
      resolve({ code: code ?? 1, out, ms: Date.now() - started });
    };
    child.on("close", finish);
    child.on("error", (e) => {
      clearTimeout(watchdog);
      resolve({ code: 1, out: `启动失败：${e.message}`, ms: Date.now() - started });
    });
  });
}

const results = [];
console.log(`跑 ${selected.length} 项：${selected.map((s) => s.name).join(" / ")}`);
console.log(`前端 ${BASE}${withProbes ? `｜探针已启用` : ""}｜接口 ${API}\n`);

for (const suite of selected) {
  process.stdout.write(`▶ ${suite.name}（${suite.file}）... `);
  const r = await run(suite);
  const counts = parseCounts(r.out);
  const ok = r.code === 0;
  console.log(`${ok ? "通过" : "失败"} ${counts.total ? counts.passed + "/" + counts.total : ""}（${Math.round(r.ms / 1000)}s）`);
  if (!ok) {
    // 失败时把**所有** FAIL 行先列出来（v2.22.30）。
    // 为什么：只打"最后 25 行"会漏掉 FAIL —— run #118 就是 next-step 红了，
    // 而它尾巴的 25 行全是 PASS 和"报告目录"，FAIL 被截在上面看不见，
    // 于是注解里到底是哪一条红、红成什么样，谁也不知道。
    const fails = r.out
      .split("\n")
      .filter((l) => l.includes("FAIL "))
      .slice(0, 12);
    if (fails.length) {
      console.log(`  ── 失败项（${fails.length}${fails.length >= 12 ? "+" : ""} 条）──`);
      for (const line of fails) console.log("  " + line.trim());
    }
    // 再把尾巴打出来，别让人再去翻日志
    const tail = r.out.trim().split("\n").slice(-25).join("\n");
    console.log("  ── 输出尾部 ──");
    console.log(
      tail
        .split("\n")
        .map((l) => "  " + l)
        .join("\n")
    );
  }
  results.push({ ...suite, ...r, ...counts, ok });
}

const suiteResults = results.filter((r) => r.kind === "suite");
const probeResults = results.filter((r) => r.kind === "probe");
const failed = results.filter((r) => !r.ok);
const totalChecks = suiteResults.reduce((n, r) => n + r.total, 0);
const passedChecks = suiteResults.reduce((n, r) => n + r.passed, 0);

console.log("\n=== 汇总 ===");
console.log(`套件：${suiteResults.filter((r) => r.ok).length}/${suiteResults.length} 通过，检查点 ${passedChecks}/${totalChecks}`);
if (probeResults.length) {
  console.log(`探针：${probeResults.filter((r) => r.ok).length}/${probeResults.length} 通过`);
}
if (failed.length) {
  console.log(`失败项：${failed.map((r) => r.name).join("、")}`);
  process.exitCode = 1;
} else {
  console.log("全部通过");
}

// 造过数据就提醒一句，别让残留越积越多
if (!only || only.includes("admin-flow") || only.includes("authz") || only.includes("core-flows")) {
  console.log("提示：本机若跑过 admin-flow / core-flows / authz，执行 e2e/cleanup-residue.sql 清残留账号。");
}
