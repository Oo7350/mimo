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
 * 跑法：node tools/check-unstyled.mjs [根目录] [--all]
 *   --all  连"不像控件"的类也报（默认只看 btn/tab/chip/filter/panel 这类）
 */
import fs from "node:fs";
import path from "node:path";

const args = process.argv.slice(2);
const SHOW_ALL = args.includes("--all");
const ROOT = path.resolve(args.find((a) => !a.startsWith("--")) || ".");
const SRC = path.join(ROOT, "frontend", "src");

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

// ② 样式里作为选择器出现过的类名（含 `&__x` / `&--x` 的拼装结果）
const styled = new Set();
const nestedByFile = []; // { file, bases:Set<string>, suffixes:Set<string> }

for (const { file, text } of styles) {
  const bases = new Set();
  const suffixes = new Set();
  for (const m of text.matchAll(/\.([a-zA-Z][\w-]*)/g)) {
    styled.add(m[1]);
    bases.add(m[1]);
  }
  for (const m of text.matchAll(/&(__|--)([\w-]+)/g)) suffixes.add(m[1] + m[2]);
  nestedByFile.push({ file, bases, suffixes });
}

const styledByNesting = (cls) => {
  const at = cls.indexOf("__");
  const dash = cls.indexOf("--");
  const cut = at >= 0 ? at : dash >= 0 ? dash : -1;
  if (cut <= 0) return false;
  const base = cls.slice(0, cut);
  const suffix = cls.slice(cut);
  return nestedByFile.some((n) => n.bases.has(base) && n.suffixes.has(suffix.replace(/^__/, "__").replace(/^--/, "--")));
};

/**
 * 一个类算"有样式"，只要它自己或它的**主干**有样式。
 * 为什么：`&__overview-num { &--bug { … } }` 这种两层嵌套在样式文本里只出现 `&__overview-num` 和 `&--bug`，
 * 拼出来的 `board__overview-num--bug` 谁也匹配不到——不这么削的话，报出来的全是这种假阳性
 * （第一版 194 个里有 150 个，第二版还剩 20 多个）。
 * 代价是"父子同名不同源"时会漏报，所以它只用来**发现**问题，不当红线。
 */
const isStyled = (cls) => {
  const candidates = [cls];
  let cur = cls;
  let m;
  while ((m = cur.match(/^(.+)--[\w-]+$/))) {
    cur = m[1];
    candidates.push(cur);
  }
  while ((m = cur.match(/^(.+)__[\w-]+$/))) {
    cur = m[1];
    candidates.push(cur);
  }
  return candidates.some((c) => styled.has(c) || styledByNesting(c));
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

missing.sort((a, b) => a.cls.localeCompare(b.cls));
console.log(
  `扫描 ${files.length} 个文件：模板用了 ${usedIn.size} 个类名，样式里出现过 ${styled.size} 个（含 SCSS 嵌套拼装）。\n`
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

// CI 当红线用：有缺失就 exit 1。
// 不打印 `::error::` 太多行——超过 10 条时只说总数，逐条在日志里看。
if (missing.length) {
  if (process.env.GITHUB_ACTIONS) {
    console.log(
      `::error::有 ${missing.length} 个交互类「用了但没样式」：` +
        missing.slice(0, 6).map((m) => "." + m.cls).join("、") +
        (missing.length > 6 ? ` 等 ${missing.length} 个` : "")
    );
  }
  process.exit(1);
}
