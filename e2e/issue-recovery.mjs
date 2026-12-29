// 隔离演示库。每次新建项目，所有结果均从服务器回读。
import { createRequire } from "node:module"
const { chromium } = createRequire(import.meta.url)(process.env.PLAYWRIGHT_MODULE || "playwright")
const base = process.argv[2] || "http://localhost:5173"
const api = process.env.MIMO_API || "http://localhost:8080/api"
const stamp = Date.now().toString().slice(-6)
let browser, token, projectId, passed = 0, failed = 0
async function call(method, path, body) {
  const res = await fetch(api + path, { method, headers: {
    "Content-Type": "application/json", ...(token ? { Authorization: "Bearer " + token } : {})
  }, body: body && JSON.stringify(body) })
  return { http: res.status, ...await res.json() }
}
async function data(...args) {
  const r = await call(...args)
  if (r.http !== 200) throw Error(args[1] + " " + JSON.stringify(r))
  return r.data
}
function check(title, ok, info = "") {
  if (ok) passed++
  else failed++
  console.log((ok ? "PASS " : "FAIL ") + title + " " + info)
}
const sprint = name => data("POST", "/sprints", { projectId, name, startDate: "2027-01-01", endDate: "2027-01-14" })
const list = () => data("GET", "/sprints/project/" + projectId)
const read = id => data("GET", "/issues/" + id)
const edit = (id, fields) => call("PUT", "/issues", { id, ...fields })
const bin = id => "/recycle-bin/ISSUE/" + id
const restore = (id, query = "") => call("POST", bin(id) + "/restore" + query)
try {
  token = (await data("POST", "/auth/login", { username: "admin", password: "123456" })).token
  projectId = (await data("POST", "/projects", { name: "恢复回归" + stamp, key: "I" + stamp, teamId: 1 })).id
  const board = async () => (await data("GET", "/board/" + projectId)).columns
  const [todo, doing, done] = (await board()).map(c => c.id)
  const card = (title, fields = {}) => data("POST", "/issues", {
    projectId, columnId: todo, title, type: "TASK", priority: "MEDIUM", ...fields,
  })
  const next = await sprint("重新排期")
  const col = await data("POST", "/board/column", { projectId, name: "临时列", isTerminal: false })
  const gone = await sprint("将被删除")
  const lost = await card("恢复落点", { columnId: col, sprintId: gone.id })
  await data("DELETE", "/issues/" + lost.id)
  await data("DELETE", "/board/column/" + col)
  await data("DELETE", "/sprints/" + gone.id)
  const blocked = await restore(lost.id)
  check("失效归属必须先选择", blocked.http === 409, blocked.http)
  if (blocked.http === 409) {
    const options = await data("GET", bin(lost.id) + "/restore-options")
    check("给出本项目可用列与恢复迭代选项", options.columnMissing && options.sprintMissing &&
      options.canRestoreSprint && options.columns.some(c => c.id === doing) && !options.columns.some(c => c.id === done))
    check("不能借恢复直接完成", (await restore(lost.id, "?columnId=" + done + "&sprintAction=BACKLOG")).http === 409)
    check("只指定列仍不恢复", (await restore(lost.id, "?columnId=" + doing)).http === 409 &&
      (await call("GET", "/issues/" + lost.id)).http === 404)
    const foreign = (await data("GET", "/board/1")).columns[0].id
    check("拒绝其他项目的列", (await restore(lost.id, "?columnId=" + foreign + "&sprintAction=BACKLOG")).http === 409)
    const back = await restore(lost.id, "?columnId=" + doing + "&sprintAction=BACKLOG")
    const after = await read(lost.id)
    check("退回 Backlog 并同步列状态", back.http === 200 && !after.sprintId && after.columnId === doing && after.status === "IN_PROGRESS")
    check("刷新看板只出现一次", (await board()).flatMap(c => c.issues).filter(i => i.id === lost.id).length === 1)
    check("可编辑及重新排期", (await edit(lost.id, { title: "重新编辑", sprintId: next.id })).http === 200 &&
      (await read(lost.id)).sprintId === next.id && (await read(lost.id)).title === "重新编辑")
  }
  for (const choice of ["RESTORE", "FIRST"]) {
    const s = await sprint("恢复顺序" + choice)
    const issue = await card("保留迭代", { sprintId: s.id })
    await data("DELETE", "/issues/" + issue.id)
    await data("DELETE", "/sprints/" + s.id)
    if (choice === "FIRST") await data("POST", "/recycle-bin/SPRINT/" + s.id + "/restore")
    const r = await restore(issue.id, choice === "RESTORE" ? "?sprintAction=RESTORE" : "")
    check("恢复原迭代 " + choice, r.http === 200 && (await read(issue.id)).sprintId === s.id && (await list()).some(i => i.id === s.id))
  }
  const goneForever = await sprint("彻底删除")
  const orphan = await card("重新排期", { sprintId: goneForever.id })
  await data("DELETE", "/issues/" + orphan.id)
  await data("DELETE", "/sprints/" + goneForever.id)
  await data("DELETE", "/recycle-bin/SPRINT/" + goneForever.id)
  const opts = await data("GET", bin(orphan.id) + "/restore-options")
  check("彻底删除后只能退回", opts.sprintMissing && !opts.canRestoreSprint &&
    (await restore(orphan.id, "?sprintAction=RESTORE")).http === 409 &&
    (await restore(orphan.id, "?sprintAction=BACKLOG")).http === 200 && !(await read(orphan.id)).sprintId)

  const stale = await data("POST", "/board/column", { projectId, name: "过期选项", isTerminal: false })
  const original = await data("POST", "/board/column", { projectId, name: "原列", isTerminal: false })
  const pending = await card("重新选择", { columnId: original })
  await data("DELETE", "/issues/" + pending.id)
  await data("DELETE", "/board/column/" + original)
  const preview = await data("GET", bin(pending.id) + "/restore-options")
  await data("DELETE", "/board/column/" + stale)
  check("预览后列被删除时不写入，可重新选择", preview.columns.some(c => c.id === stale) &&
    (await restore(pending.id, "?columnId=" + stale)).http === 409 &&
    (await restore(pending.id, "?columnId=" + todo)).http === 200 && (await read(pending.id)).columnId === todo)

  const raceCol = await data("POST", "/board/column", { projectId, name: "同时删列", isTerminal: false })
  const raceCard = await card("同时恢复", { columnId: raceCol })
  await data("DELETE", "/issues/" + raceCard.id)
  const race = await Promise.all([restore(raceCard.id), call("DELETE", "/board/column/" + raceCol)])
  const visible = (await board()).flatMap(c => c.issues).some(i => i.id === raceCard.id)
  check("并发恢复和删列只能成功一次", race.map(r => r.http).sort().join() === "200,409" &&
    (race[0].http === 200 ? visible : (await call("GET", "/issues/" + raceCard.id)).http === 404), race.map(r => r.http))

  const raceSprint = await sprint("同时删迭代")
  const raceTask = await card("同时恢复迭代卡", { sprintId: raceSprint.id })
  await data("DELETE", "/issues/" + raceTask.id)
  const pair = await Promise.all([restore(raceTask.id), call("DELETE", "/sprints/" + raceSprint.id)])
  check("并发恢复和删迭代不会留下失效归属", pair.map(r => r.http).sort().join() === "200,409" &&
    (pair[0].http === 200 ? (await read(raceTask.id)).sprintId === raceSprint.id &&
      (await list()).some(s => s.id === raceSprint.id) : (await call("GET", "/issues/" + raceTask.id)).http === 404),
    pair.map(r => r.http))

  const delivered = await card("已交付")
  await data("PUT", "/issues", { id: delivered.id, columnId: doing })
  await data("PUT", "/issues", { id: delivered.id, status: "DONE", columnId: done })
  await data("DELETE", "/issues/" + delivered.id)
  await data("DELETE", "/board/column/" + done)
  const empty = await data("GET", bin(delivered.id) + "/restore-options")
  check("已完成卡没有合适列时仍保留在回收站", empty.completed && empty.columnMissing && !empty.columns.length &&
    (await restore(delivered.id, "?columnId=" + todo)).http === 409)
  const terminal = await data("POST", "/board/column", { projectId, name: "交付", isTerminal: true })
  const candidates = await data("GET", bin(delivered.id) + "/restore-options")
  check("补建终态列后保留完成状态", candidates.columns.length === 1 && candidates.columns[0].id === terminal &&
    (await restore(delivered.id, "?columnId=" + terminal)).http === 200 &&
    (await read(delivered.id)).status === "DONE" && (await read(delivered.id)).columnId === terminal)

  const temp = await data("POST", "/board/column", { projectId, name: "撤销列", isTerminal: false })
  const schedule = await sprint("随卡恢复")
  const ui = await card("界面恢复" + stamp, { columnId: temp, sprintId: schedule.id })
  await data("DELETE", "/issues/" + ui.id)
  await data("DELETE", "/board/column/" + temp)
  await data("DELETE", "/sprints/" + schedule.id)
  browser = await chromium.launch({ headless: true })
  const page = await browser.newPage()
  page.setDefaultTimeout(20000)
  await page.addInitScript(() => localStorage.setItem("mimo_tour_state", JSON.stringify(
    Object.fromEntries(["welcome","board","collab"].map(k => [k, { status: "done", v: 2, at: "2020-01-01T00:00:00.000Z" }])))))
  await page.goto(base + "/login")
  await page.getByPlaceholder("请输入用户名").fill("admin")
  await page.getByPlaceholder("请输入密码").fill("123456")
  await page.getByRole("button", { name: /登\s*录/ }).click()
  await page.waitForURL(url => !url.pathname.startsWith("/login"))
  await page.goto(base + "/admin/recycle-bin")
  await page.getByRole("tab", { name: /工作项/ }).click()
  const row = page.locator(".el-table__row").filter({ hasText: ui.title })
  await row.getByRole("button", { name: "恢复" }).first().click()
  const dialog = page.getByRole("dialog", { name: "选择恢复位置" })
  const submit = dialog.getByRole("button", { name: "确认恢复" })
  check("未选时不能提交", await submit.isDisabled())
  await dialog.locator(".el-select").click()
  await page.getByRole("option", { name: (await board())[1].name, exact: true }).click()
  check("只选列仍不能提交", await submit.isDisabled())
  await dialog.getByText("一并恢复原迭代").click()
  await submit.click()
  await dialog.waitFor({ state: "hidden" })
  const saved = await read(ui.id)
  check("界面同时恢复迭代和工作项", saved.columnId === doing && saved.sprintId === schedule.id)
  await page.goto(base + "/projects/" + projectId + "/board")
  await page.reload()
  const cards = page.locator(".issue-card-wrapper").filter({ hasText: ui.title })
  await cards.first().waitFor()
  check("看板页面刷新后只显示一次", await cards.count() === 1)
} finally {
  await browser?.close()
  if (projectId && (await call("DELETE", "/projects/" + projectId)).http === 200) {
    await data("DELETE", "/recycle-bin/PROJECT/" + projectId)
  }
}
console.log("通过 " + passed + "/" + (passed + failed))
if (failed) process.exitCode = 1
