#!/usr/bin/env node
/**
 * 备份 / 恢复演练（v2.22.23）
 *
 * 为什么有它：文档里从来没有一条"备份真的能恢复"的证据。出事那天才第一次跑 mysqldump，
 * 就是拿生产库练手。这个脚本把"演练"变成一条命令：
 *
 *   1. 用 mysqldump 导出源库（`--single-transaction`：不锁表、不打断在线写入）
 *   2. 在**目标服务器**上建一个临时库（`mimo_rehearse_<时间戳>`），把 dump 灌进去
 *   3. 逐表比对：表数 / 每张表行数 / 列数 / 索引数（schema 与数据都要对得上）
 *   4. 打印一张对照表，任何一处不一致就以非 0 退出
 *   5. 除非加 `--keep`，临时库一律删掉——**演练不许在目标库上留东西**
 *
 * 目标服务器可以和源库是同一台（默认），也可以是另一台/另一个实例——
 * 真正的事故场景就是"备份灌进一台全新的 MySQL"。
 *
 * 用法：
 *   node tools/backup-rehearse.mjs                          # 同机演练（要能建库的账号）
 *   MIMO_DB_ADMIN_USER=root MIMO_DB_ADMIN_PASSWORD=*** node tools/backup-rehearse.mjs
 *   MIMO_TARGET_DB_PORT=3399 MIMO_TARGET_DB_USER=root node tools/backup-rehearse.mjs
 *   node tools/backup-rehearse.mjs --keep                    # 留着临时库自己进去看
 *   node tools/backup-rehearse.mjs --dump D:\tmp\a.sql       # 把 dump 也存一份
 *
 * 环境变量（源库）：
 *   MIMO_DB_HOST(127.0.0.1) / MIMO_DB_PORT(3306) / MIMO_DB_USER(mimo) /
 *   MIMO_DB_PASSWORD(空) / MIMO_DB_NAME(mimo) / MYSQL_BIN_DIR(走 PATH)
 * 环境变量（目标库，默认与源库同机；账号默认 MIMO_DB_ADMIN_USER 或源库账号）：
 *   MIMO_TARGET_DB_HOST / MIMO_TARGET_DB_PORT / MIMO_TARGET_DB_USER / MIMO_TARGET_DB_PASSWORD
 *   MIMO_DB_ADMIN_USER / MIMO_DB_ADMIN_PASSWORD（只用来建/删临时库）
 *
 * 只读源库：全程只有 SELECT 和 mysqldump；写操作只发生在目标服务器的临时库上。
 */
import { execFileSync } from "node:child_process";
import { existsSync, mkdtempSync, readFileSync, statSync, rmSync } from "node:fs";
import { tmpdir } from "node:os";
import path from "node:path";

const env = process.env;
const BIN = env.MYSQL_BIN_DIR || "";

const SOURCE = {
  host: env.MIMO_DB_HOST || "127.0.0.1",
  port: env.MIMO_DB_PORT || "3306",
  user: env.MIMO_DB_USER || "mimo",
  password: env.MIMO_DB_PASSWORD || "",
  db: env.MIMO_DB_NAME || "mimo",
};
/**
 * 目标库的连接：只要显式指了目标（HOST/PORT/USER 任一个），口令就**不继承源库**——
 * 另一台服务器的 root 和源库应用账号的口令当然不一样。
 * （第一版这里写成"没设 TARGET_DB_HOST 就继承源库口令"，结果只改 PORT/USER 时
 *   拿着源库口令去连另一台，报 `Access denied for user 'root'@'localhost' (using password: YES)`。）
 */
const targetExplicit = Boolean(env.MIMO_TARGET_DB_HOST || env.MIMO_TARGET_DB_PORT || env.MIMO_TARGET_DB_USER);
const TARGET = {
  host: env.MIMO_TARGET_DB_HOST || SOURCE.host,
  port: env.MIMO_TARGET_DB_PORT || SOURCE.port,
  user: env.MIMO_TARGET_DB_USER || env.MIMO_DB_ADMIN_USER || SOURCE.user,
  password: env.MIMO_TARGET_DB_PASSWORD ?? env.MIMO_DB_ADMIN_PASSWORD ?? (targetExplicit ? "" : SOURCE.password),
};

const args = process.argv.slice(2);
const KEEP = args.includes("--keep");
const dumpArgIdx = args.indexOf("--dump");
const DUMP_PATH = dumpArgIdx >= 0 ? args[dumpArgIdx + 1] : null;

const STAMP = new Date().toISOString().replace(/[-:T]/g, "").slice(0, 14);
const SCRATCH = `mimo_rehearse_${STAMP}`;

/**
 * 找可执行文件：Windows 上 mysql/mysqldump 带 .exe，Linux/macOS 不带。
 * 指定了 MYSQL_BIN_DIR 就拼目录，没指定就走 PATH（名字原样交给系统）。
 * （第一版这里写成 `path.join(BIN, "")` + 拼名字，拼出 `...\binmysql` → ENOENT。）
 */
const exe = (name) => {
  const candidates = process.platform === "win32" ? [`${name}.exe`, name] : [name];
  for (const c of candidates) {
    if (!BIN) return c;
    const full = path.join(BIN, c);
    if (existsSync(full)) return full;
  }
  return path.join(BIN, candidates[0]);
};

function run(conn, bin, cliArgs, { input } = {}) {
  try {
    return execFileSync(exe(bin), cliArgs, {
      encoding: "utf8",
      input,
      maxBuffer: 512 * 1024 * 1024,
      env: { ...env, MYSQL_PWD: conn.password },
      stdio: ["pipe", "pipe", "pipe"],
    });
  } catch (e) {
    const msg = String(e.stderr || e.message || "").trim().split("\n")[0];
    // 建库被拒是最常见的一次失败：应用账号按最小权限只有自己那个库，不能建 schema
    if (/ERROR 1044|Access denied.*CREATE/i.test(msg)) {
      throw new Error(
        `${bin} 建/删临时库被拒：${msg}\n` +
          `  演练要在目标服务器上建一个临时库，所以需要一个能建库的账号（例如 DBA 或 root），\n` +
          `  用 MIMO_DB_ADMIN_USER / MIMO_DB_ADMIN_PASSWORD 指给它；应用账号按最小权限不该有这个权利。`
      );
    }
    throw new Error(`${bin} 失败：${msg}`);
  }
}

/** 一行一个值，tab 分隔，方便拆 */
const q = (conn, db, sql) =>
  run(conn, "mysql", [
    "-h", conn.host, "-P", conn.port, "-u", conn.user,
    "-N", "-B", "--default-character-set=utf8mb4", db, "-e", sql,
  ]);

const tables = (conn, db) =>
  q(
    conn,
    db,
    `SELECT table_name FROM information_schema.tables WHERE table_schema='${db}' AND table_type='BASE TABLE' ORDER BY table_name`
  )
    .trim()
    .split("\n")
    .filter(Boolean);

/** 每张表的列数 / 索引数一次问完，行数逐表 COUNT(*)（比 information_schema 的估算诚实） */
function shape(conn, db) {
  const rows = q(
    conn,
    db,
    `SELECT t.table_name,
            (SELECT COUNT(*) FROM information_schema.columns c WHERE c.table_schema=t.table_schema AND c.table_name=t.table_name),
            (SELECT COUNT(DISTINCT index_name) FROM information_schema.statistics s WHERE s.table_schema=t.table_schema AND s.table_name=t.table_name)
       FROM information_schema.tables t
      WHERE t.table_schema='${db}' AND t.table_type='BASE TABLE'
      ORDER BY t.table_name`
  )
    .trim()
    .split("\n")
    .filter(Boolean)
    .map((line) => {
      const [name, cols, idx] = line.split("\t");
      return { name, cols: Number(cols), idx: Number(idx) };
    });
  for (const t of rows) {
    t.rows = Number(q(conn, db, `SELECT COUNT(*) FROM \`${db}\`.\`${t.name}\``).trim() || 0);
  }
  return rows;
}

function human(bytes) {
  if (bytes < 1024) return `${bytes} B`;
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`;
  return `${(bytes / 1024 / 1024).toFixed(2)} MB`;
}

const workDir = mkdtempSync(path.join(tmpdir(), "mimo-rehearse-"));
const dumpFile = DUMP_PATH || path.join(workDir, "mimo-dump.sql");
let scratchCreated = false;

try {
  console.log(`== 备份 / 恢复演练 ==`);
  console.log(`源库：${SOURCE.user}@${SOURCE.host}:${SOURCE.port}/${SOURCE.db}`);
  console.log(
    `目标：${TARGET.user}@${TARGET.host}:${TARGET.port}  临时库：${SCRATCH}` +
      (TARGET.host === SOURCE.host && TARGET.port === SOURCE.port ? "（与源库同一台）" : "（另一台/另一个实例）")
  );

  // ---- 0. 先确认连得上，别导出一个 0 字节的"备份"还以为成功了 ----
  console.log(`源服务端版本：${q(SOURCE, SOURCE.db, "SELECT VERSION()").trim()}`);
  const srcTables = tables(SOURCE, SOURCE.db);
  if (!srcTables.length) throw new Error(`源库 ${SOURCE.db} 里一张表都没有，先确认 MIMO_DB_NAME`);

  // 基准脚本会留下 tmp_* 表（结尾那句 DROP 是注释掉的）。它们不属于应用，
  // 但备份会把它们一起带走 —— 演练至少要说出来，别让"备份里有 44 张表"变成谜。
  const junkTables = srcTables.filter((n) => /^tmp_/i.test(n));
  if (junkTables.length) {
    console.log(
      `⚠ 源库里还有 ${junkTables.length} 张 tmp_* 临时表（${junkTables.join(", ")}），` +
        `备份会把它们一起带走；跑 tools/bench-cleanup.sql 清掉再演练更干净`
    );
  }

  // ---- 1. 导出 ----
  const t0 = Date.now();
  run(SOURCE, "mysqldump", [
    "-h", SOURCE.host, "-P", SOURCE.port, "-u", SOURCE.user,
    "--single-transaction",      // 不锁表：在线服务不用停
    "--routines", "--triggers",  // 存储过程/触发器也带走，否则恢复出来的库行为不一样
    "--default-character-set=utf8mb4",
    "--set-gtid-purged=OFF",     // 有 GTID 的环境不加这句，恢复会因 @@GLOBAL.GTID_PURGED 报错
    "--databases", SOURCE.db,
    "--result-file", dumpFile,
  ]);
  const dumpBytes = statSync(dumpFile).size;
  const dumpMs = Date.now() - t0;
  if (dumpBytes < 1024) throw new Error(`dump 只有 ${dumpBytes} 字节，明显不对（库是空的？）`);
  console.log(`导出：${human(dumpBytes)}，${dumpMs} ms → ${DUMP_PATH ? dumpFile : "（临时文件）"}`);

  // ---- 2. 在目标服务器上建临时库并灌进去 ----
  const base = ["-h", TARGET.host, "-P", TARGET.port, "-u", TARGET.user];
  run(TARGET, "mysql", [...base, "-e", `DROP DATABASE IF EXISTS \`${SCRATCH}\``]);
  run(TARGET, "mysql", [...base, "-e", `CREATE DATABASE \`${SCRATCH}\` CHARACTER SET utf8mb4`]);
  scratchCreated = true;

  const t1 = Date.now();
  // dump 里带 `CREATE DATABASE ... \`mimo\`` 和 `USE \`mimo\``，灌进临时库时要把整库名换掉。
  // 只替换反引号包起来的整库名，避免误伤表名/数据里出现的同名字符串。
  const dumpSql = readFileSync(dumpFile, "utf8").split(`\`${SOURCE.db}\``).join(`\`${SCRATCH}\``);
  run(TARGET, "mysql", [...base, SCRATCH], { input: dumpSql });
  const restoreMs = Date.now() - t1;
  console.log(`还原：${restoreMs} ms`);

  // ---- 3. 逐表比对 ----
  const src = shape(SOURCE, SOURCE.db);
  const dst = shape(TARGET, SCRATCH);
  const srcMap = new Map(src.map((t) => [t.name, t]));
  const dstMap = new Map(dst.map((t) => [t.name, t]));

  const problems = [];
  for (const t of src) {
    const d = dstMap.get(t.name);
    if (!d) {
      problems.push(`${t.name}: 恢复后不存在`);
      continue;
    }
    if (d.rows !== t.rows) problems.push(`${t.name}: 行数 ${t.rows} → ${d.rows}`);
    if (d.cols !== t.cols) problems.push(`${t.name}: 列数 ${t.cols} → ${d.cols}`);
    if (d.idx !== t.idx) problems.push(`${t.name}: 索引数 ${t.idx} → ${d.idx}`);
  }
  for (const t of dst) if (!srcMap.has(t.name)) problems.push(`${t.name}: 源库没有这张表，恢复后却出现了`);

  const srcRows = src.reduce((s, t) => s + t.rows, 0);
  const dstRows = dst.reduce((s, t) => s + t.rows, 0);

  console.log(`\n表数：源 ${src.length} → 恢复 ${dst.length}`);
  console.log(`总行数：源 ${srcRows} → 恢复 ${dstRows}`);
  console.log(`\n${"表".padEnd(34)}${"行数".padStart(9)}${"列".padStart(5)}${"索引".padStart(6)}  一致`);
  for (const t of src) {
    const d = dstMap.get(t.name);
    const ok = d && d.rows === t.rows && d.cols === t.cols && d.idx === t.idx;
    console.log(
      `${t.name.padEnd(34)}${String(t.rows).padStart(9)}${String(t.cols).padStart(5)}${String(t.idx).padStart(6)}  ${ok ? "✓" : "✗"}`
    );
  }

  if (problems.length) {
    console.log(`\n=== 恢复出来的库和源库不一致（${problems.length} 处）===`);
    for (const p of problems) console.log(` - ${p}`);
    process.exitCode = 1;
  } else {
    console.log(
      `\n=== 演练通过：${src.length} 张表、${srcRows} 行，schema 与索引全部一致` +
        `（dump ${human(dumpBytes)}，导出 ${dumpMs} ms，还原 ${restoreMs} ms）===`
    );
  }
} catch (e) {
  console.error(`\n演练失败：${e.message}`);
  process.exitCode = 1;
} finally {
  if (scratchCreated && !KEEP) {
    try {
      run(TARGET, "mysql", [
        "-h", TARGET.host, "-P", TARGET.port, "-u", TARGET.user,
        "-e", `DROP DATABASE IF EXISTS \`${SCRATCH}\``,
      ]);
      console.log(`（临时库 ${SCRATCH} 已删除）`);
    } catch (e) {
      console.error(`临时库 ${SCRATCH} 没删掉，手动清一下：${e.message}`);
    }
  } else if (scratchCreated) {
    console.log(`（--keep：临时库 ${SCRATCH} 留着，看完记得删）`);
  }
  if (!DUMP_PATH) rmSync(workDir, { recursive: true, force: true });
}
