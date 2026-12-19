package com.deepquantica.restaurant.support;

import com.deepquantica.restaurant.security.AuthenticatedUser;
import com.deepquantica.restaurant.security.JwtService;
import com.deepquantica.restaurant.user.AppUser;
import com.deepquantica.restaurant.user.AppUserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;

import java.math.BigDecimal;

/**
 * Base for integration tests: one real PostgreSQL container for the whole test run
 * (Flyway schema + dev seed data), MockMvc with the real security filter chain,
 * and a scripted fake AI provider.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"dev", "test"})
@Import(AbstractIntegrationTest.FakeAiConfig.class)
public abstract class AbstractIntegrationTest {

    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    static {
        POSTGRES.start();
    }

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @TestConfiguration
    public static class FakeAiConfig {
        @Bean
        @Primary
        public FakeAiProvider fakeAiProvider() {
            return new FakeAiProvider();
        }
    }

    @Autowired
    protected JdbcTemplate jdbc;
    @Autowired
    protected AppUserRepository userRepository;
    @Autowired
    protected JwtService jwtService;
    @Autowired
    protected MockMvc mvc;
    @Autowired
    protected ObjectMapper objectMapper;

    protected AppUser appUser(String username) {
        return userRepository.findByUsername(username).orElseThrow();
    }

    protected AuthenticatedUser user(String username) {
        return AuthenticatedUser.from(appUser(username));
    }

    protected String bearer(String username) {
        return "Bearer " + jwtService.generateToken(appUser(username));
    }

    protected Long branchId(String code) {
        return jdbc.queryForObject("SELECT id FROM branch WHERE code = ?", Long.class, code);
    }

    protected Long menuItemId(String branchCode, String name) {
        return jdbc.queryForObject("""
                SELECT m.id FROM menu_item m JOIN branch b ON b.id = m.branch_id
                WHERE b.code = ? AND m.normalized_name = lower(?)""", Long.class, branchCode, name);
    }

    protected Long ingredientId(String name) {
        return jdbc.queryForObject("SELECT id FROM ingredient WHERE normalized_name = lower(?)", Long.class, name);
    }

    protected void setStock(String branchCode, String ingredient, String quantity) {
        int updated = jdbc.update("""
                UPDATE branch_inventory SET quantity = ?
                WHERE branch_id = (SELECT id FROM branch WHERE code = ?)
                  AND ingredient_id = (SELECT id FROM ingredient WHERE normalized_name = lower(?))""",
                new BigDecimal(quantity), branchCode, ingredient);
        if (updated != 1) {
            throw new IllegalStateException("No stock row for " + ingredient + " in " + branchCode);
        }
    }

    protected BigDecimal stock(String branchCode, String ingredient) {
        return jdbc.queryForObject("""
                SELECT quantity FROM branch_inventory
                WHERE branch_id = (SELECT id FROM branch WHERE code = ?)
                  AND ingredient_id = (SELECT id FROM ingredient WHERE normalized_name = lower(?))""",
                BigDecimal.class, branchCode, ingredient);
    }

    protected long count(String table) {
        return jdbc.queryForObject("SELECT count(*) FROM " + table, Long.class);
    }

    protected String json(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
    }
}
