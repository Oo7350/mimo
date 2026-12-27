// KNOWN-028～030。使用 seed-demo.sql 的账号，在独立项目内核对界面、验收、审计与结项。
import { createRequire } from "node:module"
const { chromium } = createRequire(import.meta.url)(process.env.PLAYWRIGHT_MODULE || "playwright")
const base = process.argv[2] || "http://localhost:5173"
const api = process.env.MIMO_API || "http://localhost:8080/api"
const stamp = Date.now().toString().slice(-6)
let admin, dev, teamId, projectId, browser, count = 0, failures = 0
function check(title, ok, detail = "") {
  count++
  if (!ok) failures++
  console.log((ok ? "PASS  " : "FAIL  ") + title + " " + detail)
}
async function call(method, path, body, token = admin) {
  const res = await fetch(api + path, {
    method, headers: { "Content-Type": "application/json", Authorization: "Bearer " + (token || "") },
    body: body ? JSON.stringify(body) : undefined,
  })
  return { status: res.status, ...await res.json() }
}
async function data(...args) {
  const r = await call(...args)
  if (r.status !== 200) throw Error(args[1] + " " + JSON.stringify(r))
  return r.data
}
const login = async username => (await data("POST", "/auth/login", { username, password: "123456" })).token
const read = id => data("GET", "/issues/" + id)
const move = (id, targetColumnId) => call("PUT", "/board/issue/move", { issueId: id, targetColumnId, sortOrder: 0 })
const submit = id => data("POST", "/issues/" + id + "/reviews", { completionNote: "自测完成" }, dev)
const decide = (id, action) => call("PUT", "/issue-reviews/" + id + "/" + action, { note: "验收意见" })

try {
  admin = await login("admin")
  dev = await login("zhangsan")
  teamId = (await data("POST", "/teams", { name: "完成回归" + stamp })).id
  await data("POST", "/teams/invite", { teamId, userId: 2 })
  projectId = (await data("POST", "/projects", { name: "完成回归" + stamp, key: "G" + stamp, teamId })).id
  const { columns } = await data("GET", "/board/" + projectId)
  const [todo, doing, done] = columns.map(c => c.id)
  const create = (title, sprintId) => data("POST", "/issues", {
    projectId, title, type: "TASK", priority: "MEDIUM", columnId: todo, assigneeId: 2, sprintId,
  })
  const race = await create("并发验收")
  for (let round = 1; round <= 4; round++) {
    const review = await submit(race.id)
    const pair = await Promise.all(["approve", "reject"].map(action => decide(review.id, action)))
    const saved = (await data("GET", "/issues/" + race.id + "/reviews"))[0]
    const logs = await data("GET", "/audit-logs/target?targetType=ISSUE&targetId=" + race.id)
    const notices = await data("GET", "/notifications", null, dev)
    const decisions = logs.filter(l => /^REVIEW_(APPROVED|REJECTED)$/.test(l.action))
    const messages = (notices.records || notices).filter(n => n.relatedId === race.id && /^TASK_REVIEW_(APPROVED|REJECTED)$/.test(n.type))
    check("第" + round + "轮只有一份验收结果、活动和通知",
      pair.filter(r => r.status === 200).length === 1 && pair.some(r => r.status === 409) &&
      saved.status === pair.find(r => r.status === 200).data.status &&
      decisions.length === round && messages.length === round,
      pair.map(r => r.status).join("/") + " 活动=" + decisions.length + " 通知=" + messages.length)
  }

  await data("PUT", "/board/column", { id: done, name: "已上线", isTerminal: true })
  await data("PUT", "/board/column/sort", { columnIds: [todo, done, doing] })
  const sprint = await data("POST", "/sprints", { projectId, name: "验收回归", startDate: "2026-01-01", endDate: "2026-01-14" })
  await data("PUT", "/sprints/" + sprint.id + "/start")
  browser = await chromium.launch({ headless: true })
  const page = await browser.newPage({ viewport: { width: 1440, height: 960 } })
  page.setDefaultTimeout(20000)
  await page.addInitScript(() => localStorage.setItem("mimo_tour_state", JSON.stringify(
    Object.fromEntries(["welcome","board","collab"].map(k => [k, { status: "done", v: 2, at: "2020-01-01T00:00:00.000Z" }])))))
  await page.goto(base + "/login")
  await page.getByPlaceholder("请输入用户名").fill("admin")
  await page.getByPlaceholder("请输入密码").fill("123456")
  await page.getByRole("button", { name: /登\s*录/ }).click()
  await page.waitForURL(url => !url.pathname.startsWith("/login"))
  const url = base + "/projects/" + projectId + "/board"
  async function clickDone(issue, detail, choice) {
    await page.goto(url + (detail ? "?issue=" + issue.id : ""), { waitUntil: "domcontentloaded" })
    if (detail) {
      const dialog = page.locator(".issue-dialog:visible")
      await dialog.locator(".el-form-item").filter({ hasText: /^状态/ }).locator(".el-select").click()
      await page.locator(".el-select-dropdown__item:visible").filter({ hasText: /^已完成$/ }).click()
      await dialog.getByRole("button", { name: /^保\s*存$/ }).click()
    } else {
      const card = page.locator(".issue-card-wrapper").filter({ hasText: issue.title })
      await card.hover()
      await card.locator(".issue-card__action--done").click()
    }
    if (choice) {
      await page.getByRole("radio", { name: choice }).check()
      await page.locator(".el-message-box").getByRole("button", { name: /确\s*定/ }).click()
    }
    await page.locator(".el-message").first().waitFor()
  }
  const completed = []
  for (const state of ["PENDING", "REJECTED", "APPROVED", "NONE"]) {
    const allowed = state === "NONE" || state === "APPROVED"
    for (const entry of ["拖动", "快捷", "详情"]) {
      const issue = await create(entry + state, allowed ? sprint.id : undefined)
      const id = issue.id
      await data("PUT", "/board/issue/move", { issueId: id, targetColumnId: doing, sortOrder: 0 })
      if (state !== "NONE") {
        const review = await submit(id)
        if (state !== "PENDING") await data("PUT", "/issue-reviews/" + review.id + (allowed ? "/approve" : "/reject"), { note: "处理" })
      }
      if (entry === "拖动") {
        const r = await move(id, done)
        check(entry + state + " 响应", r.status === (allowed ? 200 : 409), r.status)
      } else await clickDone(issue, entry === "详情")
      const after = await read(id)
      check(entry + state + " 回读状态与列", allowed ? after.status === "DONE" && after.columnId === done :
        after.status === "IN_PROGRESS" && after.columnId === doing, after.status + "/" + after.columnId)
      if (allowed) completed.push(id)
      if (!allowed && entry === "拖动") {
        for (const body of [{ status: "DONE" }, { columnId: done }, { status: "DONE", columnId: done }]) {
          const r = await call("PUT", "/issues", { id, ...body })
          check(state + " 普通更新禁止跳过验收 " + JSON.stringify(body), r.status === 409, r.status)
        }
      }
    }
  }
  const report = await data("POST", "/reports/generate", { projectId, type: "DAILY" })
  check("本次任务计入当日日报", report.content.includes("已完成任务 (6)"))
  const preview = await data("GET", "/sprints/" + sprint.id + "/closing-preview")
  check("改名换序后预览", preview.doneIssueCount === 6 && preview.openIssueCount === 0, preview.doneIssueCount)
  const closed = await data("PUT", "/sprints/" + sprint.id + "/complete", {})
  check("结项保留已完成卡", closed.movedIssueCount === 0 && (await Promise.all(completed.map(read))).every(i => i.sprintId === sprint.id))

  const extra = await create("多终态选择")
  await data("PUT", "/board/column", { id: done, name: "已上线", isTerminal: false })
  const none = await call("PUT", "/issues", { id: extra.id, status: "DONE" })
  check("无终态给出原因", none.status === 409 && /终态/.test(none.message) && (await read(extra.id)).columnId === todo)
  await data("PUT", "/board/column", { id: done, name: "已上线", isTerminal: true })
  const other = await data("POST", "/board/column", { projectId, name: "已发布", isTerminal: true })
  const options = await data("GET", "/board/issue/" + extra.id + "/completion-options")
  check("待办仅能直达新增的终态", options.length === 1 && options[0].id === other)
  const jump = await call("PUT", "/issues", { id: extra.id, status: "DONE", columnId: done })
  check("普通更新不能越过工作流", jump.status === 400 && /工作流/.test(jump.message))
  await data("PUT", "/board/issue/move", { issueId: extra.id, targetColumnId: doing, sortOrder: 0 })
  const ambiguous = await call("PUT", "/issues", { id: extra.id, status: "DONE" })
  check("多终态要求选择", ambiguous.status === 409 && /选择/.test(ambiguous.message))
  await clickDone(extra, false, "已发布")
  check("快捷完成采用所选终态", (await read(extra.id)).columnId === other)
} finally {
  await browser?.close()
  if (projectId) await call("DELETE", "/projects/" + projectId)
  if (teamId) await call("DELETE", "/teams/" + teamId)
}
console.log("通过 " + (count - failures) + "/" + count)
if (failures) process.exitCode = 1
