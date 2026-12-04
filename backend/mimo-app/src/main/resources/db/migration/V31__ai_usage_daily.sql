-- AI 每日用量：从"进程内存里的一个计数器"改成一张表（v2.22.15）
--
-- 为什么必须落库：原来是 `AiService` 里的 `ConcurrentHashMap<userId, used>`。
-- 单进程时它是个够用的限额；一部署两个实例就变成**各算一份**：
--   用户实际能用 2 倍额度，`GET /api/ai/usage` 还会按"你问的是哪个实例"给出不同的剩余次数
--   （两台机器说不同的话，界面上那个数字就是假的）；进程重启更是直接清零。
--
-- 表结构：一人一天一行，(user_id, usage_date) 唯一；取用量走 used 自增，
-- 所以两台机器并发送达时由唯一键决定只有一个插入者，另一个走更新分支，不会各自累加。
CREATE TABLE IF NOT EXISTS ai_usage_daily (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    user_id     BIGINT       NOT NULL COMMENT '用户 id',
    usage_date  DATE         NOT NULL COMMENT '用量归属日（服务器本地日期）',
    used        INT          NOT NULL DEFAULT 0 COMMENT '当天已用次数',
    created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_ai_usage_user_date (user_id, usage_date)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci COMMENT = 'AI 每日调用计数（跨实例共享，重启不清零）';
