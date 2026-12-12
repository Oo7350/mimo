/**
 * 看板列设置用例（v2.22.16）：列名、终态、新建列、删列，现在都在看板上改。
 *
 * 要证的几件事（都是"界面上说的"和"库里存的"一致）：
 *   1. 每个任务列都有「列设置」入口，不是只有一个；还有一个「+ 新建列」；
 *   2. 打开弹窗时，列名与终态开关**照抄库里**（不是猜的）；
 *   3. 改列名**不会**改变终态语义 —— v2.22.13 之前终态是按列名猜的，
 *      把「已完成」改名成「已发布」就会让整列不再算完成（BUG-171）；
 *   4. 保存后刷新页面仍在（落库，不是只改了内存）；
 *   5. 关掉终态 → 列头的「终态」小标消失，库里 is_terminal=0；普通列也能被设成终态；
 *   6. 空列名被拦下，库里不动；
 *   7. 有卡的列**删不掉**（按钮点不动），空列建了能删（库里跟着少一行）。
 *
 * 收尾：不管中途哪条红，都按用例开始时的值把列名与终态改回去，并删掉本用例建的列
 * （这个套件动的是**演示项目 1 的真实列**，别的套件依赖「待办 / 进行中 / 已完成」）。
 *
 * 跑法：node e2e/board-column-settings.mjs http://localhost:5173
 */
import { createRequire } from "node:module";

const require = createRequire(import.meta.url);
const { chromium } = require(process.env.PLAYWRIGHT_MODULE || "playwright");

const BASE = process.argv[2] || "http://localhost:5173";
const API = process.env.MIMO_API || "http://localhost:8080/api";
const ACCOUNT = { username: "admin", password: "123456" };
const STAMP = Date.now().toString().slice(-6);
const PROJECT_ID = 1;

const passed = [];
const failed = [];
function check(name, ok, detail = "") {
  (ok ? passed : failed).push(name);
  console.log(`${ok ? "PASS" : "FAIL"}  ${name}${detail ? " — " + detail : ""}`);
}

// ---- 接口侧（"以库为准"：界面说的必须和这里一致）----
async function api(method, path, body, token) {
  const res = await fetch(`${API}${path}`, {
    method,
    headers: {
      "Content-Type": "application/json",
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
    },
    body: body ? JSON.stringify(body) : undefined,
  });
  return res.json().catch(() => null);
}

async function loginToken() {
  const json = await api("POST", "/auth/login", ACCOUNT);
  if (!json?.data?.token) throw new Error("登录失败: " + JSON.stringify(json).slice(0, 160));
  return json.data.token;
}

async function boardColumns(token) {
  const json = await api("GET", `/board/${PROJECT_ID}`, null, token);
  return (json?.data?.columns || []).map((c) => ({
    id: c.id,
    name: c.name,
    isTerminal: !!c.isTerminal,
    count: (c.issues || []).length,
    // v2.22.28（BUG-203）：这一列没接入哪些工作项类型的工作流，空 = 正常
    notInWorkflows: c.notInWorkflows || [],
  }));
}

async function taskWorkflow(token) {
  const json = await api("GET", `/workflow/project/${PROJECT_ID}/type/TASK`, null, token);
  if (!json?.data?.config) throw new Error("拿不到 TASK 工作流: " + JSON.stringify(json).slice(0, 160));
  return json.data;
}

async function saveTaskWorkflow(token, wf, config) {
  const json = await api(
    "POST",
    "/workflow",
    { projectId: PROJECT_ID, issueType: "TASK", name: wf.name, config, isActive: true, isDefault: !!wf.isDefault },
    token,
  );
  if (json?.code !== 200) throw new Error("保存工作流失败: " + JSON.stringify(json).slice(0, 160));
  return json.data;
}

async function updateColumn(token, id, name, isTerminal) {
  const json = await api("PUT", "/board/column", { id, name, isTerminal }, token);
  if (json?.code !== 200) throw new Error("改列失败: " + JSON.stringify(json).slice(0, 160));
}

async function removeColumn(token, id) {
  const json = await api("DELETE", `/board/column/${id}`, null, token);
  return json?.code === 200;
}

// ---- 页面侧 ----
async function login(page) {
  await page.goto(`${BASE}/login`, { waitUntil: "domcontentloaded", timeout: 45000 });
  await page.getByPlaceholder("请输入用户名").fill(ACCOUNT.username);
  await page.getByPlaceholder("请输入密码").fill(ACCOUNT.password);
  await page.getByRole("button", { name: /登\s*录/ }).click();
  await page.waitForURL((u) => !u.pathname.startsWith("/login"), { timeout: 30000 });
}

async function openBoard(page) {
  await page.goto(`${BASE}/projects/${PROJECT_ID}/board`, { waitUntil: "domcontentloaded", timeout: 45000 });
  await page.waitForSelector(".board__column", { timeout: 25000 });
  await page.waitForFunction(
    () => !!document.querySelector(".board__column-name")?.textContent?.trim(),
    null,
    { timeout: 25000 },
  );
}

/** 第 idx 列（0 起）的名字与是否带「终态」小标 */
async function columnState(page, idx) {
  const col = page.locator(".board__column").nth(idx);
  const name = (await col.locator(".board__column-name").first().innerText()).trim();
  const terminal = (await col.locator(".board__column-terminal").count()) > 0;
  return { name, terminal };
}

function settingsDialog(page) {
  return page.locator(".column-settings-dialog").first();
}

async function openSettings(page, idx) {
  const col = page.locator(".board__column").nth(idx);
  await col.locator(".board__column-settings").first().click();
  const dialog = settingsDialog(page);
  await dialog.waitFor({ timeout: 15000 });
  return dialog;
}

async function dialogState(page) {
  const input = page.locator('input[data-test="column-name-input"]').first();
  const name = await input.inputValue();
  const switchEl = page.locator('[data-test="column-terminal-switch"]').first();
  const cls = (await switchEl.getAttribute("class")) || "";
  return { name, isTerminal: cls.includes("is-checked") };
}

async function setName(page, value) {
  const input = page.locator('input[data-test="column-name-input"]').first();
  await input.fill("");
  await input.fill(value);
}

async function toggleTerminal(page) {
  await page.locator('[data-test="column-terminal-switch"]').first().click();
  await page.waitForTimeout(150);
}

async function save(page) {
  await page.locator('[data-test="column-save"]').first().click();
  await page.waitForTimeout(900);
}

async function waitColumnName(page, idx, expected) {
  try {
    await page.waitForFunction(
      ({ i, want }) => {
        const col = document.querySelectorAll(".board__column")[i];
        const text = col?.querySelector(".board__column-name")?.textContent?.trim();
        return text === want;
      },
      { i: idx, want: expected },
      { timeout: 15000 },
    );
    return true;
  } catch {
    return false;
  }
}

async function closeDialogIfOpen(page) {
  const dlg = settingsDialog(page);
  if (await dlg.isVisible().catch(() => false)) {
    await page.keyboard.press("Escape");
    await page.waitForTimeout(300);
  }
}

async function main() {
  const token = await loginToken();
  const before = await boardColumns(token);
  if (before.length < 3) throw new Error(`项目 ${PROJECT_ID} 的看板列只有 ${before.length} 个，用例假定 3 个`);

  const terminalIdx = before.findIndex((c) => c.isTerminal);
  const normalIdx = before.findIndex((c) => !c.isTerminal);
  let busyIdx = before.findIndex((c) => c.count > 0);
  if (terminalIdx < 0) throw new Error("演示看板上没有终态列，用例没法验「改名不改语义」");
  if (normalIdx < 0) throw new Error("演示看板上没有普通列，用例没法验「普通列改终态」");
  // 「有卡的列删不掉」需要一个真的塞着卡的列。库里一张卡都没有时**自己造一张**（v2.22.29）：
  // 这条验的是"按钮点不动 + 库里不动"，跟卡是谁建的一点关系都没有。
  // 以前这里直接 throw，于是空库上整套 0 秒退出（CI #107 的「看板列设置 0s」）。
  let ownCardId = null;
  if (busyIdx < 0) {
    const host = before.find((c) => !c.isTerminal) || before[0];
    if (!host) throw new Error("看板一列都没有，没法验「有卡的列删不掉」");
    const created = await api(
      "POST",
      "/issues",
      {
        projectId: PROJECT_ID,
        type: "TASK",
        title: `列设置用例卡-${STAMP}`,
        status: "TODO",
        columnId: host.id,
        priority: "LOW",
      },
      token
    );
    ownCardId = created?.data?.id ?? null;
    if (!ownCardId) {
      throw new Error("想造一张卡来验「有卡的列删不掉」也没成：" + JSON.stringify(created).slice(0, 200));
    }
    console.log(`（库里没有带卡的列，自己造了一张：${ownCardId} → 列 ${host.name}）`);
    const again = await boardColumns(token);
    busyIdx = again.findIndex((c) => c.count > 0);
    if (busyIdx < 0) throw new Error("自己造的卡没出现在看板列上（数据没落库？）");
  }
  const terminalCol = before[terminalIdx];
  const normalCol = before[normalIdx];

  const browser = await chromium.launch();
  const context = await browser.newContext({ viewport: { width: 1500, height: 950 } });
  await context.addInitScript(() => {
    try {
      const done = { status: "done", v: 2, at: new Date().toISOString() };
      localStorage.setItem("mimo_tour_state", JSON.stringify(Object.fromEntries(['welcome', 'board', 'collab'].map(k => [k, { status: 'done', v: 2, at: '2020-01-01T00:00:00.000Z' }]))));
    } catch {
      /* 忽略 */
    }
  });
  const page = await context.newPage();
  page.setDefaultTimeout(25000);

  let restored = false;
  let createdColId = 0;
  // 第 13 步会动工作流：记下原样，收尾必须还原（否则后面所有套件都在一个残破流程上跑）
  let wfBackup = null;
  let wfRestored = false;
  // 工作流快照：后面第 13 步要删一个节点造出"没接入工作流"的状态，还原就靠这一份。
  // 必须在**任何改动之前**抓——晚抓会把中途拨过的终态/改过的名字一起存进快照，
  // 还原时又被写回列上（第一次就是这么把 待办 弄成终态的）。
  wfBackup = await taskWorkflow(token);
  try {
    await login(page);
    await openBoard(page);

    // 1. 每一列都有入口 + 有「新建列」
    const btnCount = await page.locator(".board__column-settings").count();
    check("每个任务列都有「列设置」入口", btnCount === before.length, `按钮 ${btnCount} 个 / 列 ${before.length} 个`);
    const addCount = await page.locator('[data-test="column-add"]').count();
    check("看板上有「新建列」入口", addCount === 1, `count=${addCount}`);

    // 2. 打开终态列：弹窗照抄库里的值
    const dialog = await openSettings(page, terminalIdx);
    const opened = await dialogState(page);
    check(
      "弹窗里的列名与终态开关照抄库里",
      opened.name === terminalCol.name && opened.isTerminal === true,
      `弹窗 name=${opened.name} / 终态=${opened.isTerminal}；库里 name=${terminalCol.name} / 终态=true`,
    );
    check(
      "弹窗写明「改名不会改变这个标记」",
      (await dialog.innerText()).includes("改名不会改变这个标记"),
      "弹窗文案",
    );

    // 3. 改名但保留终态（BUG-171 的界面回归：改名不该改口径）
    const renamed = `已发布${STAMP}`;
    await setName(page, renamed);
    await save(page);
    const afterRename = await columnState(page, terminalIdx);
    check("改列名后列头显示新名字", afterRename.name === renamed, `列头=${afterRename.name}`);
    check(
      "改名之后「终态」小标还在（改名不改变语义）",
      afterRename.terminal === true,
      `终态小标=${afterRename.terminal}`,
    );

    // 4. 刷新后仍在（真的落库了）
    await page.reload({ waitUntil: "domcontentloaded" });
    await page.waitForSelector(".board__column", { timeout: 25000 });
    const afterReload = await waitColumnName(page, terminalIdx, renamed);
    const reloaded = await columnState(page, terminalIdx);
    const dbAfterRename = (await boardColumns(token)).find((c) => c.id === terminalCol.id);
    check(
      "刷新页面后新名字与终态都还在",
      afterReload && reloaded.terminal === true,
      `刷新后=${reloaded.name} / 终态=${reloaded.terminal}`,
    );
    check(
      "库里也改了：名字变了、is_terminal 仍是 1",
      dbAfterRename?.name === renamed && dbAfterRename?.isTerminal === true,
      `库里 name=${dbAfterRename?.name} / 终态=${dbAfterRename?.isTerminal}`,
    );

    // 5. 空列名被拦下（库里不动）
    await openSettings(page, terminalIdx);
    await setName(page, "   ");
    await save(page);
    const stillThere = (await boardColumns(token)).find((c) => c.id === terminalCol.id);
    check("空列名保存被拦下，库里没有被写成空", stillThere?.name === renamed, `库里 name=${stillThere?.name}`);
    await closeDialogIfOpen(page);

    // 6. 有卡的列删不掉（按钮在、但点不动）
    const busyDialog = await openSettings(page, busyIdx);
    const deleteBtn = busyDialog.locator('[data-test="column-delete"]').first();
    const deleteVisible = await deleteBtn.count();
    const deleteDisabled = deleteVisible ? await deleteBtn.isDisabled() : false;
    check(
      "有卡的列：删除按钮在、但点不动",
      deleteVisible === 1 && deleteDisabled === true,
      `按钮=${deleteVisible} 禁用=${deleteDisabled}（这一列 ${before[busyIdx].count} 张卡）`,
    );
    await closeDialogIfOpen(page);

    // 7. 关掉终态 → 小标消失、库里 0
    await openSettings(page, terminalIdx);
    await toggleTerminal(page);
    await save(page);
    const afterOff = await columnState(page, terminalIdx);
    const dbAfterOff = (await boardColumns(token)).find((c) => c.id === terminalCol.id);
    check("取消终态后列头的「终态」小标消失", afterOff.terminal === false, `终态小标=${afterOff.terminal}`);
    check("取消终态后库里 is_terminal=0", dbAfterOff?.isTerminal === false, `库里终态=${dbAfterOff?.isTerminal}`);

    // 8. 普通列可以改成终态（反向也通）
    await openSettings(page, normalIdx);
    const normalOpened = await dialogState(page);
    await toggleTerminal(page);
    await save(page);
    const normalAfter = await columnState(page, normalIdx);
    const dbNormal = (await boardColumns(token)).find((c) => c.id === normalCol.id);
    check(
      "普通列能被设成终态列（库里也跟着变）",
      normalOpened.isTerminal === false && normalAfter.terminal === true && dbNormal?.isTerminal === true,
      `弹窗初值=${normalOpened.isTerminal} / 列头=${normalAfter.terminal} / 库里=${dbNormal?.isTerminal}`,
    );

    // 9. 新建列（勾成终态）→ 落库 + 出现在最右边
    const newColName = `待验收${STAMP}`;
    await page.locator('[data-test="column-add"]').first().click();
    const createDialog = settingsDialog(page);
    await createDialog.waitFor({ timeout: 15000 });
    const createTitle = (await createDialog.innerText()).includes("新建列");
    await setName(page, newColName);
    await toggleTerminal(page);
    await save(page);
    const afterCreate = await boardColumns(token);
    const created = afterCreate.find((c) => c.name === newColName);
    createdColId = created?.id || 0;
    check(
      "「+ 新建列」打开的是新建弹窗，建出来的列按勾选存成终态",
      createTitle && !!created && created.isTerminal === true,
      `标题含新建=${createTitle} / 库里=${created ? `id=${created.id} 终态=${created.isTerminal}` : "没建出来"}`,
    );
    const newIdx = afterCreate.findIndex((c) => c.name === newColName);
    check(
      "新列出现在看板最右边",
      newIdx >= 0 && (await waitColumnName(page, newIdx, newColName)),
      `第 ${newIdx + 1} 列（共 ${afterCreate.length} 列）`,
    );

    // 10. 删掉刚建的空列 → 库里与界面都少一列
    await openSettings(page, newIdx);
    await page.locator('[data-test="column-delete"]').first().click();
    await page.waitForSelector(".el-message-box", { timeout: 10000 });
    await page.locator(".el-message-box__btns .el-button--primary").first().click();
    await page.waitForTimeout(1200);
    const afterDelete = await boardColumns(token);
    createdColId = 0;
    const goneInDb = !afterDelete.find((c) => c.name === newColName);
    // 只数任务列：缺陷那 6 列用的是 board__column--bug，也在 DOM 里（v-show 藏着），
    // 数 .board__column 会把它们算进来（第一次跑就红在这：库里剩 3 列，页面数出 9）
    const renderedCount = await page.locator(".board__column-settings").count();
    check(
      "空列删得掉：库里没了、看板上也少一列",
      goneInDb && renderedCount === before.length,
      `库里剩 ${afterDelete.length} 列 / 看板 ${renderedCount} 列（原 ${before.length} 列）`,
    );

    // 11. 还原（走接口，界面挂了也能还原）
    await updateColumn(token, terminalCol.id, terminalCol.name, terminalCol.isTerminal);
    await updateColumn(token, normalCol.id, normalCol.name, normalCol.isTerminal);
    restored = true;
    await page.reload({ waitUntil: "domcontentloaded" });
    await page.waitForSelector(".board__column", { timeout: 25000 });
    const restoredTerminal = await waitColumnName(page, terminalIdx, terminalCol.name);
    const restoredState = await columnState(page, terminalIdx);
    const restoredDb = await boardColumns(token);
    check(
      "还原后列名、终态小标、库里三处一致",
      restoredTerminal &&
        restoredState.terminal === terminalCol.isTerminal &&
        restoredDb.find((c) => c.id === terminalCol.id)?.isTerminal === terminalCol.isTerminal,
      `列头=${restoredState.name}/${restoredState.terminal}，库里终态=${restoredDb.find((c) => c.id === terminalCol.id)?.isTerminal}`,
    );

    // ---- 12/13/14（放在最后：会动工作流，还原得当最后一步）：列没接入工作流时，列头要**提前**说（v2.22.28，BUG-203）----
    // 以前这列看起来和别的列一模一样，用户拖一张卡进去才被 400 打回来。
    const cleanDb = await boardColumns(token);
    const warnNow = await page.locator('[data-test="column-not-in-workflow"]').count();
    check(
      "正常状态下列头没有「未接入工作流」标记",
      warnNow === 0 && cleanDb.every((c) => c.notInWorkflows.length === 0),
      `页面上标记 ${warnNow} 个 / 库里有缺口的列 ${cleanDb.filter((c) => c.notInWorkflows.length).length} 个`,
    );

    // 用设计器自己的合法操作造出这个状态：删掉一个**非终态**节点的列（终态节点还在，保存不会被拒）。
    // 注意要现读一次库：前面第 7/8 步把两个列的终态来回拨过，`before` 里的判断已经不成立了
    // （第一次跑就红在这：挑中的列正好是当时唯一的终态列，保存被「工作流至少需要一个终态节点」拦下）。
    const nowCols = await boardColumns(token);
    const victim = nowCols.find((c) => !c.isTerminal);
    if (!victim) throw new Error("看板上没有非终态列，这条用例没法造出「没接入工作流」的状态");
    const victimIdx = nowCols.findIndex((c) => c.id === victim.id);
    // 用的是**用例开始前**抓的那份快照（wfBackup）：这样第 14 步还原时，
    // 名字、终态、连线会一起回到开场状态，不会把中途拨过的终态又写回去
    const trimmed = {
      ...wfBackup.config,
      nodes: (wfBackup.config.nodes || []).filter((n) => n.columnId !== victim.id),
      transitions: (wfBackup.config.transitions || []).filter(
        (tr) => tr.fromColumnId !== victim.id && tr.toColumnId !== victim.id,
      ),
    };
    await saveTaskWorkflow(token, wfBackup, trimmed);
    await page.reload({ waitUntil: "domcontentloaded" });
    await page.waitForSelector(".board__column", { timeout: 25000 });
    const victimCol = page.locator(".board__column").nth(victimIdx);
    const warnTag = victimCol.locator('[data-test="column-not-in-workflow"]');
    const warnCount = await warnTag.count();
    const warnText = warnCount ? (await warnTag.first().innerText()).replace(/\s+/g, "") : "";
    const dbGap = (await boardColumns(token)).find((c) => c.id === victim.id);
    check(
      "设计器删掉节点后，那一列列头立刻标出「未接入任务工作流」",
      warnCount === 1 && warnText.includes("未接入") && warnText.includes("任务") &&
        JSON.stringify(dbGap?.notInWorkflows) === JSON.stringify(["TASK"]),
      `标记=${warnCount} 文案=${warnText || "(无)"} 库里缺口=${JSON.stringify(dbGap?.notInWorkflows)}`,
    );

    let tipText = "";
    if (warnCount) {
      await warnTag.first().hover();
      await page.waitForTimeout(700);
      tipText = (await page.locator(".el-popper:visible").allInnerTexts()).join(" ").replace(/\s+/g, "");
    }
    check(
      "提示里说清后果（进不去也出不去）和怎么修（去设计器加节点）",
      /进不了这一列/.test(tipText) && /工作流设计器/.test(tipText),
      `提示=${tipText.slice(0, 70) || "(没弹出)"}`,
    );

    await saveTaskWorkflow(token, wfBackup, wfBackup.config);
    wfRestored = true;
    await page.reload({ waitUntil: "domcontentloaded" });
    await page.waitForSelector(".board__column", { timeout: 25000 });
    const warnAfter = await page.locator('[data-test="column-not-in-workflow"]').count();
    check("把节点加回去之后标记消失", warnAfter === 0, `标记 ${warnAfter} 个`);

  } finally {
    // 中途红了也要把演示列改回去、把建出来的列删掉，否则后面所有套件都会跟着红
    try {
      if (ownCardId) {
        await api("DELETE", `/issues/${ownCardId}`, null, token);
        console.log(`（收尾）删掉本用例自己造的卡 id=${ownCardId}`);
      }
      if (createdColId) {
        const ok = await removeColumn(token, createdColId);
        console.log(`（收尾）删掉本用例新建的列 id=${createdColId}：${ok ? "成功" : "失败"}`);
      }
      if (!restored) {
        await updateColumn(token, terminalCol.id, terminalCol.name, terminalCol.isTerminal);
        await updateColumn(token, normalCol.id, normalCol.name, normalCol.isTerminal);
        console.log("（收尾）已把列名与终态还原成用例开始前的样子");
      }
      if (!wfRestored && wfBackup) {
        await saveTaskWorkflow(token, wfBackup, wfBackup.config);
        console.log("（收尾）已把 TASK 工作流还原（删掉的节点加回去了）");
      }
    } catch (e) {
      console.error("（收尾失败）", e.message);
    }
    await browser.close();
  }

  console.log(`\n=== ${passed.length}/${passed.length + failed.length} 通过 ===`);
  if (failed.length) {
    console.log("失败项：" + failed.join(" / "));
    process.exit(1);
  }
}

main().catch((error) => {
  console.error("执行异常：", error.message);
  process.exit(1);
});
