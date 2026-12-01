-- V27：把 activity_logs 上两个"窄索引"换成带 created_at 的覆盖索引（v2.22.9）
--
-- 为什么改（都是量出来的，工具在 tools/bench-activity-scale.sql 与 tools/bench-activity-covering.sql）：
--
-- 1) 索引本身够用，问题在"排序键不在索引里"。
--    `idx_target (target_type, target_id)` 能定位到某个工作项的全部日志，但查询还要
--    `ORDER BY created_at DESC LIMIT 50`——created_at 不在索引里，优化器只能先把 406 行
--    （100 万行表上是 2020 行）全部回表取出来再排序。回表是随机的，于是：
--        任务详情「历史动态」  20 万行 10.4ms / 100 万行 248ms（冷缓冲池时 231ms / 1171ms）
--    `idx_user (user_id)` 更糟：`WHERE user_id = ? ORDER BY created_at DESC LIMIT 20`
--    优化器干脆放弃它，改成倒着扫 `idx_created_at` 边扫边过滤，命中的行还要回表：
--        审计页按操作人筛选    20 万行 153ms / 100 万行 211ms
--
-- 2) 把 created_at 放进索引末尾之后，两条查询都变成 "Covering index lookup ... (reverse)"，
--    不回表、不 filesort：
--        历史动态   20 万行 0.096ms / 100 万行 0.058ms
--        按操作人   20 万行 0.032ms / 100 万行 0.025ms
--    100 万行反而比 20 万行还快，是因为覆盖索引只读索引页，行数多寡几乎不影响前 50 行。
--
-- 3) 写侧没有变慢（交替三轮、各插 2000 行，tools/bench-activity-write-ab.sql）：
--        窄索引    72.0 / 69.9 / 75.4 ms
--        覆盖索引  65.6 / 67.2 / 59.0 ms
--    created_at 给每条索引项多 8 字节，远小于省掉的回表。
--
-- 索引条数保持 5 个不变（只是两个索引各加一列），不是"又加索引"。
-- 可回滚：把这两条按老定义重建即可（写在文件末尾的注释里）。

ALTER TABLE activity_logs DROP INDEX idx_target, ADD INDEX idx_target (target_type, target_id, created_at);
ALTER TABLE activity_logs DROP INDEX idx_user, ADD INDEX idx_user (user_id, created_at);

-- 回滚（手工执行）：
--   ALTER TABLE activity_logs DROP INDEX idx_target, ADD INDEX idx_target (target_type, target_id);
--   ALTER TABLE activity_logs DROP INDEX idx_user, ADD INDEX idx_user (user_id);
