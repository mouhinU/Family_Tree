package com.mouhin.family.tree.web.integration;

import com.mouhin.family.tree.common.constant.FamilyTreeConsts;
import com.mouhin.family.tree.common.enums.MenuKeyEnum;
import com.mouhin.family.tree.common.enums.RoleKeyEnum;
import com.mouhin.family.tree.domain.entity.Menu;
import com.mouhin.family.tree.domain.entity.Role;
import com.mouhin.family.tree.domain.entity.RoleMenu;
import com.mouhin.family.tree.domain.repository.MenuRepository;
import com.mouhin.family.tree.domain.repository.RoleMenuRepository;
import com.mouhin.family.tree.domain.repository.RoleRepository;
import com.mouhin.family.tree.infrastructure.persistence.mapper.PlatformInspectionMapper;
import org.junit.jupiter.api.BeforeEach;
import org.mybatis.spring.SqlSessionTemplate;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 菜单迁移、种子、仓储与巡检的 H2 集成测试。
 *
 * @author Family-Tree
 * @date 2026-11-29
 */
@SpringBootTest(properties = {
        "spring.session.store-type=none",
        "spring.task.scheduling.enabled=false",
        "spring.datasource.url=jdbc:h2:mem:menu_test;MODE=MySQL;DB_CLOSE_DELAY=-1"
})
@ActiveProfiles("h2")
@Transactional
@TestConstructor(autowireMode = TestConstructor.AutowireMode.ALL)
class MenuMigrationAndPersistenceTest {

    private static final int MENU_COUNT = 22;
    private static final int GRANT_COUNT = 64;

    private final JdbcTemplate jdbcTemplate;
    private final MenuRepository menuRepository;
    private final RoleRepository roleRepository;
    private final RoleMenuRepository roleMenuRepository;
    private final PlatformInspectionMapper inspectionMapper;
    private final SqlSessionTemplate sqlSessionTemplate;
    private final WebApplicationContext applicationContext;
    private MockMvc mockMvc;

    MenuMigrationAndPersistenceTest(
            JdbcTemplate jdbcTemplate,
            MenuRepository menuRepository,
            RoleRepository roleRepository,
            RoleMenuRepository roleMenuRepository,
            PlatformInspectionMapper inspectionMapper,
            SqlSessionTemplate sqlSessionTemplate,
            WebApplicationContext applicationContext) {
        this.jdbcTemplate = jdbcTemplate;
        this.menuRepository = menuRepository;
        this.roleRepository = roleRepository;
        this.roleMenuRepository = roleMenuRepository;
        this.inspectionMapper = inspectionMapper;
        this.sqlSessionTemplate = sqlSessionTemplate;
        this.applicationContext = applicationContext;
    }

    @BeforeEach
    void setUpMockMvc() {
        mockMvc = MockMvcBuilders.webAppContextSetup(applicationContext).build();
    }

    @Test
    void migrationSeedsCapabilityAlignedMenusAndGrants() {
        assertEquals(MENU_COUNT, count("SELECT COUNT(*) FROM menu"));
        assertEquals(GRANT_COUNT, count("SELECT COUNT(*) FROM role_menu"));
        assertEquals(5, count("SELECT COUNT(*) FROM role"));
        assertRoleGrantCount("FAMILY_OWNER", 21);
        assertRoleGrantCount("FAMILY_ADMIN", 21);
        assertRoleGrantCount("FAMILY_MEMBER", 18);
        assertRoleGrantCount("PLATFORM_ADMIN", 1);
        assertRoleGrantCount("FAMILY_GUEST", 3);

        List<Map<String, Object>> grants = jdbcTemplate.queryForList(
                "SELECT rm.role_key, rm.menu_key, m.required_capability FROM role_menu rm "
                        + "JOIN menu m ON m.menu_key = rm.menu_key");
        for (Map<String, Object> grant : grants) {
            RoleKeyEnum role = RoleKeyEnum.findByCode((String) grant.get("role_key")).orElseThrow();
            MenuKeyEnum menu = MenuKeyEnum.findByCode((String) grant.get("menu_key")).orElseThrow();
            assertEquals(menu.getCapability().getCode(), grant.get("required_capability"));
            assertTrue(menu.getCapability().allows(role), role + " -> " + menu);
        }
        assertEquals(0, count("SELECT COUNT(*) FROM menu WHERE menu_key = 'ADD_ROOT'"));
        assertEquals(0, count("SELECT COUNT(*) FROM role_menu WHERE menu_key = 'ADD_ROOT'"));
        assertTrue(inspectionMapper.listMenuWithoutRoleGrant(10).isEmpty());
        assertTrue(inspectionMapper.listRoleGrantOrphan(10).isEmpty());
    }

    @Test
    void currentMenuEndpointUsesDatabaseGrantsAndFamilyRole() throws Exception {
        jdbcTemplate.update("INSERT INTO account (id, username, password_hash) VALUES (900, 'menu-user', 'test-hash')");
        jdbcTemplate.update("INSERT INTO family (id, name, invite_code, creator_id) "
                + "VALUES (900, '菜单测试家族', 'MENU900', 900)");
        jdbcTemplate.update("INSERT INTO family_member (family_id, user_id, role) VALUES (900, 900, 'MEMBER')");
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(FamilyTreeConsts.SESSION_USER_ID, 900L);

        mockMvc.perform(get("/api/menu/current").session(session))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store, private"))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.length()").value(18))
                .andExpect(jsonPath("$.data[0].menuKey").value("HOME"))
                .andExpect(jsonPath("$.data[1].menuKey").value("FAMILY_PORTAL"))
                .andExpect(jsonPath("$.data[2].menuKey").value("FAMILY_SWITCH"))
                .andExpect(jsonPath("$.data[0].enabled").value(true));

        int removed = jdbcTemplate.update(
                "DELETE FROM role_menu WHERE role_key = 'FAMILY_MEMBER' AND menu_key = 'TIMELINE'");
        assertEquals(1, removed);
        // 同事务模拟连续请求时需清缓存，真实请求各自使用独立 SqlSession。
        sqlSessionTemplate.clearCache();
        assertEquals(17, roleMenuRepository.findByRoleKey("FAMILY_MEMBER").size());
        mockMvc.perform(get("/api/menu/current").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(17))
                .andExpect(jsonPath("$.data[?(@.menuKey == 'TIMELINE')]").doesNotExist());
    }

    @Test
    void mysqlAndH2MenuMigrationsAreIdentical() throws IOException {
        String mysqlSeed = readMigration("db/migration/mysql/V43__add_menu.sql");
        String h2Seed = readMigration("db/migration/h2/V43__add_menu.sql");
        assertEquals(grantSeed(mysqlSeed), grantSeed(h2Seed));

        String mysqlAdjustment = readMigration("db/migration/mysql/V44__adjust_menu_order.sql");
        String h2Adjustment = readMigration("db/migration/h2/V44__adjust_menu_order.sql");
        assertEquals(adjustmentSql(mysqlAdjustment), adjustmentSql(h2Adjustment));
    }

    @Test
    void repositoriesReturnOrderedDomainObjectsAndReplaceGrants() {
        List<Menu> menus = menuRepository.findAllEnabled();
        assertEquals(MENU_COUNT, menus.size());
        assertEquals(MenuKeyEnum.HOME.getCode(), menus.getFirst().getMenuKey());
        assertEquals(MenuKeyEnum.FAMILY_PORTAL.getCode(), menus.get(1).getMenuKey());
        assertEquals(MenuKeyEnum.FAMILY_SWITCH.getCode(), menus.get(2).getMenuKey());
        assertEquals(MenuKeyEnum.ADMIN.getCode(), menus.getLast().getMenuKey());
        assertTrue(menus.stream().allMatch(Menu::getEnabled));

        List<Role> roles = roleRepository.findAll();
        assertEquals(RoleKeyEnum.PLATFORM_ADMIN.getCode(), roles.getFirst().getRoleKey());
        assertNotNull(roleRepository.findByKey("FAMILY_OWNER"));
        assertNotNull(roleRepository.findByKeyForUpdate("FAMILY_MEMBER"));
        assertTrue(roleMenuRepository.findByRoleKeys(List.of()).isEmpty());
        assertEquals(42, roleMenuRepository.findByRoleKeys(
                List.of("FAMILY_OWNER", "FAMILY_ADMIN")).size());

        roleMenuRepository.removeByRoleKey("PLATFORM_ADMIN");
        RoleMenu grant = new RoleMenu();
        grant.setRoleKey("PLATFORM_ADMIN");
        grant.setMenuKey("ADMIN");
        RoleMenu saved = roleMenuRepository.save(grant);
        assertNotNull(saved.getId());
        assertEquals(List.of("ADMIN"), roleMenuRepository.findByRoleKey("PLATFORM_ADMIN")
                .stream().map(RoleMenu::getMenuKey).toList());
    }

    @Test
    void inspectionDetectsEnabledUngrantedMenuAndOrphanGrant() {
        jdbcTemplate.update("DELETE FROM role_menu WHERE role_key = 'PLATFORM_ADMIN'");
        jdbcTemplate.update("INSERT INTO role_menu (role_key, menu_key) VALUES ('UNKNOWN_ROLE', 'TIMELINE')");

        List<com.mouhin.family.tree.infrastructure.persistence.entity.InspectionSampleDO> ungranted =
                inspectionMapper.listMenuWithoutRoleGrant(10);
        List<com.mouhin.family.tree.infrastructure.persistence.entity.InspectionSampleDO> orphan =
                inspectionMapper.listRoleGrantOrphan(10);

        assertEquals(1, ungranted.size());
        assertEquals(1L, ungranted.getFirst().getTotal());
        assertFalse(ungranted.getFirst().getDetail().isBlank());
        assertEquals(1, orphan.size());
        assertEquals(1L, orphan.getFirst().getTotal());
        assertTrue(orphan.getFirst().getDetail().contains("UNKNOWN_ROLE"));
    }

    private void assertRoleGrantCount(String roleKey, int expected) {
        assertEquals(expected, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM role_menu WHERE role_key = ?", Integer.class, roleKey));
    }

    private int count(String sql) {
        return jdbcTemplate.queryForObject(sql, Integer.class);
    }

    private String readMigration(String path) throws IOException {
        try (InputStream input = getClass().getClassLoader().getResourceAsStream(path)) {
            assertNotNull(input, path);
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private String grantSeed(String migration) {
        return migration.substring(migration.indexOf("INSERT INTO role_menu")).strip();
    }

    private String adjustmentSql(String migration) {
        return migration.substring(migration.indexOf("DELETE FROM role_menu")).strip();
    }
}
