-- v2.22.40（BUG-235）：把"从来没被写过 is_terminal"的看板列按同一套规则补齐。
--
-- 背景：V28 给**当时已存在**的列回填过一次；但之后新建的项目走的是
-- `ProjectService#createDefaultColumns` / `DemoDataService`，那两处根本没写这个字段
-- （只有手建列和工作流投影会写）。于是库里不断长出 is_terminal = NULL 的列：
-- 看板读的时候靠着 `BoardColumnRules` 的"列名兜底"看着一切正常，
-- 而**任何直接按字段判定的地方**（统计 / 交接 / 迭代收场）都会得到相反结论 ——
-- 实测：模板项目里「已完成」列上的卡被交接当成"还没做完"，转给了别人。
--
-- 规则与 `BoardColumnRules#isTerminalName` 完全一致：名字里含 完成 / done / 关闭 / closed
-- 算终态，其余算非终态。回填之后库里不再有 NULL，兜底只留给"别处刚插进来的新行"。

UPDATE `board_columns`
SET `is_terminal` = 1
WHERE `is_terminal` IS NULL
  AND (
    `name` LIKE '%完成%' OR LOWER(`name`) LIKE '%done%'
    OR `name` LIKE '%关闭%' OR LOWER(`name`) LIKE '%closed%'
  );

UPDATE `board_columns`
SET `is_terminal` = 0
WHERE `is_terminal` IS NULL;
