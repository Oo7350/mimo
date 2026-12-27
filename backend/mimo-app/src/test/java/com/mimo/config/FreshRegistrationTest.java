package com.mimo.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** 仅在一次性 MySQL 上运行。两个库事先建空，mimo 留作检测迁移串库的对照。 */
@EnabledIfEnvironmentVariable(named = "MIMO_TEST_MYSQL_PORT", matches = "[0-9]+")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=jdbc:mysql://127.0.0.1:${MIMO_TEST_MYSQL_PORT}/mimo_registration_test?serverTimezone=Asia/Shanghai&useSSL=false&allowPublicKeyRetrieval=true",
        "mimo.bootstrap.admin-username=admin",
        "mimo.bootstrap.admin-password=fixturePassword",
        "mimo.realtime.store=memory",
        "jwt.secret=mimo-local-registration-test-only-1234567890abcdef"
})
class FreshRegistrationTest {
    @Autowired JdbcTemplate db;
    @Autowired TestRestTemplate http;

    private int count(String sql) {
        return db.queryForObject(sql, Integer.class);
    }

    private int register(String name) {
        return http.postForEntity("/api/auth/register", Map.of("username", name,
                "email", name + "@mimo.local", "password", "fixturePassword"), String.class)
                .getStatusCodeValue();
    }

    @Test
    void staysInConfiguredDatabase() {
        assertThat(db.queryForObject("SELECT DATABASE()", String.class)).isEqualTo("mimo_registration_test");
        assertThat(count("SELECT COUNT(*) FROM information_schema.tables WHERE table_schema='mimo'")).isZero();
        assertThat(count("SELECT COUNT(*) FROM information_schema.tables WHERE table_schema='mimo_registration_test' "
                + "AND table_name IN ('calendar_events','work_logs','users','user_levels')")).isEqualTo(4);
    }

    @Test
    void firstRegistrationsAndRollback() {
        assertThat(count("SELECT COUNT(*) FROM users")).isEqualTo(1);
        assertThat(count("SELECT COUNT(*) FROM user_levels")).isEqualTo(1);
        assertThat(register("firstMember")).isEqualTo(200);
        // 模拟曾经跑过旧 V5、3 号用户尚未注册的库。
        db.update("INSERT INTO user_levels(user_id,level,level_name) VALUES (3,1,'L1')");
        assertThat(register("secondMember")).isEqualTo(200);
        assertThat(count("SELECT COUNT(*) FROM users u JOIN user_levels l ON u.id=l.user_id "
                + "WHERE u.id IN (2,3) AND l.level=1")).isEqualTo(2);
        assertThat(register("firstMember")).isEqualTo(409);

        // 只在专用测试库中临时拒绝下一条铭牌，不需要触发器或修改实例级配置。
        assertThat(db.queryForObject("SELECT DATABASE()", String.class)).isEqualTo("mimo_registration_test");
        db.execute("ALTER TABLE user_levels ADD CONSTRAINT fail_badge CHECK (user_id < 4)");
        try {
            assertThat(register("retryMember")).isEqualTo(500);
            assertThat(count("SELECT COUNT(*) FROM users WHERE username='retryMember'")).isZero();
        } finally {
            db.execute("ALTER TABLE user_levels DROP CHECK fail_badge");
        }
        assertThat(register("retryMember")).isEqualTo(200);
        assertThat(count("SELECT COUNT(*) FROM users u JOIN user_levels l ON u.id=l.user_id "
                + "WHERE u.username='retryMember' AND l.level=1")).isEqualTo(1);
    }
}
