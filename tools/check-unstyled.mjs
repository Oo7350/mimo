/**
 * 静态体检：找出"模板里用了、样式里从来没写过"的交互类名。
 *
 * 为什么要有这个：v2.22.5 查"按钮太丑"时发现看板筛选栏的 `.board__preset-btn`、
 * `.board__type-btn`、`.board__tab` 在模板里只用 `:class` 拼出来，而**全仓库没有一条 CSS 规则**
 * 命中它们——于是这几个按钮一直是浏览器原生按钮（灰色、内边距按 UA 默认、相邻间隙靠换行空白）。
 * 这类"漏写样式"在页面上看起来就是"丑"，但任何布局探针都测不出来（它不溢出、不裁字）。
 *
 * 三处必须做对，否则报出来的是噪音（第一版就是这么翻车的：194 个里有 150 个假阳性）：
 *   ① `:class` 里只认**字符串字面量**，别把 JS 表达式（`['x', cond]`、`activeTab`）当类名；
 *   ② SCSS 嵌套 `&__b` / `&--b` 不算"没写样式"——它拼出来就是 `.a__b`；
 *   ③ Element Plus 的 `el-*` 类不归我们管。
 *
 * v2.22.8 扩的两处（用户要求"扩到 components/"后，先量清楚到底缺什么）：
 *   `frontend/src` 一直是**递归**扫的，`components/` 早就在里面；真正漏掉的是**动态拼出来的类名**：
 *   - ④ 模板字符串前缀 `` `a--${x}` ``：以前因为拼出来是 `a--` 这种半截名字被直接丢弃，
 *        于是 `team-flow__stat--${tone}` 这类"变体样式根本没写"永远查不出来；
 *        现在按前缀反查样式，查不到就报；
 *   - ⑤ `<script>` 段里的类名字符串（`:class` 之外的地方，如常量数组里写的类名）。
 *
 * 跑法：node tools/check-unstyled.mjs [根目录] [--all] [--selftest]
 *   --all       连"不像控件"的类也报（默认只看 btn/tab/chip/filter/panel 这类）
 *   --selftest  用临时夹具验证"这把尺子还量得准"（见文件末尾）
 */
import fs from "node:fs";
import os from "node:os";
import path from "node:path";
import { spawnSync } from "node:child_process";

const args = process.argv.slice(2);
const SHOW_ALL = args.includes("--all");
const SELFTEST = args.includes("--selftest");
const ROOT = path.resolve(args.find((a) => !a.startsWith("--")) || ".");
const SRC = path.join(ROOT, "frontend", "src");

// `--selftest` 走另一条路：造夹具 → 跑两次 → 断言，然后退出。别把两种模式混在一起。
if (SELFTEST) {
  const tmp = fs.mkdtempSync(path.join(os.tmpdir(), "unstyled-selftest-"));
  const src = path.join(tmp, "frontend", "src", "components");
  fs.mkdirSync(src, { recursive: true });
  fs.writeFileSync(
    path.join(src, "Fixture.vue"),
    `<template>
  <div class="fx-panel">
    <button class="fx-btn" :class="\`fx-btn--\${kind}\`">按我</button>
    <span class="fx-badge">徽标</span>
    <i class="fx-ok" />
  </div>
</template>
<script setup>
const kind = "primary";
</script>
<style scoped lang="scss">
.fx-panel { display: block; }
.fx-btn { &--primary { color: red; } &--danger { color: blue; } }
.fx-ok { &__dot { color: green; } }
</style>
`
  );
  const run = () => spawnSync(process.execPath, [import.meta.filename, tmp], { encoding: "utf8" });
  const r = run();
  const out = (r.stdout || "") + (r.stderr || "");
  const cases = [
    ["报出没样式的按钮", /\.fx-badge\b/.test(out)],
    ["不误报有嵌套变体的按钮", !/^\s+\.fx-btn\b/m.test(out)],
    ["不误报已写样式的基础类", !/^\s+\.fx-panel\b/m.test(out)],
    ["动态前缀能匹配到变体", !/fx-btn--/.test(out.split("动态拼出来")[1] || "")],
    ["有发现时 exit 1", r.status === 1],
  ];
  fs.rmSync(tmp, { recursive: true, force: true });
  let bad = 0;
  for (const [name, ok] of cases) {
    console.log(`  ${ok ? "✅" : "❌"} ${name}`);
    if (!ok) bad++;
  }
  console.log(bad ? `\n[自测] ${bad} 项不通过——尺子坏了，先修尺子` : "\n[自测] 通过：报得准、不误报、有发现就 exit 1");
  process.exit(bad ? 1 : 0);
}

const INTERACTIVE = /(btn|button|tab|chip|pill|filter|toggle|switch|badge|nav|menu|action|card|panel|toolbar|ctrl|seg|select|option|preset)/i;
const VALID = /^[a-zA-Z][\w-]*$/;

const walk = (dir) =>
  fs.readdirSync(dir, { withFileTypes: true }).flatMap((d) => {
    const p = path.join(dir, d.name);
    if (d.isDirectory()) return walk(p);
    return /\.(vue|css|scss)$/.test(d.name) ? [p] : [];
  });

const files = walk(SRC);
const templates = [];
const styles = []; // { file, text }

for (const f of files) {
  const raw = fs.readFileSync(f, "utf8");
  if (f.endsWith(".vue")) {
    const idx = raw.search(/<style[\s>]/);
    templates.push({ file: f, text: idx >= 0 ? raw.slice(0, idx) : raw });
    if (idx >= 0) styles.push({ file: f, text: raw.slice(idx) });
  } else {
    styles.push({ file: f, text: raw });
  }
}

// ① 模板里出现的类名
const usedIn = new Map();
const add = (cls, file) => {
  if (!VALID.test(cls)) return;
  if (!usedIn.has(cls)) usedIn.set(cls, new Set());
  usedIn.get(cls).add(path.relative(ROOT, file));
};

for (const { file, text } of templates) {
  for (const m of text.matchAll(/\sclass="([^"]+)"/g)) {
    m[1].split(/\s+/).forEach((c) => add(c, file));
  }
  for (const m of text.matchAll(/:class="([^"]+)"/g)) {
    // 只取引号里的字面量，且必须"整段就是一个标识符"（`'is-active'` 算，`['a', cond]` 不算）
    for (const s of m[1].matchAll(/['"`]([^'"`]+)['"`]/g)) {
      const lit = s[1].trim();
      if (!VALID.test(lit)) continue;
      add(lit, file);
    }
  }
}

// ④ 动态前缀：模板字符串里 `a--${x}` / `a__b--${x}` 这种拼出来的变体类名。
// 以前它们拼出来是 `a--` 这种半截名字，被当成"不是类名"丢掉了——于是
// `team-flow__stat--${tone}` 这类"变体样式根本没写"永远查不出来（v2.22.8 补）。
const dynamicPrefixes = new Map(); // prefix -> Set<relative file>
for (const { file, text } of templates) {
  for (const m of text.matchAll(/`([^`]*)\$\{[^`]*`/g)) {
    const literalPart = m[1];
    // 只看"前缀 + 连接符"那一段：`admin-badge--` 或 `skeleton`
    const cut = Math.max(literalPart.lastIndexOf("--"), literalPart.lastIndexOf("__"));
    if (cut <= 0) continue;
    const prefix = literalPart.slice(0, cut + 2);
    if (!VALID.test(prefix.slice(0, -2))) continue;
    if (!dynamicPrefixes.has(prefix)) dynamicPrefixes.set(prefix, new Set());
    dynamicPrefixes.get(prefix).add(path.relative(ROOT, file));
  }
}

// ⑤ `<script>` 段里的类名字符串（`:class` 之外，比如常量数组里写死的类名）
for (const { file, text } of templates) {
  const m = text.match(/<script[^>]*>([\s\S]*?)<\/script>/);
  if (!m) continue;
  for (const s of m[1].matchAll(/['"`]([a-zA-Z][\w-]*(?:__|--)[\w-]+)['"`]/g)) {
    add(s[1], file);
  }
}

// ② 样式里作为选择器出现过的类名。两套口径都要：
//    · styled   —— 文本里出现过 `.xxx`（快、粗，兜底）
//    · resolved —— 把 `&` 按花括号嵌套**真拼出来**的最终类名（v2.22.8 才做对）
const styled = new Set();
const resolved = new Set();

/**
 * 把 SCSS 嵌套按 `&` 真拼出来，得到"用户最终看到的类名"。
 *
 * 为什么非做不可：`.flow-task { &__type { &--story { … } } }` 是**三层嵌套**，
 * 文本里只有 `.flow-task`、`&__type`、`&--story` 三个碎片，任何"取前缀 + 配后缀"的近似都会漏，
 * 于是 `flow-task__type--story` 被误报成"没写样式"——v2.22.8 第一次跑就吃到了这个假阳性
 * （报 3 条，其中 2 条就是这么来的）。既然要当 CI 红线，就不能靠近似。
 *
 * 规则：`&` 换成父选择器；不带 `&` 的嵌套按 CSS Nesting 拼（空格分隔）；
 * `@media` 之类不改变选择器上下文，直接透传。字符串/注释先清掉，否则里面的花括号会把深度算错。
 */
const resolveClasses = (text) => {
  const out = new Set();
  const clean = text
    .replace(/\/\*[\s\S]*?\*\//g, "")
    .replace(/(^|[^:])\/\/[^\n]*/g, "$1")
    .replace(/"[^"\n]*"/g, '""')
    .replace(/'[^'\n]*'/g, "''");
  const stack = [];
  let buf = "";
  for (const ch of clean) {
    if (ch === "{") {
      const prelude = buf.trim();
      buf = "";
      const parent = stack.length ? stack[stack.length - 1] : [""];
      if (!prelude || prelude.startsWith("@")) {
        stack.push(parent);
        continue;
      }
      const parts = prelude.split(",").map((s) => s.trim()).filter(Boolean);
      const next = [];
      for (const p of parts) {
        for (const par of parent) {
          next.push(p.includes("&") ? p.replace(/&/g, par) : par ? `${par} ${p}` : p);
        }
      }
      for (const sel of next) for (const m of sel.matchAll(/\.([a-zA-Z][\w-]*)/g)) out.add(m[1]);
      stack.push(next);
      continue;
    }
    if (ch === "}") {
      stack.pop();
      buf = "";
      continue;
    }
    buf += ch;
  }
  return out;
};

for (const { text } of styles) {
  for (const m of text.matchAll(/\.([a-zA-Z][\w-]*)/g)) styled.add(m[1]);
  for (const c of resolveClasses(text)) resolved.add(c);
}
/**
 * 一个类算"有样式"：它自己出现在规则里，或它的**变体主干**有样式。
 *
 * v2.22.8 的自测抓到一个致命问题：原来的兜底会把 `a__b` 也退成 `a`，
 * 于是 `.board__preset-btn` 只要 `.board` 有样式就算"有样式"——
 * **那正好是这个工具要抓的 BUG-139**（改名自测：把 `&__preset-btn` 改成 `&__preset-btnXX`
 * 后工具仍然报"干净"，等于瞎）。现在只退 `--modifier`，不退 `__element`：
 * 变体继承主干样式是常见写法，而"元素类没写规则"就是缺样式本身。
 * （`&__x { &--y }` 这种三层嵌套现在由 resolveClasses 真拼，不再需要近似。）
 */
const isStyled = (cls) => {
  const candidates = [cls];
  let cur = cls;
  let m;
  while ((m = cur.match(/^(.+)--[\w-]+$/))) {
    cur = m[1];
    candidates.push(cur);
  }
  return candidates.some((c) => resolved.has(c) || styled.has(c));
};

/**
 * 已核实"确实不需要自己的样式"的类：写清理由，别直接删，也别默默忽略。
 * 它们会被单独打印出来——**核实过**和**没查到**必须能区分，否则这个工具只会变成噪音源。
 */
const KNOWN_OK = {
  "role-tabs": "Element 的 el-tabs 自带样式，这个类只是语义标记",
  "role-table": "Element 的 el-table 自带样式，理由同上",
  "td-chat-emoji-btn": "el-button（text + circle）自带样式，类名只用于语义",
  "review-panel": "容器类，样式挂在 __header / __body / __why 上，根节点不需要规则",
  "governance-panel": "容器类，同上",
  // v2.22.8 收紧判据后新报出来的三条，逐条核实过：
  "report-page__tabs": "Element 的 el-tabs 自带样式，类名只是语义标记（同 role-tabs）",
  "perm-toolbar__count": "纯文字计数标签（「共 N 个权限点」），字号颜色继承父级，不需要独立规则",
  "user-badge__text": "徽标里包等级名的文字 span，尺寸/配色由外层 .user-badge 给，本身无规则是正常的",
};

const missing = [];
const verified = [];
for (const [cls, where] of usedIn) {
  if (isStyled(cls)) continue;
  if (/^el-/.test(cls)) continue;
  // 模板里字符串拼接的半个类名（如 `user-badge--${size}` 拼出来的 "user-badge--"），不是真类名
  if (/[-_]{2}$/.test(cls)) continue;
  if (!SHOW_ALL && !INTERACTIVE.test(cls)) continue;
  if (KNOWN_OK[cls]) {
    verified.push({ cls, why: KNOWN_OK[cls], files: [...where] });
    continue;
  }
  missing.push({ cls, files: [...where] });
}

/**
 * ④ 动态前缀的反查：`team-flow__stat--${tone}` 这种，样式里必须至少有一个以它开头的
 * 真实类名（`.team-flow__stat--ok`，或 `&--#{$tone}` 拼出来的 `team-flow__stat--`）。
 * 一条都没有 = 这个变体根本没人写样式，页面上就是"该有颜色的地方没颜色"——
 * 它既不溢出也不裁字，运行时探针看不见。
 */
const dynamicMiss = [];
for (const [prefix, where] of dynamicPrefixes) {
  const hit = [...resolved, ...styled].some((c) => c.startsWith(prefix));
  if (hit) continue;
  dynamicMiss.push({ prefix, files: [...where] });
}

missing.sort((a, b) => a.cls.localeCompare(b.cls));
dynamicMiss.sort((a, b) => a.prefix.localeCompare(b.prefix));
console.log(
  `扫描 ${files.length} 个文件：模板用了 ${usedIn.size} 个类名（含脚本里写死的），样式里出现过 ${styled.size} 个（含 SCSS 嵌套拼装）；动态拼接前缀 ${dynamicPrefixes.size} 个。\n`
);
if (verified.length) {
  console.log(`已核实「不需要自己的样式」的类：${verified.length} 个`);
  for (const v of verified) console.log(`  .${v.cls.padEnd(24)} ${v.why}`);
  console.log("");
}
if (!missing.length) {
  console.log("没有「用了但没样式」的交互类。");
} else {
  console.log(`「模板用了、样式里没有」的类：${missing.length} 个\n`);
  for (const m of missing) {
    console.log(
      `  .${m.cls.padEnd(34)} ${m.files.slice(0, 2).join(", ")}${m.files.length > 2 ? ` 等 ${m.files.length} 处` : ""}`
    );
  }
}
if (dynamicMiss.length) {
  console.log(`\n「动态拼出来的类名，样式里没有任何变体」：${dynamicMiss.length} 个\n`);
  for (const d of dynamicMiss) {
    console.log(`  .${d.prefix.padEnd(34)}+变量   ${d.files.slice(0, 2).join(", ")}`);
  }
} else {
  console.log("\n动态拼接的类名都找到了对应的变体样式。");
}

// CI 当红线用：有缺失就 exit 1。
// 不打印 `::error::` 太多行——超过 10 条时只说总数，逐条在日志里看。
const total = missing.length + dynamicMiss.length;
if (total) {
  if (process.env.GITHUB_ACTIONS) {
    console.log(
      `::error::有 ${total} 处「用了但没样式」：` +
        [...missing.map((m) => "." + m.cls), ...dynamicMiss.map((d) => "." + d.prefix + "…")].slice(0, 6).join("、") +
        (total > 6 ? ` 等 ${total} 处` : "")
    );
  }
  process.exit(1);
}
