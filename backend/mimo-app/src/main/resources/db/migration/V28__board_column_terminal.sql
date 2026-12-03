-- V28: 看板列加上「终态」显式标记（v2.22.13，BUG-171）
--
-- 背景：在这之前，"这一列是不是完成列"全靠**列名**里有没有 `完成 / done / 关闭 / closed`
-- （`com.mimo.util.BoardColumnRules#isTerminalName`）。这带来两个说不通的地方：
--
--   1. 改名会悄悄改口径：把「已完成」改成「已发布」，历史卡片第二天起就不算完成了，
--      燃尽图/趋势图当天断崖；反过来把「待办」改成「待办完成确认」，卡片一拖进去就变成 DONE
--      并触发验收门禁。改个名字却改了统计与流程，这是 bug，不是特性。
--   2. 多终态做不到：「已完成」和「已上线」想并列，名字里只要不含那几个词就不算完成；
--      而绕过去（把列名写成"已完成/已上线"）又让两种终态揉成一列，看板上分不开。
--
-- 做法：把"是不是终态"变成列上的一格数据，名字只当兜底。
--   is_terminal = 1  显式终态（拖进去即算完成）
--   is_terminal = 0  显式非终态
--   is_terminal = NULL  没有标记，按列名推断（只该出现在"刚刚被别处插进来的新行"上）
--
-- 老数据按**原来的规则**回填一次，所以升级当天行为完全不变：
-- 之前算完成的列仍然算完成，之前不算的仍然不算。区别是从此以后改名字不再改变口径。
ALTER TABLE `board_columns`
    ADD COLUMN `is_terminal` TINYINT NULL DEFAULT NULL
        COMMENT '是否终态列：1=是（拖进去就算完成），0=否，NULL=按列名兜底' AFTER `color`;

UPDATE `board_columns`
SET `is_terminal` = 1
WHERE `is_terminal` IS NULL
  AND (name LIKE '%完成%' OR LOWER(name) LIKE '%done%'
    OR name LIKE '%关闭%' OR LOWER(name) LIKE '%closed%');

UPDATE `board_columns`
SET `is_terminal` = 0
WHERE `is_terminal` IS NULL;
