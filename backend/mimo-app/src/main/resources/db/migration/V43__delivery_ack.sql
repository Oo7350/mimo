-- 旧记录保留空值。已读不等于明确承诺跟进，历史验收轮次不推断。
ALTER TABLE notifications ADD COLUMN acknowledged_at DATETIME DEFAULT NULL;
ALTER TABLE notifications ADD COLUMN reminder_review_id BIGINT DEFAULT NULL;
