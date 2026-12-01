-- tools/archive-activity-logs.sql —— 活动日志归档（v2.22.9 决策落地）
--
-- 先看结论（数字来自 tools/bench-activity-scale.sql 与 tools/bench-activity-covering.sql）：
--   * 六条真实读查询在 20 万 / 100 万行下都不随行数线性变慢——**瓶颈不在"表有多大"**，
--     而在"排序键有没有进索引"。V27 把 created_at 放进 idx_target / idx_user 之后，
--     历史上动态从 248ms（100 万行）掉到 0.058ms。
--   * 唯一随行数线性涨的是"按时间切老数据"这条扫描本身：
--         20 万行 55ms ／ 100 万行 181ms（都走 idx_created_at 的范围扫描）
--     它也正是归档要用的那条。所以归档不是"让查询变快"的手段，而是**控制备份/DDL/磁盘**的手段。
--
-- 因此决定（写进 AGENTS.md 决策表）：
--   1. 现在**不归档**：本地量级 1 万行上下，归档只会让人怀疑"审计页怎么少了一半"。
--   2. 触发条件：activity_logs 行数 > 500 万，或"按保留期切老数据"那条扫描 > 500ms。
--   3. 真要归档时用这个脚本，一次只动一个保留窗口，分批删（每批 5000 行），
--      数据进 activity_logs_archive（同结构），**不是删除**——需要时能查、能回灌。
--
-- 跑法：
--   mysql -umimo -pmimo123 mimo -e "SET @keep_months := 12; SET @batch := 5000; SOURCE tools/archive-activity-logs.sql"
-- 或直接改下面的 @keep_months 再 source。
-- 先看会发生什么（不写库）：
--   mysql -umimo -pmimo123 mimo -e "SET @dry_run := 1; SOURCE tools/archive-activity-logs.sql"

-- ---------- 参数 ----------
SET @keep_months := IFNULL(@keep_months, 12); -- 保留最近 N 个月
SET @batch := IFNULL(@batch, 5000);           -- 每批搬多少行
SET @dry_run := IFNULL(@dry_run, 0);          -- 1 = 只报告不搬

SET @cutoff := DATE_SUB(DATE_FORMAT(NOW(), '%Y-%m-01'), INTERVAL @keep_months MONTH);

SELECT '=== 归档参数 ===' AS 说明;
SELECT @keep_months AS 保留月数, @cutoff AS 边界时间, @batch AS 每批行数, @dry_run AS 试运行;

SELECT '=== 现在有多少 ===' AS 说明;
SELECT COUNT(*) AS 总行数,
       SUM(created_at < @cutoff) AS 待归档行数,
       MIN(created_at) AS 最早一行,
       MAX(created_at) AS 最新一行
FROM activity_logs;

-- ---------- 建归档表（第一次才建） ----------
CREATE TABLE IF NOT EXISTS activity_logs_archive LIKE activity_logs;

-- ---------- 分批搬（用存储过程是为了能循环；跑完就删） ----------
DROP PROCEDURE IF EXISTS mimo_archive_activity_logs;
DELIMITER //
CREATE PROCEDURE mimo_archive_activity_logs()
BEGIN
  -- LIMIT 不接受用户变量（@x），只接受存储程序里的局部变量，所以先搬进局部变量（第一版就栽在这里）
  DECLARE v_batch INT DEFAULT 5000;
  DECLARE v_cutoff DATETIME;
  DECLARE moved BIGINT DEFAULT 0;
  DECLARE this_batch BIGINT DEFAULT 0;
  DECLARE batch_total BIGINT DEFAULT 0;

  SET v_batch = @batch;
  SET v_cutoff = @cutoff;

  IF @dry_run = 1 THEN
    SELECT '试运行：不写库，只报告上面那个「待归档行数」' AS 结果;
  ELSE
    REPEAT
      START TRANSACTION;
        -- 先搬进归档表（按 id 定位，复制全部列）
        INSERT INTO activity_logs_archive
        SELECT * FROM activity_logs
        WHERE created_at < v_cutoff
        ORDER BY id
        LIMIT v_batch;
        SET this_batch = ROW_COUNT();

        -- 再按同一批 id 从原表删掉：
        -- 用「归档表里刚搬走的最大 id」定位不安全（并发写入会插新行），
        -- 所以按 created_at < 边界 + 同样的 ORDER BY id LIMIT 再删一次。
        DELETE FROM activity_logs
        WHERE created_at < v_cutoff
        ORDER BY id
        LIMIT v_batch;

        SET moved = moved + this_batch;
      COMMIT;
      SET batch_total = batch_total + 1;
      -- 每批打一行，长任务能看着进度跑
      SELECT CONCAT('第 ', batch_total, ' 批：搬走 ', this_batch, ' 行，累计 ', moved, ' 行') AS 进度;
    UNTIL this_batch = 0 END REPEAT;

    SELECT CONCAT('完成：共搬走 ', moved, ' 行到 activity_logs_archive') AS 结果;
  END IF;
END //
DELIMITER ;

CALL mimo_archive_activity_logs();
DROP PROCEDURE mimo_archive_activity_logs;

SELECT '=== 归档后 ===' AS 说明;
SELECT (SELECT COUNT(*) FROM activity_logs) AS 主表行数,
       (SELECT COUNT(*) FROM activity_logs_archive) AS 归档表行数;

SELECT '=== 想回灌某段时间（手工，按需改）===
  INSERT INTO activity_logs SELECT * FROM activity_logs_archive
   WHERE created_at >= ''2025-01-01'' AND created_at < ''2025-02-01''
     AND id NOT IN (SELECT id FROM activity_logs);
' AS 提示;
