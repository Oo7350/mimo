-- 清掉基准/临时脚本留在库里的 tmp_* 表（v2.22.23）
--
-- 为什么需要它：`tools/bench-*.sql` 为了反复 EXPLAIN 会 `CREATE TABLE tmp_xxx LIKE ...`，
-- 结尾那句 DROP 是注释掉的。这些表不属于应用，但**备份会把它们一起带走**——
-- v2.22.23 的备份演练就是这么发现本地库里躺着 4 张 tmp_*（44 张表 vs 文档写的 40 张）。
--
-- 用法（PowerShell 不支持 `<` 重定向，所以走 cmd）：
--   cmd /c "set MYSQL_PWD=***&& mysql -u*** 库名 < tools\bench-cleanup.sql"
--
-- 只删 `tmp_` 开头的表，应用表一张都不碰；末尾会复查，必须是 0。
-- （第一版想用 GROUP_CONCAT 拼一句多语句再 PREPARE，MySQL 的 PREPARE 只吃单条语句，
--   直接 1064；改成游标逐张删。）

-- 先看看有哪些（留个证据在输出里）
SELECT table_name AS 临时表, table_rows AS 大约行数
  FROM information_schema.tables
 WHERE table_schema = DATABASE() AND table_name LIKE 'tmp\_%'
 ORDER BY table_name;

DROP PROCEDURE IF EXISTS mimo_drop_tmp_tables;

DELIMITER //
CREATE PROCEDURE mimo_drop_tmp_tables()
BEGIN
  DECLARE done INT DEFAULT 0;
  DECLARE tname VARCHAR(64);
  DECLARE cur CURSOR FOR
    SELECT table_name FROM information_schema.tables
     WHERE table_schema = DATABASE() AND table_name LIKE 'tmp\_%';
  DECLARE CONTINUE HANDLER FOR NOT FOUND SET done = 1;

  OPEN cur;
  read_loop: LOOP
    FETCH cur INTO tname;
    IF done THEN
      LEAVE read_loop;
    END IF;
    SET @s = CONCAT('DROP TABLE IF EXISTS `', tname, '`');
    PREPARE st FROM @s;
    EXECUTE st;
    DEALLOCATE PREPARE st;
  END LOOP;
  CLOSE cur;
END //
DELIMITER ;

CALL mimo_drop_tmp_tables();
DROP PROCEDURE mimo_drop_tmp_tables;

-- 复查：必须是 0
SELECT COUNT(*) AS 剩余临时表
  FROM information_schema.tables
 WHERE table_schema = DATABASE() AND table_name LIKE 'tmp\_%';
