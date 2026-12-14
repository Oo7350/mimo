-- v2.22.45（BUG-246）：彻底删除以前只删行，附件文件留在 uploads/ 里越攒越多。
-- 现在 purge 会顺手删磁盘文件，台账要把"顺手删了几个"记下来 —— 否则用户/运维在台账上
-- 只看到"从属记录 N 条"，不知道磁盘上到底清没清。
ALTER TABLE recycle_purge_ledger
    ADD COLUMN removed_files INT NOT NULL DEFAULT 0 COMMENT '那次彻底删除从磁盘上删掉的附件文件个数' AFTER removed_related;
