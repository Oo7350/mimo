CREATE TABLE IF NOT EXISTS report_actions (
    report_id BIGINT NOT NULL,
    topic_code VARCHAR(32) NOT NULL,
    issue_id BIGINT NOT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (report_id, topic_code),
    UNIQUE KEY uk_report_action_issue (issue_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
