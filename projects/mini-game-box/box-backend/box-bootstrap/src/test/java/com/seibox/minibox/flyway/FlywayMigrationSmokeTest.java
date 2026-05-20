package com.seibox.minibox.flyway;

import static org.assertj.core.api.Assertions.assertThat;

import com.seibox.minibox.EmbeddedPostgresTestSupport;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest
class FlywayMigrationSmokeTest extends EmbeddedPostgresTestSupport {

    @Autowired
    private DataSource dataSource;

    @Test
    void shouldLoadMigrationSchemaAndSeedCoreGameData() {
        JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);

        Integer gameCount = jdbcTemplate.queryForObject("select count(*) from mini_game", Integer.class);
        Integer userCount = jdbcTemplate.queryForObject("select count(*) from mini_user", Integer.class);

        assertThat(gameCount).isNotNull();
        assertThat(gameCount).isGreaterThanOrEqualTo(2);
        assertThat(userCount).isNotNull();
        assertThat(userCount).isGreaterThanOrEqualTo(1);
    }
}
