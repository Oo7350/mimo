/**
 * 工作流用例：这条规则到底管不管用、看不懂的地方改了没有。
 *
 * 起因：实际使用反馈"工作流不知所云"。查下来是两件事——
 *   1. 设计器里已保存的规则只有一个名字 + 编辑/删除，不点「编辑」根本看不到允许什么；
 *   2. 看板拖拽被拦时只说"不允许"，不告诉你还能往哪去（/api/workflow/transitions 前端从没调过）。
 *
 * 这个用例就盯着这两点，顺带证明工作流不是装饰：越界的拖拽确实被拦、允许的拖拽确实能过。
 *
 * 跑法：node e2e/workflow-guard.mjs http://localhost:5173
 * 依赖：项目 id=1 上已配置 STORY 工作流（demo 库里是 scrum 模板：待办↔进行中↔已完成）。
 */
import { createRequire } from "node:module";

const require = createRequire(import.meta.url);
const requirePlaywright = () => {
  const mod = process.env.PLAYWRIGHT_MODULE || "playwright";
  return require(mod);
};

const BASE = process.argv[2] || "http://localhost:5173";
const API = process.env.MIMO_API || "http://localhost:8080/api";
const ADMIN = { username: "admin", password: "123456" };
const STAMP = Date.now().toString().slice(-6);
const TITLE = `工作流用例${STAMP}`;

const results = [];
function record(name, ok, detail) {
  results.push({ name, ok, detail });
  console.log(`${ok ? "PASS" : "FAIL"}  ${name}  — ${detail}`);
}

/**
 * 把失败压成一行（v2.22.11）。
 *
 * 为什么：Playwright 的异常是多行的（`locator.waitFor: Timeout 20000ms exceeded.` 换行
 * `  - waiting for locator('.board__column')…`），CI 的「失败原因写进注解」是逐行 `grep`，
 * 只拿到第一行——run #57 的注解里就只剩一句超时，看不出是哪个选择器等不到、页面停在哪。
 */
const oneLine = (e, max = 600) => String(e).replace(/\s+/g, " ").trim().slice(0, max);

/**
 * 失败现场：`/projects/1/board` 白屏（Vite 卡住、接口 500、前端报错）和"拖拽没落点"报的是同一句超时。
 * 把当时的 URL 与页面上的字一起打出来，下一次红才分得清是哪一类。
 */
async function ctxNote(page) {
  if (!page) return "（没有页面）";
  const url = page.url().replace(BASE, "") || "/";
  const text = await page
    .evaluate(() => document.body.innerText.replace(/\s+/g, " ").slice(0, 60))
    .catch(() => "(取不到页面文本)");
  const msgs = await page.locator(".el-message").allInnerTexts().catch(() => []);
  return `url=${url} 页面="${text}"${msgs.length ? ` 提示="${msgs.join(" | ").slice(0, 40)}"` : ""}`;
}

/**
 * 等看板渲染出来，超时了要说清"等的是谁"（v2.22.11，run #57）。
 *
 * 这四处以前都是裸的 `locator(".board__column").first().waitFor({ timeout: 20000 })`：
 * 超时后只知道"20 秒到了"，不知道是列没渲染、还是页面停在登录页、还是接口报了错。
 */
async function waitBoard(page, ms = 20000) {
  try {
    await page.locator(".board__column").first().waitFor({ state: "visible", timeout: ms });
  } catch (e) {
    // 证据放最前面：外面再截一次的时候，先丢的是描述而不是现场（v2.22.18，BUG-188）
    throw new Error(`看板列 ${ms}ms 内没出现 ｜ ${oneLine(e, 300)} ｜ ${await ctxNote(page)}`);
  }
}

/**
 * 给设计器拍一张"当前是什么状态"的快照（v2.22.17，run #76；v2.22.18 把它挪到消息最前面）。
 *
 * run #76 红在这里：`.workflow-designer__overview` 等 20 秒超时，注解里页面文案是**壳子**
 * （顶栏 + 项目名），看不出设计器是"还在转圈"还是"渲染成了空态"。
 *
 * v2.22.18（run #81 又红一次，同一个检查点）：这堆现场其实**一次都没打出来过**——
 * 它被塞在 `waitDesigner` 的错误消息中间，而外层 `record(..., oneLine(e))` 只取**前 160 字**，
 * 正好在它前面就截断了。所以现在：① 现场提到消息最前面；② `oneLine` 默认上限 160 → 600。
 */
async function designerDiag(page) {
  return await page
    .evaluate(() => ({
      设计器容器: !!document.querySelector(".workflow-designer"),
      加载遮罩: document.querySelectorAll(".el-loading-mask").length,
      空态: document.querySelectorAll(".el-empty").length,
      画布节点: document.querySelectorAll("[data-workflow-canvas] .workflow-designer__card").length,
      报错提示: document.querySelectorAll(".el-alert--error, .el-message--error").length,
    }))
    .catch(() => "取不到页面状态");
}

/**
 * 等设计器概览出来；第一次没出来就**重新载入再等一次**，但绝不悄悄放过去（v2.22.18，BUG-188）。
 *
 * 为什么给一次重载的机会：#76 与 #81 两次红在同一个检查点，而本机十几次全绿；
 * 同一路由在上一个检查点（「不点编辑就能看懂规则」）刚刚渲染成功过，所以不是首次编译慢。
 * 这更像"这一次请求/首帧没成"，重载一次能把这类抖动和"设计器真的起不来"分开——
 * 抓住的那次仍然会以 `⚠ WARN` 留在日志里（含现场），不会变成一条无声的绿。
 */
async function waitDesigner(page, ms = 20000) {
  try {
    await page.locator(".workflow-designer__overview").waitFor({ state: "visible", timeout: ms });
    return;
  } catch (e) {
    const firstNote = `现场=${JSON.stringify(await designerDiag(page))} ｜ 首次等 ${ms}ms 没出来：${oneLine(e, 300)}`;
    await page.reload({ waitUntil: "domcontentloaded" }).catch(() => {});
    try {
      await page.locator(".workflow-designer__overview").waitFor({ state: "visible", timeout: ms });
      console.log(
        `⚠ WARN  设计器第一次没出来，重新载入后才出来（${firstNote} ｜ ${await ctxNote(page)}）`
      );
      return;
    } catch (e2) {
      throw new Error(
        `现场=${JSON.stringify(await designerDiag(page))} ｜ 重载后仍没出来：${oneLine(e2, 300)} ｜ ${firstNote}`
      );
    }
  }
}

async function api(method, path, body, token) {
  const res = await fetch(`${API}${path}`, {
    method,
    headers: {
      "Content-Type": "application/json",
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
    },
    body: body ? JSON.stringify(body) : undefined,
  });
  const json = await res.json().catch(() => null);
  return json;
}

async function login(creds) {
  const json = await api("POST", "/auth/login", creds);
  if (!json?.data?.token) throw new Error("登录失败: " + JSON.stringify(json).slice(0, 160));
  return json.data.token;
}

async function newPage(browser, creds = ADMIN) {
  const context = await browser.newContext({ viewport: { width: 1440, height: 900 } });
  // 关掉新手引导：真 key 是 localStorage.mimo_tour_state，遮罩会吃掉所有点击
  await context.addInitScript(() => {
    try {
      const done = { status: "done", v: 2, at: new Date().toISOString() };
      localStorage.setItem(
        "mimo_tour_state",
        JSON.stringify(Object.fromEntries(['welcome', 'board', 'collab'].map(k => [k, { status: 'done', v: 2, at: '2020-01-01T00:00:00.000Z' }])))
      );
    } catch {
      /* 忽略 */
    }
  });
  const page = await context.newPage();
  page.setDefaultTimeout(20000);
  // 连跑十几套时，Vite 重新编译首屏偶发超过 20 秒（后端刚重启时更明显）。
  // 这是环境抖动不是产品问题：重试一次，别让整套用例 0 条检查点就红掉。
  let lastError = null;
  for (let attempt = 0; attempt < 2; attempt++) {
    try {
      await page.goto(`${BASE}/login`, { waitUntil: "domcontentloaded", timeout: 45000 });
      lastError = null;
      break;
    } catch (e) {
      lastError = e;
      await page.waitForTimeout(1500);
    }
  }
  if (lastError) throw lastError;
  await page.getByPlaceholder("请输入用户名").fill(creds.username);
  await page.getByPlaceholder("请输入密码").fill(creds.password);
  await page.getByRole("button", { name: /登\s*录/ }).click();
  await page.waitForURL((u) => !u.pathname.startsWith("/login"), { timeout: 20000 });
  return { context, page };
}

/** vuedraggable(SortableJS) 只认鼠标事件序列，locator.dragTo 不触发 */
async function dragCard(page, title, targetColumn) {
  const card = page.locator(`.issue-card-wrapper:has-text("${title}")`).first();
  await card.waitFor({ state: "visible", timeout: 15000 });
  // 卡片可能排在列的下方、滚出可视区（列里有 6 张卡就够）：鼠标点视口外的坐标
  // 等于什么都没点，于是"没有提示也没有移动"——红得查不出原因（BUG-194）。
  await card.scrollIntoViewIfNeeded();
  const box = await card.boundingBox();
  const tbox = await targetColumn.boundingBox();
  if (!box || !tbox) throw new Error("拿不到卡片/列的位置");
  // 真的按一下"光标下面是什么"：不是这张卡就立刻停，别装作拖过了
  const hit = await page.evaluate(
    ([x, y]) => {
      const el = document.elementFromPoint(x, y);
      if (!el) return "视口外";
      return el.closest(".issue-card-wrapper") ? "card" : String(el.className || el.tagName);
    },
    [Math.round(box.x + box.width / 2), Math.round(box.y + 14)]
  );
  if (hit !== "card") throw new Error(`卡片起点不可点（命中 ${hit}）——被遮挡或不在可视区，拖拽根本没发生`);
  await page.mouse.move(box.x + box.width / 2, box.y + 14);
  await page.mouse.down();
  await page.waitForTimeout(150);
  await page.mouse.move(box.x + box.width / 2 + 12, box.y + 30, { steps: 8 });
  await page.waitForTimeout(150);
  await page.mouse.move(tbox.x + tbox.width / 2, tbox.y + tbox.height / 2, { steps: 20 });
  await page.waitForTimeout(250);
  await page.mouse.up();
  await page.waitForTimeout(2200);
}

/**
 * 拖一次，然后**等提示条真的出现**（最多 5 秒）。
 * 固定 `waitForTimeout(2200)` 在共享 runner 上不够稳：v2.22.4 的 CI 就红过一次
 * 「6/7 通过」，而本地连跑 5 次都是 8/8——典型的"拖拽后消息还没渲染就去读"
 * （BUG-137）。这里不等死时间，改成等条件；超时了返回 false，由调用方决定要不要再拖一次。
 */
async function dragAndWaitForTip(page, title, targetColumn) {
  await dragCard(page, title, targetColumn);
  const tip = page.locator(".el-message").first();
  const appeared = await tip.waitFor({ state: "visible", timeout: 5000 }).then(() => true).catch(() => false);
  return appeared;
}

async function main() {
  const token = await login(ADMIN);

  // 造一张自己的 STORY 卡（放在「待办」列），不碰 demo 数据
  const created = await api(
    "POST",
    "/issues",
    { projectId: 1, type: "STORY", title: TITLE, status: "TODO", columnId: 1, priority: "MEDIUM" },
    token
  );
  if (created?.code !== 200) throw new Error("建卡失败: " + JSON.stringify(created).slice(0, 200));
  const issueId = created.data.id;
  console.log(`准备：在项目 1 建了一张 STORY 卡「${TITLE}」(id=${issueId})\n`);

  const { chromium } = requirePlaywright();
  const browser = await chromium.launch({ headless: true });

  try {
    // ---------- 1. 设计器不点「编辑」就能看懂规则 ----------
    {
      const { context, page } = await newPage(browser);
      try {
        await page.goto(`${BASE}/projects/1/workflow`, { waitUntil: "domcontentloaded" });
        await waitDesigner(page);
        const rows = await page.locator(".workflow-designer__rules .el-table__body tr").count();
        const headers = await page.locator(".workflow-designer__rules th").allInnerTexts();
        const hint = await page.locator(".page-hint").first().innerText();
        record(
          "不点「编辑」就能看到这套工作流允许的移动",
          rows >= 1 && headers.join(" ").includes("谁可以"),
          `规则 ${rows} 条，表头=「${headers.map((h) => h.trim()).filter(Boolean).join("/")}」，说明=${hint.slice(0, 28)}…`
        );
      } catch (e) {
        record("设计器只读概览", false, `${oneLine(e)} ｜ ${await ctxNote(page)}`);
      } finally {
        await context.close();
      }
    }

    // ---------- 2. 越界拖拽被拦住，并且告诉用户还能去哪 ----------
    {
      const { context, page } = await newPage(browser);
      try {
        await page.goto(`${BASE}/projects/1/board`, { waitUntil: "domcontentloaded" });
        await waitBoard(page);
        await page.waitForTimeout(1000);
        // scrum 模板只允许相邻移动：待办 → 已完成 必须被拦。
        // 拖拽是鼠标事件序列，慢机上可能没落到目标列（提示条不出现）——那样就**再拖一次**，
        // 并在 detail 里说明"重试过"，别让一次抖动冒充"功能坏了"。
        let retried = false;
        let appeared = await dragAndWaitForTip(page, TITLE, page.locator(".board__column-body").nth(2));
        if (!appeared) {
          retried = true;
          await page.waitForTimeout(500);
          appeared = await dragAndWaitForTip(page, TITLE, page.locator(".board__column-body").nth(2));
        }
        const msgs = await page.locator(".el-message").allInnerTexts();
        const text = msgs.join(" | ");
        const blocked = /工作流不允许/.test(text);
        const whereHint = /当前可以从这里去/.test(text);
        const after = await api("GET", `/issues/${issueId}`, null, token);
        record(
          "越界的拖拽确实被工作流拦下（卡片留在原列）",
          blocked && after?.data?.columnId === 1,
          `提示=「${text.slice(0, 70)}」, columnId=${after?.data?.columnId}${retried ? "（拖了两次，第一次没出现提示）" : ""}`
        );
        record(
          "被拦时界面告诉用户「还能去哪」，而不是只说不允许",
          whereHint,
          whereHint ? "提示里带了允许的目标列" : `提示里没有可去方向：${text.slice(0, 60)}`
        );
      } catch (e) {
        record("越界拖拽被拦", false, `${oneLine(e)} ｜ ${await ctxNote(page)}`);
      } finally {
        await context.close();
      }
    }

    // ---------- 3. 允许的移动照常能过（证明规则不是只会添堵） ----------
    {
      const { context, page } = await newPage(browser);
      try {
        await page.goto(`${BASE}/projects/1/board`, { waitUntil: "domcontentloaded" });
        await waitBoard(page);
        await page.waitForTimeout(1000);
        // 允许的移动：拖完先看库里 columnId 变了没有，没变就再拖一次（和上面越界拖同理，
        // 慢机上鼠标序列可能没落到目标列）。detail 里写明是否重试过。
        let retried = false;
        await dragCard(page, TITLE, page.locator(".board__column-body").nth(1));
        let after = await api("GET", `/issues/${issueId}`, null, token);
        if (after?.data?.columnId !== 2) {
          retried = true;
          await page.waitForTimeout(500);
          await dragCard(page, TITLE, page.locator(".board__column-body").nth(1));
          after = await api("GET", `/issues/${issueId}`, null, token);
        }
        record(
          "规则允许的移动照常成功（待办 → 进行中）",
          after?.data?.columnId === 2 && after?.data?.status === "IN_PROGRESS",
          `columnId=${after?.data?.columnId}, status=${after?.data?.status}${retried ? "（拖了两次，第一次没动）" : ""}`
        );
      } catch (e) {
        record("允许的移动", false, `${oneLine(e)} ｜ ${await ctxNote(page)}`);
      } finally {
        await context.close();
      }
    }
    // ---------- 4. 节点责任人：这一步归谁管，别人推不动（v2.19.6） ----------
    {
      const TITLE2 = `${TITLE}责任`;
      const created2 = await api(
        "POST",
        "/issues",
        { projectId: 1, type: "STORY", title: TITLE2, status: "TODO", columnId: 1, priority: "MEDIUM" },
        token
      );
      const issueId2 = created2?.data?.id;
      const wfBefore = await api("GET", "/workflow/project/1/type/STORY", null, token);
      const originalConfig = wfBefore?.data?.config;
      const adminId = (await api("GET", "/user/profile", null, token))?.data?.id;

      try {
        if (!issueId2) throw new Error("第二张卡创建失败: " + JSON.stringify(created2).slice(0, 160));

        // 需要一个「团队里有、但没有任何管理权限」的账号来验证拦截。
        // 坑：开发库里 zhangsan / lisi 在 team_members 里都是 ROLE_ADMIN，
        // 而"管理员永远能推进"是设计内的逃生口，用他们根本测不出拦截。
        const outsider = `e2e-wfowner${STAMP}`;
        // 这三步是后面所有断言的前提，**每步都要看返回码**（v2.22.12，BUG-170）。
        // 以前它们都是裸 `await api(...)`：邀请要是悄悄失败，症状会跑到 20 秒后变成
        // 「看板列没出现」——2026-12-03 的全量跑就红在这里，注解里只有 URL 和页面文字，
        // 看不出真正的错因（后端日志里那两条 403「无权访问该项目」才是）。
        const reg = await api("POST", "/auth/register", {
          username: outsider,
          password: "123456",
          email: `${outsider}@example.com`,
        });
        if (reg?.code !== 200) {
          throw new Error(`注册待验证账号失败：${JSON.stringify(reg).slice(0, 160)}`);
        }
        const found = await api("GET", `/user/search?keyword=${encodeURIComponent(outsider)}`, null, token);
        const outsiderId = (found?.data || []).find((u) => u.username === outsider)?.id;
        if (!outsiderId) {
          throw new Error(`刚注册的账号在搜索里找不到：${JSON.stringify(found).slice(0, 160)}`);
        }
        const invite = await api(
          "POST",
          "/teams/invite",
          { teamId: 1, userId: outsiderId, role: "ROLE_MEMBER" },
          token
        );
        if (invite?.code !== 200) {
          // 到这一步失败，后面必然表现为"看板空白"——直接把真正的原因说出来
          throw new Error(`把账号加进团队失败（后面会表现为看板空白）：${JSON.stringify(invite).slice(0, 160)}`);
        }

        // 把「待办」这一节点的责任人设成 admin
        const cfg = JSON.parse(JSON.stringify(originalConfig));
        cfg.nodes.forEach((n) => {
          if (n.columnId === 1) n.ownerUserId = adminId;
        });
        const saved = await api(
          "POST",
          "/workflow",
          { projectId: 1, issueType: "STORY", name: wfBefore.data.name, config: cfg },
          token
        );
        if (saved?.code !== 200) throw new Error("保存带责任人的工作流失败: " + JSON.stringify(saved).slice(0, 160));

        // 4a. 非责任人（纯成员）拖不动这一步
        {
          const { context, page } = await newPage(browser, { username: outsider, password: "123456" });
          try {
            await page.goto(`${BASE}/projects/1/board`, { waitUntil: "domcontentloaded" });
            await waitBoard(page);
            await page.waitForTimeout(1000);
            await dragCard(page, TITLE2, page.locator(".board__column-body").nth(1));
            const text = (await page.locator(".el-message").allInnerTexts()).join(" | ");
            const after = await api("GET", `/issues/${issueId2}`, null, token);
            record(
              "节点指定了责任人之后，纯成员推不动这一步（卡片留在原列）",
              /负责/.test(text) && after?.data?.columnId === 1,
              `提示=「${text.slice(0, 70)}」, columnId=${after?.data?.columnId}` +
                (outsiderId ? "" : "（临时账号未建成功）")
            );
            record(
              "被责任人挡住时，提示里点了名（说出这一步归谁）",
              /这一步由「admin」负责/.test(text),
              /这一步由「admin」负责/.test(text) ? "提示里带了责任人名字" : `没点名：${text.slice(0, 60)}`
            );
          } catch (e) {
            record("责任人拦住非责任人", false, `${oneLine(e)} ｜ ${await ctxNote(page)}`);
          } finally {
            await context.close();
          }
        }

        // 4b. 责任人本人（这里用 admin 兜底验证管理员的放行口）能推
        {
          const { context, page } = await newPage(browser);
          try {
            await page.goto(`${BASE}/projects/1/board`, { waitUntil: "domcontentloaded" });
            await waitBoard(page);
            await page.waitForTimeout(1000);
            await dragCard(page, TITLE2, page.locator(".board__column-body").nth(1));
            const after = await api("GET", `/issues/${issueId2}`, null, token);
            record(
              "责任人（或项目管理员）照常能推进到下一步",
              after?.data?.columnId === 2,
              `columnId=${after?.data?.columnId}`
            );
          } catch (e) {
            record("责任人能推进", false, `${oneLine(e)} ｜ ${await ctxNote(page)}`);
          } finally {
            await context.close();
          }
        }
        // 4c. 设计器里能给每个节点指定责任人（配了才有上面那套拦截）
        {
          const { context, page } = await newPage(browser);
          try {
            await page.goto(`${BASE}/projects/1/workflow`, { waitUntil: "domcontentloaded" });
            await waitDesigner(page);
            await page.locator(".workflow-designer__alert button", { hasText: "编辑" }).first().click();
            await page.locator("[data-workflow-canvas]").waitFor({ state: "visible", timeout: 10000 });
            // Element Plus 2.x 的单选 placeholder 渲染成 span.el-select__placeholder，不是 input 属性
            const ownerSelects = await page
              .locator("[data-workflow-canvas] .workflow-designer__card .el-select")
              .count();
            const placeholders = await page
              .locator("[data-workflow-canvas] .workflow-designer__card .el-select__placeholder")
              .allInnerTexts();
            const nodeCount = await page
              .locator("[data-workflow-canvas] .workflow-designer__card")
              .count();
            record(
              "设计器里每个节点都能指定责任人",
              nodeCount > 0 && ownerSelects === nodeCount && placeholders.some((p) => p.includes("责任人")),
              `节点 ${nodeCount} 个，责任人下拉 ${ownerSelects} 个，占位文案=「${placeholders.join("/").slice(0, 40)}」`
            );
          } catch (e) {
            record("设计器责任人下拉", false, `${oneLine(e)} ｜ ${await ctxNote(page)}`);
          } finally {
            await context.close();
          }
        }

      } finally {
        // 把工作流改回去，别把 demo 项目的规则留成"只有 admin 能推进"
        if (originalConfig) {
          await api(
            "POST",
            "/workflow",
            { projectId: 1, issueType: "STORY", name: wfBefore.data.name, config: originalConfig },
            token
          );
        }
        if (issueId2) await api("DELETE", `/issues/${issueId2}`, null, token);
      }    }

    // ---------- 5. 多终态 + 新前提条件（v2.22.13） ----------
    {
      // 5a/5b：终态不再是"列名里有没有完成"，而是列上的一格数据
      let flippedColumnId = null;
      let issueId3 = null;
      const tempTitle = `${TITLE}上线`;
      try {
        const board1 = await api("GET", "/board/1", null, token);
        const columns1 = board1?.data?.columns || [];
        // 挑一个"名字里没有完成、当前也不是终态"的列（demo 里是「进行中」），临时标成终态——
        // 这才是多终态真正要证明的事：任意一列都能成为完成列，不靠列名。
        const target =
          columns1.find((c) => c.isTerminal !== true && /进行中/.test(c.name)) ||
          columns1.find((c) => c.isTerminal !== true);
        if (!target) throw new Error("没有可用于翻转终态标记的列");

        await api("PUT", "/board/column", { id: target.id, isTerminal: true }, token);
        flippedColumnId = target.id;

        const board1b = await api("GET", "/board/1", null, token);
        const tempCol = (board1b?.data?.columns || []).find((c) => c.id === target.id);
        record(
          "看板列能自己标成终态（不看列名）",
          tempCol?.isTerminal === true,
          `列「${tempCol?.name}」isTerminal=${tempCol?.isTerminal}（名字里没有「完成」二字）`
        );

        const created3 = await api(
          "POST",
          "/issues",
          { projectId: 1, type: "STORY", title: tempTitle, status: "TODO", columnId: 1, priority: "MEDIUM" },
          token
        );
        issueId3 = created3?.data?.id;
        if (!issueId3) throw new Error("第三张卡创建失败: " + JSON.stringify(created3).slice(0, 160));

        const moved = await api(
          "PUT",
          "/board/issue/move",
          { issueId: issueId3, targetColumnId: target.id, sortOrder: 0 },
          token
        );
        const after3 = await api("GET", `/issues/${issueId3}`, null, token);
        record(
          "拖进被标成终态的列就算完成（列名里没有「完成」）",
          moved?.code === 200 && after3?.data?.status === "DONE",
          `moveCode=${moved?.code} status=${after3?.data?.status} 列=「${after3?.data?.columnName}」`
        );

        const doneCol = columns1.find((c) => c.isTerminal === true && c.id !== target.id);
        if (!doneCol) throw new Error("项目里没有已存在的终态列，无法验证改名");
        const originalName = doneCol.name;
        await api("PUT", "/board/column", { id: doneCol.id, name: `${originalName}改名${STAMP}` }, token);
        const board2 = await api("GET", "/board/1", null, token);
        const renamed = (board2?.data?.columns || []).find((c) => c.id === doneCol.id);
        record(
          "列改名不会悄悄改掉「是不是完成列」",
          renamed?.isTerminal === true,
          `「${originalName}」改名后 isTerminal=${renamed?.isTerminal}（以前靠名字判，改完就不算完成了）`
        );
        await api("PUT", "/board/column", { id: doneCol.id, name: originalName }, token);
      } catch (e) {
        record("多终态（列自己标终态 / 改名不改口径）", false, `${oneLine(e)}`);
      } finally {
        if (issueId3) await api("DELETE", `/issues/${issueId3}`, null, token);
        // 把临时翻转的标记改回去，别把 demo 项目留成"进行中也算完成"
        if (flippedColumnId) await api("PUT", "/board/column", { id: flippedColumnId, isTerminal: false }, token);
      }

      // 5c：新前提条件「至少有一条评论」——没评论推不动，写一条就能推
      let issueId4 = null;
      try {
        const wf5 = await api("GET", "/workflow/project/1/type/STORY", null, token);
        const pristine = wf5?.data?.config;
        if (!pristine) throw new Error("取不到项目 1 的 STORY 工作流");
        const cfg5 = JSON.parse(JSON.stringify(pristine));
        let patched = false;
        cfg5.transitions.forEach((t) => {
          if (t.fromColumnId === 1 && t.toColumnId === 2) {
            t.prerequisites = ["HAS_COMMENT"];
            patched = true;
          }
        });
        if (!patched) throw new Error("工作流里没有「待办 → 进行中」这条规则");

        const saved = await api(
          "POST",
          "/workflow",
          { projectId: 1, issueType: "STORY", name: wf5.data.name, config: cfg5 },
          token
        );
        if (saved?.code !== 200) throw new Error("保存带前提条件的工作流失败: " + JSON.stringify(saved).slice(0, 160));

        const created4 = await api(
          "POST",
          "/issues",
          { projectId: 1, type: "STORY", title: `${TITLE}评论门`, status: "TODO", columnId: 1, priority: "MEDIUM" },
          token
        );
        issueId4 = created4?.data?.id;
        if (!issueId4) throw new Error("第四张卡创建失败: " + JSON.stringify(created4).slice(0, 160));

        const blocked = await api(
          "PUT",
          "/board/issue/move",
          { issueId: issueId4, targetColumnId: 2, sortOrder: 0 },
          token
        );
        record(
          "要求「至少有一条评论」时，没评论的卡片推不动",
          blocked?.code !== 200 && /评论/.test(blocked?.message || ""),
          `code=${blocked?.code} 提示=「${blocked?.message}」`
        );

        await api(
          "POST",
          "/comments",
          { issueId: issueId4, content: `前提条件用例留言 ${STAMP}` },
          token
        );
        const passed = await api(
          "PUT",
          "/board/issue/move",
          { issueId: issueId4, targetColumnId: 2, sortOrder: 0 },
          token
        );
        record(
          "写下一条评论之后就能推过去",
          passed?.code === 200,
          `code=${passed?.code}${passed?.message ? ` 提示=「${passed.message}」` : ""}`
        );
      } catch (e) {
        record("前提条件「至少有一条评论」", false, `${oneLine(e)}`);
      } finally {
        if (issueId4) await api("DELETE", `/issues/${issueId4}`, null, token);
        try {
          const wf6 = await api("GET", "/workflow/project/1/type/STORY", null, token);
          if (wf6?.data?.config) {
            const restore = JSON.parse(JSON.stringify(wf6.data.config));
            restore.transitions.forEach((t) => {
              if (t.fromColumnId === 1 && t.toColumnId === 2) delete t.prerequisites;
            });
            await api(
              "POST",
              "/workflow",
              { projectId: 1, issueType: "STORY", name: wf6.data.name, config: restore },
              token
            );
          }
        } catch {
          console.warn("⚠ 工作流前提条件恢复失败（下次跑用例会覆盖）");
        }
      }
    }

    // ---------- 6. 前提条件又多了两条：已到截止日期 / 至少一个附件（v2.22.18） ----------
    {
      const wfRoot = await api("GET", "/workflow/project/1/type/STORY", null, token);
      const pristine6 = wfRoot?.data?.config;
      const wfName6 = wfRoot?.data?.name;
      if (!pristine6) throw new Error("取不到项目 1 的 STORY 工作流");

      const setPrereq6 = async (list) => {
        const cfg = JSON.parse(JSON.stringify(pristine6));
        let patched = false;
        cfg.transitions.forEach((t) => {
          if (t.fromColumnId === 1 && t.toColumnId === 2) {
            t.prerequisites = list;
            patched = true;
          }
        });
        if (!patched) throw new Error("工作流里没有「待办 → 进行中」这条规则");
        return api("POST", "/workflow", { projectId: 1, issueType: "STORY", name: wfName6, config: cfg }, token);
      };
      const restore6 = async () => {
        try {
          const now = await api("GET", "/workflow/project/1/type/STORY", null, token);
          const cfg = JSON.parse(JSON.stringify(now?.data?.config || pristine6));
          cfg.transitions.forEach((t) => {
            if (t.fromColumnId === 1 && t.toColumnId === 2) delete t.prerequisites;
          });
          await api(
            "POST",
            "/workflow",
            { projectId: 1, issueType: "STORY", name: now?.data?.name || wfName6, config: cfg },
            token
          );
        } catch {
          console.warn("⚠ v2.22.18 前提条件恢复失败（下次跑用例会覆盖）");
        }
      };
      const card6 = async (suffix) => {
        const r = await api(
          "POST",
          "/issues",
          { projectId: 1, type: "STORY", title: `${TITLE}${suffix}`, status: "TODO", columnId: 1, priority: "MEDIUM" },
          token
        );
        if (!r?.data?.id) throw new Error(`建卡失败(${suffix}): ` + JSON.stringify(r).slice(0, 160));
        return r.data.id;
      };
      const move6 = (id) =>
        api("PUT", "/board/issue/move", { issueId: id, targetColumnId: 2, sortOrder: 0 }, token);
      const day = (offset) => new Date(Date.now() + offset * 86400000).toISOString().slice(0, 10);

      let issueA = null;
      let issueB = null;
      let issueC = null;
      try {
        // 6a 不认识的前提条件保存时就拒（以前 200 存下来、判定静默跳过 → 界面挂了锁图标却什么都没拦，BUG-186）
        const bogus = await setPrereq6(["NOT_A_REAL_ONE"]);
        record(
          "配一个不认识的前提条件，保存就被拒（不再「配了不生效」）",
          bogus?.code === 400 && /不认识/.test(bogus?.message || ""),
          `code=${bogus?.code} 提示=「${(bogus?.message || "").slice(0, 100)}」`
        );

        // 6b 已到截止日期：没设日期 → 拦；日期在未来 → 拦；已经过了 → 放行
        const savedDue = await setPrereq6(["DUE_DATE_REACHED"]);
        if (savedDue?.code !== 200) {
          throw new Error("保存「已到截止日期」前提失败: " + JSON.stringify(savedDue).slice(0, 160));
        }
        issueA = await card6("逾期门");
        const noDate = await move6(issueA);
        record(
          "要求「已到截止日期」而卡片没设日期：推不动，并说清要先设日期",
          noDate?.code !== 200 && /设截止日期/.test(noDate?.message || ""),
          `code=${noDate?.code} 提示=「${(noDate?.message || "").slice(0, 80)}」`
        );

        await api("PUT", "/issues", { id: issueA, dueDate: day(3) }, token);
        const future = await move6(issueA);
        record(
          "截止日期还没到：推不动，提示里带着那个日期",
          future?.code !== 200 && /还没到截止日期/.test(future?.message || ""),
          `code=${future?.code} 提示=「${(future?.message || "").slice(0, 80)}」`
        );

        await api("PUT", "/issues", { id: issueA, dueDate: day(-1) }, token);
        const past = await move6(issueA);
        record(
          "截止日期已经过了：能推过去",
          past?.code === 200,
          `code=${past?.code}${past?.message ? ` 提示=「${past.message}」` : ""}`
        );

        // 6c 至少一个附件：没附件 → 拦；传一个 → 放行
        const savedAtt = await setPrereq6(["HAS_ATTACHMENT"]);
        if (savedAtt?.code !== 200) {
          throw new Error("保存「至少一个附件」前提失败: " + JSON.stringify(savedAtt).slice(0, 160));
        }
        issueB = await card6("附件门");
        const noAtt = await move6(issueB);
        record(
          "要求「至少有一个附件」而卡片没有附件：推不动",
          noAtt?.code !== 200 && /附件/.test(noAtt?.message || ""),
          `code=${noAtt?.code} 提示=「${(noAtt?.message || "").slice(0, 80)}」`
        );

        const form = new FormData();
        form.append("file", new Blob([`e2e 附件 ${STAMP}`], { type: "text/plain" }), `e2e-${STAMP}.txt`);
        const upRes = await fetch(`${API}/attachments/upload?issueId=${issueB}`, {
          method: "POST",
          headers: { Authorization: `Bearer ${token}` },
          body: form,
        });
        const upJson = await upRes.json().catch(() => null);
        const withAtt = await move6(issueB);
        record(
          "传上附件之后就能推过去",
          upJson?.code === 200 && withAtt?.code === 200,
          `上传code=${upJson?.code} 移动code=${withAtt?.code}${withAtt?.message ? ` 提示=「${withAtt.message}」` : ""}`
        );

        // 6d 看板上先看见「这一步缺什么」（v2.22.19）
        // 以前只有"拖过去被拦下"的那一次才知道自己缺什么：规则写在设计器里、理由藏在失败的 toast 里。
        // 现在卡片上有个路牌，点开就是「能推到哪 / 推不到哪、缺什么」。
        {
          const created = await api(
            "POST",
            "/issues",
            { projectId: 1, type: "STORY", title: `${TITLE}预览门`, status: "TODO", columnId: 1, priority: "MEDIUM" },
            token
          );
          issueC = created?.data?.id;
          const { context, page } = await newPage(browser);
          try {
            await page.goto(`${BASE}/projects/1/board`, { waitUntil: "domcontentloaded" });
            await waitBoard(page);
            await page.waitForTimeout(800);

            const openRoute = async (title) => {
              const card = page.locator(".issue-card-wrapper", { hasText: title }).first();
              await card.scrollIntoViewIfNeeded();
              await card.hover();
              const btn = card.locator('[data-test="card-route"]');
              await btn.waitFor({ state: "visible", timeout: 5000 });
              await btn.click();
              const panel = page.locator('[data-test="card-route-panel"]:visible').first();
              await panel.waitFor({ state: "visible", timeout: 5000 });
              // 面板第一帧是「正在算…」：等某一行结论出来再读，否则读到的是空状态
              await panel
                .locator("[data-allowed]")
                .first()
                .waitFor({ state: "visible", timeout: 8000 })
                .catch(() => {});
              const text = (await panel.innerText()).replace(/\s+/g, " ").trim();
              await btn.click();
              await panel.waitFor({ state: "hidden", timeout: 5000 });
              return text;
            };

            // 6d-1 推不过去的那一面：新卡没有附件，规则要求「至少一个附件」
            const blockedText = await openRoute(`${TITLE}预览门`);
            record(
              "看板卡片上能先看见「这一步缺什么」（不用先拖一次被拦）",
              /推不到「进行中」/.test(blockedText) && /附件/.test(blockedText),
              `面板=「${blockedText.slice(0, 160)}」`
            );

            // 6d-2 能过去的那一面：同一块面板里也要有「可以推到…」
            const allowedText = await openRoute(`${TITLE}附件门`);
            record(
              "同一块面板也写明「能推到哪」（带附件的卡可以继续往下走）",
              /可以推到「/.test(allowedText),
              `面板=「${allowedText.slice(0, 160)}」`
            );
            await page.keyboard.press("Escape");
          } catch (e) {
            record("看板卡片上先看见「这一步缺什么」", false, `${oneLine(e)} ｜ ${await ctxNote(page)}`);
          } finally {
            await context.close();
          }
        }
      } catch (e) {
        record("前提条件「已到截止日期 / 至少一个附件」", false, `${oneLine(e)}`);
      } finally {
        // 删卡会连带删掉它的附件行（IssueService.deleteIssue），不用额外清
        if (issueA) await api("DELETE", `/issues/${issueA}`, null, token);
        if (issueB) await api("DELETE", `/issues/${issueB}`, null, token);
        if (issueC) await api("DELETE", `/issues/${issueC}`, null, token);
        await restore6();
      }
    }
  } finally {
    const del = await api("DELETE", `/issues/${issueId}`, null, token);
    if (del?.code !== 200) console.warn(`⚠ 清理未成功 issue=${issueId}`);
    await browser.close();
  }

  const failed = results.filter((r) => !r.ok);
  console.log(`\n=== ${results.length - failed.length}/${results.length} 通过 ===`);
  if (failed.length) {
    console.log("失败项：\n" + failed.map((f) => ` - ${f.name}: ${f.detail}`).join("\n"));
    process.exitCode = 1;
  }
}

main().catch((e) => {
  console.error("用例执行异常:", e);
  process.exitCode = 1;
});
