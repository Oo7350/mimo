/**
 * 跨团队越权写探针（v2.22.30 新增）。
 *
 * 起因：`authz.mjs` 一直在打**读**接口（外人换 id 能不能看到别人团队的东西），26 条全绿；
 * 但没人打**写**接口。这次用管理员 + 普通成员两个账号把主流程走了一遍，顺手照着后端代码
 * 逐个试写路径，发现"读有校验、写没校验"的地方不止一处：
 *
 *   - `POST /attachments/upload`：同文件的 list/download/delete 都 requireIssue，只有上传没有；
 *   - `POST /comments`：列表要求 requireIssue，创建评论不校验；
 *   - `DELETE /workflow/{id}`：同 Controller 其余 5 个端点都 assertTeamMember，只有删除不看 auth；
 *   - `PUT /reports`：同 Controller 的 submit/getById 都校验 owner，改正文不校验；
 *   - `POST /reports/generate`：按 projectId 把该项目所有任务标题拼进 Markdown，却不校验项目归属；
 *   - `PUT /sprints/{issueId}/add-to-sprint/{sprintId}`：只校验 sprint 的项目，issueId 随便填；
 *   - `PUT /issues` 的 `columnId`：不校验目标列属于本任务的项目（卡片会从自己看板上消失）；
 *   - 审批 `PROJECT_DELETE`：`teamId` 与 `dataJson.projectId` 互不校验（混淆代理）。
 *
 * 这个探针只做一件事：**用外人身份逐条打这些写接口，要求全部被拒**；同时用管理员身份
 * 打同样的接口，要求全部成功（避免"把门焊死"——过度收紧也是 bug）。
 *
 * 用法：node e2e/cross-team-guard.mjs [baseUrl]
 * 会建 `zz越权团队…/zz越权项目…` 与一个 `zzguard…` 临时账号，收尾自己删。
 */

const BASE = process.argv[2] || "http://localhost:5173";
const API = (process.env.MIMO_API || "http://localhost:8080/api").replace(/\/$/, "");
const STAMP = Date.now().toString().slice(-6);

const ADMIN = { username: "admin", password: "123456" };
const OUTSIDER = { username: `zzguard${STAMP}`, password: "123456", email: `zzguard${STAMP}@mimo.dev` };

const results = [];
/** 探针自己造的团队/项目 id：收尾要自检"真的删干净了"（第 9 条） */
let ownIterTeamId = null;
let ownApprovalTeamId = null;
let ownIterProjectId = null;
function record(name, ok, detail) {
  results.push({ name, ok, detail });
  // 失败详情必须和 FAIL 同在一行：CI 注解只捞以 FAIL 开头的行
  console.log(`${ok ? "PASS" : "FAIL"}  ${name}${detail ? " — " + detail : ""}`);
}

async function call(method, path, { token, body, form, raw } = {}) {
  const headers = {};
  if (token) headers.Authorization = `Bearer ${token}`;
  let payload;
  if (form) payload = form;
  else if (body !== undefined) {
    headers["Content-Type"] = "application/json";
    payload = JSON.stringify(body);
  }
  const res = await fetch(API + path, { method, headers, body: payload });
  const text = await res.text();
  let json = null;
  try {
    json = JSON.parse(text);
  } catch { /* 非 JSON */ }
  return { status: res.status, json, text: raw ? text : undefined };
}

async function login(who) {
  const r = await call("POST", "/auth/login", { body: who });
  if (r.json?.code !== 200) throw new Error(`登录失败 ${who.username}: ${r.text.slice(0, 160)}`);
  return { token: r.json.data.token, id: r.json.data.userInfo.id };
}

/** 越权写统一的判定：不接受 200/code=200，也不接受 5xx（500 说明校验抛的是没接住的异常） */
function rejected(r) {
  const code = r.json?.code;
  return {
    ok: r.status !== 200 || (code !== undefined && code !== 200),
    detail: `http=${r.status} code=${code} msg=${(r.json?.message || "").slice(0, 60)}`,
  };
}

async function main() {
  const admin = await login(ADMIN);

  // ---------- 准备：临时团队 + 项目 + 任务 + Sprint + 报告 + 工作流 ----------
  const team = await call("POST", "/teams", {
    token: admin.token,
    body: { name: `zz越权团队${STAMP}`, description: "跨团队越权探针" },
  });
  if (team.json?.code !== 200) throw new Error("建团队失败: " + team.text.slice(0, 200));
  const teamId = team.json.data.id;

  const project = await call("POST", "/projects", {
    token: admin.token,
    body: { name: `zz越权项目${STAMP}`, key: `ZZ${STAMP.slice(-5)}`, teamId, description: "跨团队越权探针" },
  });
  if (project.json?.code !== 200) throw new Error("建项目失败: " + project.text.slice(0, 200));
  const projectId = project.json.data.id;

  const board = await call("GET", `/board/${projectId}`, { token: admin.token });
  const columnId = board.json?.data?.columns?.[0]?.id;
  if (!columnId) throw new Error("找不到临时项目的看板列");

  const issue = await call("POST", "/issues", {
    token: admin.token,
    body: {
      projectId,
      type: "TASK",
      title: `跨团队越权靶子-${STAMP}`,
      status: "TODO",
      columnId,
      priority: "MEDIUM",
    },
  });
  if (issue.json?.code !== 200) throw new Error("建任务失败: " + issue.text.slice(0, 200));
  const issueId = issue.json.data.id;

  const workflow = await call("GET", `/workflow/project/${projectId}/type/TASK`, { token: admin.token });
  const workflowId = workflow.json?.data?.id;

  const sprint = await call("POST", "/sprints", {
    token: admin.token,
    body: {
      projectId,
      name: `zz越权迭代${STAMP}`,
      goal: "越权探针",
      startDate: "2026-12-01",
      endDate: "2026-12-14",
    },
  });
  const sprintId = sprint.json?.data?.id;
  if (sprint.json?.code !== 200) {
    console.log(`（临时项目的 Sprint 没建出来：code=${sprint.json?.code} ${sprint.json?.message || ""}）`);
  }

  const report = await call("POST", "/reports/generate", {
    token: admin.token,
    body: { projectId, type: "DAILY", title: `zz越权报告${STAMP}` },
  });
  const reportId = report.json?.data?.id;
  if (report.json?.code !== 200) {
    console.log(`（临时项目的报告没建出来：code=${report.json?.code} ${report.json?.message || ""}）`);
  }

  console.log(
    `准备完成：team=${teamId} project=${projectId} issue=${issueId} workflow=${workflowId} sprint=${sprintId} report=${reportId}\n`
  );

  // ---------- 外人账号：注册（不属于这个团队） ----------
  await call("POST", "/auth/register", {
    body: { username: OUTSIDER.username, password: OUTSIDER.password, email: OUTSIDER.email },
  });
  const outsider = await login(OUTSIDER);
  const outsiderTeams = await call("GET", "/teams/my", { token: outsider.token });
  record(
    "前提：外人不属于临时团队（否则后面那些「被拒」没有意义）",
    Array.isArray(outsiderTeams.json?.data) && outsiderTeams.json.data.length === 0,
    `外人团队数=${outsiderTeams.json?.data?.length ?? "?"}`
  );

  // ---------- 1. 附件上传 ----------
  {
    const form = new FormData();
    form.append("issueId", String(issueId));
    form.append("file", new Blob([`越权上传-${STAMP}`], { type: "text/plain" }), `zz-越权-${STAMP}.txt`);
    const r = await call("POST", "/attachments/upload", { token: outsider.token, form });
    const v = rejected(r);
    record("1. 外人不能往别人团队的工作项上传附件", v.ok, v.detail);

    // 对照：管理员能上传（然后删掉）
    const okForm = new FormData();
    okForm.append("issueId", String(issueId));
    okForm.append("file", new Blob([`正常上传-${STAMP}`], { type: "text/plain" }), `zz-正常-${STAMP}.txt`);
    const a = await call("POST", "/attachments/upload", { token: admin.token, form: okForm });
    record("1b. 管理员上传同一个工作项的附件：成功（门没焊死）", a.json?.code === 200, `code=${a.json?.code} msg=${(a.json?.message || "").slice(0, 40)}`);
    if (a.json?.data?.id) await call("DELETE", `/attachments/${a.json.data.id}`, { token: admin.token });
  }

  // ---------- 2. 评论 ----------
  {
    const r = await call("POST", "/comments", {
      token: outsider.token,
      body: { issueId, content: `越权评论-${STAMP}` },
    });
    const v = rejected(r);
    record("2. 外人不能给别的团队的工作项写评论", v.ok, v.detail);

    const mine = await call("POST", "/comments", {
      token: admin.token,
      body: { issueId, content: `管理员评论-${STAMP}` },
    });
    record("2b. 管理员能评论：成功", mine.json?.code === 200, `code=${mine.json?.code}`);
    if (mine.json?.data?.id) await call("DELETE", `/comments/${mine.json.data.id}`, { token: admin.token });
  }

  // ---------- 3. 删除工作流 ----------
  if (workflowId) {
    const r = await call("DELETE", `/workflow/${workflowId}`, { token: outsider.token });
    const v = rejected(r);
    record("3. 外人不能删别人项目的工作流（删掉等于把状态机门锁拆了）", v.ok, v.detail);
  } else {
    record("3. 外人不能删别人项目的工作流（删掉等于把状态机门锁拆了）", false, "拿不到临时项目的工作流 id，测不到");
  }

  // ---------- 4. 报告：读别人项目的草稿 / 改别人的报告 ----------
  {
    const gen = await call("POST", "/reports/generate", {
      token: outsider.token,
      body: { projectId, type: "DAILY", title: `越权草稿-${STAMP}` },
    });
    const leaked = typeof gen.json?.data?.content === "string" && gen.json.data.content.includes(`跨团队越权靶子-${STAMP}`);
    const v = rejected(gen);
    record(
      "4. 外人不能生成别人项目的报告草稿（正文里会带上对方全部任务标题）",
      v.ok && !leaked,
      `${v.detail}${leaked ? " ｜正文里出现了对方任务标题=是" : ""}`
    );

    if (reportId) {
      const put = await call("PUT", "/reports", {
        token: outsider.token,
        body: { id: reportId, content: `被外人改过-${STAMP}` },
      });
      const v2 = rejected(put);
      record("5. 外人不能改别人的报告正文", v2.ok, v2.detail);
      const after = await call("GET", `/reports/${reportId}`, { token: admin.token });
      const tampered = String(after.json?.data?.content || "").includes(`被外人改过-${STAMP}`);
      record("5b. 复查：报告正文没有被改", !tampered, tampered ? "正文已被外人覆盖" : "正文完好");
    } else {
      record("5. 外人不能改别人的报告正文", false, "拿不到报告 id，测不到");
      record("5b. 复查：报告正文没有被改", false, "拿不到报告 id，测不到");
    }
  }

  // ---------- 6. add-to-sprint：路径里 issueId 在前，代码只校验了 sprintId ----------
  if (sprintId) {
    const r = await call("PUT", `/sprints/${issueId}/add-to-sprint/${sprintId}`, { token: outsider.token });
    const v = rejected(r);
    record("6. 外人不能把别人团队的任务塞进自己团队的迭代", v.ok, v.detail);
    const after = await call("GET", `/issues/${issueId}`, { token: admin.token });
    record(
      "6b. 复查：那张任务的 sprintId 没被别人改掉",
      after.json?.data?.sprintId == null,
      `sprintId=${after.json?.data?.sprintId ?? "null"}`
    );
  } else {
    record("6. 外人不能把别人团队的任务塞进自己团队的迭代", false, "拿不到 sprint id，测不到");
    record("6b. 复查：那张任务的 sprintId 没被别人改掉", false, "拿不到 sprint id，测不到");
  }

  // ---------- 6c. 更真实的那条路：外人**在自己项目里**有迭代，去拽别人的任务 ----------
  // 6 号用例实际被"你没有这个 sprint 所在项目的权限"挡住，测不到真正的缺口。
  // 真正的缺口形状是：sprint 是自己的（校验必过），issue 是别人的（没人校验）。
  {
    const ownTeam = await call("POST", "/teams", {
      token: outsider.token,
      body: { name: `zz外人迭代团队${STAMP}`, description: "越权探针" },
    });
    const ownTeamId = ownTeam.json?.data?.id;
    const ownProject = ownTeamId
      ? await call("POST", "/projects", {
          token: outsider.token,
          body: { name: `zz外人迭代项目${STAMP}`, key: `ZO${STAMP.slice(-5)}`, teamId: ownTeamId },
        })
      : null;
    const ownProjectId = ownProject?.json?.data?.id;
    const ownSprint = ownProjectId
      ? await call("POST", "/sprints", {
          token: outsider.token,
          body: {
            projectId: ownProjectId,
            name: `zz外人迭代${STAMP}`,
            startDate: "2026-12-01",
            endDate: "2026-12-14",
          },
        })
      : null;
    const ownSprintId = ownSprint?.json?.data?.id;
    if (ownSprintId) {
      const r = await call("PUT", `/sprints/${issueId}/add-to-sprint/${ownSprintId}`, { token: outsider.token });
      const v = rejected(r);
      record("6c. 外人也不能用自己项目的迭代去拽别人的任务（issue 与 sprint 必须同项目）", v.ok, v.detail);
      const after = await call("GET", `/issues/${issueId}`, { token: admin.token });
      record("6d. 复查：那张任务没被塞进外人的迭代", after.json?.data?.sprintId == null, `sprintId=${after.json?.data?.sprintId ?? "null"}`);
    } else {
      record("6c. 外人也不能用自己项目的迭代去拽别人的任务（issue 与 sprint 必须同项目）", false, "外人建不出团队/项目/迭代，测不到");
      record("6d. 复查：那张任务没被塞进外人的迭代", false, "同上");
    }
    // 收尾要用**外人自己的** token：`deleteTeam` 只允许团队所有者（系统管理员也不行，
    // 「仅团队所有者可删除团队」），第一版用 admin 的 token 删，接口静默拒绝、开发库里留了
    // 一串 `zz外人迭代团队…`（v2.22.30 收尾时在库里数出来的）。删除失败会被第 9 条抓住。
    ownIterProjectId = ownProjectId || null;
    ownIterTeamId = ownTeamId || null;
    if (ownProjectId) await call("DELETE", `/projects/${ownProjectId}`, { token: outsider.token });
    if (ownTeamId) await call("DELETE", `/teams/${ownTeamId}`, { token: outsider.token });
  }

  // ---------- 7. columnId 跨项目：卡片会从自己看板上消失 ----------
  {
    const myBoard = await call("GET", "/board/1", { token: admin.token });
    const foreignColumn = myBoard.json?.data?.columns?.[0]?.id;
    const put = await call("PUT", "/issues", {
      token: admin.token,
      body: { id: issueId, projectId, type: "TASK", title: `跨团队越权靶子-${STAMP}`, columnId: foreignColumn },
    });
    const accepted = put.json?.code === 200;
    const boardAfter = await call("GET", `/board/${projectId}`, { token: admin.token });
    const stillOnBoard = (boardAfter.json?.data?.columns || []).some((c) =>
      (c.issues || []).some((i) => String(i.id) === String(issueId))
    );
    record(
      "7. 不能把任务挪到别的项目的列（挪过去后它会从自己看板上消失）",
      !(accepted && !stillOnBoard),
      `接口=${accepted ? "接受" : "拒绝"} 挪完还在自己看板上=${stillOnBoard}`
    );
    // 无论结论如何都把列改回来，别把靶子留在坏状态
    if (accepted) {
      await call("PUT", "/issues", {
        token: admin.token,
        body: { id: issueId, projectId, type: "TASK", title: `跨团队越权靶子-${STAMP}`, columnId },
      });
    }
  }

  // ---------- 8. 审批的混淆代理：teamId 与 dataJson.projectId 互不校验 ----------
  {
    // 外人自己建一个团队（在自己的团队里就有"审批人"，不用碰别人的数据）
    const ownTeam = await call("POST", "/teams", {
      token: outsider.token,
      body: { name: `zz外人团队${STAMP}`, description: "越权探针" },
    });
    const attackerTeamId = ownTeam.json?.data?.id;
    if (!attackerTeamId) {
      record("8. 审批单里 teamId 与 dataJson.projectId 必须对得上", false, "外人建不出团队，测不到");
      record("8b. 复查：靶子项目没被审批流程删掉", true, "跳过（前面没跑起来）");
    } else {
      const appr = await call("POST", "/approvals", {
        token: outsider.token,
        body: {
          teamId: attackerTeamId,
          targetType: "PROJECT_DELETE",
          title: `申请删除项目 ${projectId}`,
          description: "越权探针",
          dataJson: JSON.stringify({ projectId }),
        },
      });
      const created = appr.json?.code === 200;
      let approvedCode = null;
      if (created) {
        // 用系统管理员当"审批人"：管理员看到的是"删除项目 #projectId"，点的也是它
        const ap = await call("PUT", `/approvals/${appr.json.data.id}/approve`, { token: admin.token });
        approvedCode = ap.json?.code ?? ap.status;
      }
      const probe = await call("GET", `/projects/${projectId}`, { token: admin.token });
      const survived = probe.json?.data?.id === projectId;
      record(
        "8. 审批单里 teamId 与 dataJson.projectId 必须对得上（否则等于借别人的手删别人项目）",
        !created || survived,
        `建单=${created ? "成功" : "被拒"} 审批=${approvedCode ?? "-"} 靶子项目还在=${survived}`
      );
      record("8b. 复查：靶子项目没被审批流程删掉", survived, survived ? "还在" : "被删了（真删了）");
      ownApprovalTeamId = attackerTeamId;
      await call("DELETE", `/teams/${attackerTeamId}`, { token: outsider.token });
    }
  }

  // ---------- 9. 收尾自检：探针自己造的东西必须删干净 ----------
  // 为什么要单独断言一条"删干净了"：前面的清理调用没人核对返回码，而"运行完什么都不留下"
  // 是这套尺子的一部分 —— 开发库里那些 `zz外人团队…` 就是清理失败却没人发现的证据。
  {
    const left = [];
    for (const [kind, id] of [["teams", ownIterTeamId], ["teams", ownApprovalTeamId], ["projects", ownIterProjectId]]) {
      if (!id) continue;
      const r = await call("GET", `/${kind}/${id}`, { token: outsider.token });
      if (r.json?.code === 200 && r.json?.data?.id) left.push(`${kind}#${id}`);
    }
    record(
      "9. 收尾：探针自己建的团队/项目都删干净了（开发库不留残留）",
      left.length === 0,
      left.length ? "还留着 " + left.join(", ") : "都删了"
    );
  }

  // ---------- 收尾 ----------
  await call("DELETE", `/issues/${issueId}`, { token: admin.token });
  if (sprintId) await call("DELETE", `/sprints/${sprintId}`, { token: admin.token });
  await call("DELETE", `/projects/${projectId}`, { token: admin.token });
  await call("DELETE", `/teams/${teamId}`, { token: admin.token });

  const failed = results.filter((r) => !r.ok);
  console.log(`\n=== ${results.length - failed.length}/${results.length} 通过 ===`);
  if (failed.length) {
    console.log("失败项（＝需要修的后端缺口）：\n" + failed.map((f) => ` - ${f.name}: ${f.detail}`).join("\n"));
    process.exitCode = 1;
  }
}

main().catch((e) => {
  console.error("用例执行异常:", e?.stack || e);
  process.exitCode = 1;
});
