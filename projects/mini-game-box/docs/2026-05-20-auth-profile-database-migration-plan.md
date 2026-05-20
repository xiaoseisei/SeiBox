# Auth/Profile Database Migration Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use `superpowers:test-driven-development` and `superpowers:executing-plans` to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 将 `/api/auth/me` 和 `/api/profile/me` 的资料展示彻底切到数据库驱动，保留现有接口结构和 Flutter 兼容性。

**Architecture:** `UserProfileRepository` 继续只负责用户基础资料读取；新增一个 `ProfileQueryRepository` 专门负责资料页聚合查询，包括统计值、最近启动游戏、最近订单。`ProfileService` 只编排数据，不再拼硬编码列表。为了让资料页有稳定演示数据，新增一条 Flyway migration 写入 profile 相关种子历史，避免改动历史版本迁移。

**Tech Stack:** Spring Boot 3.2.5, Java 21, JdbcTemplate, Flyway, PostgreSQL, MockMvc, Embedded Postgres

---

### Task 1: 写资料页数据库化的失败测试

**Files:**
- Modify: `projects/mini-game-box/box-backend/box-bootstrap/src/test/java/com/seibox/minibox/auth/ProfileControllerTest.java`
- Optional create: `projects/mini-game-box/box-backend/box-bootstrap/src/test/java/com/seibox/minibox/auth/ProfileDatabaseMigrationTest.java`

- [ ] **Step 1: 写第一个失败断言**

```java
mockMvc.perform(get("/api/profile/me"))
    .andExpect(status().isOk())
    .andExpect(jsonPath("$.data.nickname").value("SeiBox Player"))
    .andExpect(jsonPath("$.data.bio").value("专注小游戏验证、支付闭环和 H5 启动链路，随时都能开一局。"))
    .andExpect(jsonPath("$.data.walletBalanceFen").value(8600))
    .andExpect(jsonPath("$.data.stats[0].value").value("2"))
    .andExpect(jsonPath("$.data.stats[1].value").value("1"))
    .andExpect(jsonPath("$.data.stats[2].value").value("2"))
    .andExpect(jsonPath("$.data.recentGames[0].gameName").value("星际守望"))
    .andExpect(jsonPath("$.data.recentOrders[0].title").value("星际守望礼包"));
```

- [ ] **Step 2: 运行测试确认它失败**

Run:

```powershell
mvn -f "E:\claude\project\SeiBox\projects\mini-game-box\box-backend\pom.xml" -pl box-bootstrap -am "-Dtest=ProfileControllerTest" "-Dsurefire.failIfNoSpecifiedTests=false" test
```

Expected:
- `ProfileControllerTest` 失败
- 失败原因是 `stats` / `recentGames` / `recentOrders` 仍然来自硬编码，而不是数据库

- [ ] **Step 3: 不写生产代码，先确认测试确实在验证目标行为**

确认断言覆盖的是“资料页展示来自数据库种子数据”，不是只检查接口能返回 200。

- [ ] **Step 4: 记录这一步的预期数据来源**

预期数据来自：
- `mini_user`
- `mini_launch_session`
- `mini_save_snapshot`
- `mini_purchase_order`

---

### Task 2: 实现资料页数据库查询

**Files:**
- Create: `projects/mini-game-box/box-backend/box-auth/src/main/java/com/seibox/minibox/auth/ProfileQueryRepository.java`
- Modify: `projects/mini-game-box/box-backend/box-auth/src/main/java/com/seibox/minibox/auth/ProfileService.java`
- Modify: `projects/mini-game-box/box-backend/box-auth/src/main/java/com/seibox/minibox/auth/ProfileResponse.java`

- [ ] **Step 1: 新建失败后要满足的查询接口**

```java
public record ProfileSnapshot(
    int gamesCount,
    int savesCount,
    int ordersCount,
    List<ProfileResponse.RecentGame> recentGames,
    List<ProfileResponse.RecentOrder> recentOrders
) {}
```

- [ ] **Step 2: 用最小 SQL 实现统计和最近列表**

```java
int gamesCount = jdbcTemplate.queryForObject(
    "select count(distinct game_id) from mini_launch_session where user_id = :userId and game_id is not null",
    new MapSqlParameterSource("userId", userId),
    Integer.class
);
int savesCount = jdbcTemplate.queryForObject(
    "select count(*) from mini_save_snapshot where user_id = :userId",
    new MapSqlParameterSource("userId", userId),
    Integer.class
);
int ordersCount = jdbcTemplate.queryForObject(
    "select count(*) from mini_purchase_order where user_id = :userId",
    new MapSqlParameterSource("userId", userId),
    Integer.class
);
```

- [ ] **Step 3: 最近游戏和订单按时间倒序读取**

```java
select g.id as game_id, g.name as game_name, to_char(ls.created_at, 'YYYY-MM-DD HH24:MI') as last_played_at
from mini_launch_session ls
join mini_game g on g.id = ls.game_id
where ls.user_id = :userId
order by ls.created_at desc, ls.id desc
limit 5
```

```java
select po.order_no, po.sku_name, po.status, po.amount_fen
from mini_purchase_order po
where po.user_id = :userId
order by po.created_at desc, po.id desc
limit 5
```

- [ ] **Step 4: 让 `ProfileService` 只负责组装响应**

```java
public ProfileResponse loadMyProfile() {
    CurrentUserResponse user = authService.currentUser();
    UserProfile profile = userProfileRepository.findByUsername(user.username());
    ProfileSnapshot snapshot = profileQueryRepository.loadSnapshot(profile.id());

    return new ProfileResponse(
        profile.id(),
        profile.username(),
        profile.nickname(),
        profile.avatarUrl(),
        profile.bio(),
        profile.walletBalanceFen(),
        List.of(
            new ProfileResponse.ProfileStat("games", "游戏数", String.valueOf(snapshot.gamesCount())),
            new ProfileResponse.ProfileStat("saves", "存档", String.valueOf(snapshot.savesCount())),
            new ProfileResponse.ProfileStat("orders", "内购订单", String.valueOf(snapshot.ordersCount()))
        ),
        snapshot.recentGames(),
        snapshot.recentOrders()
    );
}
```

- [ ] **Step 5: 运行资料页测试确认通过**

Run:

```powershell
mvn -f "E:\claude\project\SeiBox\projects\mini-game-box\box-backend\pom.xml" -pl box-bootstrap -am "-Dtest=ProfileControllerTest" "-Dsurefire.failIfNoSpecifiedTests=false" test
```

Expected:
- `ProfileControllerTest` 通过
- `ProfileService` 不再拼硬编码 recent 列表

---

### Task 3: 补资料页种子历史数据

**Files:**
- Create: `projects/mini-game-box/box-backend/box-bootstrap/src/main/resources/db/migration/V5__seed_profile_demo_history.sql`

- [ ] **Step 1: 先补启动历史，再补资料页需要的历史**

```sql
insert into mini_launch_session (
    session_id, user_id, game_id, launch_url, shell_url, manifest_url,
    entry_mode, startup_mode, cache_policy, main_package_version,
    main_package_hash, resource_json, preload_assets_json, status, created_at, updated_at
)
values
    ('launch-demo-1', 1, 1, 'http://127.0.0.1:8080/h5/clicker-game/index.html',
     'http://127.0.0.1:8080/h5/clicker-game/index.html',
     'http://127.0.0.1:8080/api/files/games/1/manifest',
     'shell', 'remote', 'online', '1.0.0', '', '{}'::jsonb, '[]'::jsonb, 'COMPLETED',
     '2026-05-18 19:20:00+08'::timestamptz, '2026-05-18 19:20:00+08'::timestamptz),
    ('launch-demo-2', 1, 2, 'http://127.0.0.1:8080/h5/shop-game/index.html',
     'http://127.0.0.1:8080/h5/shop-game/index.html',
     'http://127.0.0.1:8080/api/files/games/2/manifest',
     'shell', 'remote', 'online', '1.0.0', '', '{}'::jsonb, '[]'::jsonb, 'COMPLETED',
     '2026-05-18 20:05:00+08'::timestamptz, '2026-05-18 20:05:00+08'::timestamptz)
on conflict (session_id) do nothing;
```

- [ ] **Step 2: 补 1 条存档和 2 条订单，让统计值不再硬编码**

```sql
insert into mini_save_snapshot (
    game_id, user_id, device_id, save_version, payload_json, conflict_result, created_at, updated_at
)
values
    (1, 1, 'demo-device', 1, '{"coins":120,"level":3}'::jsonb, 'NONE',
     '2026-05-18 19:30:00+08'::timestamptz, '2026-05-18 19:30:00+08'::timestamptz)
on conflict (game_id, user_id, device_id, save_version) do nothing;

insert into mini_purchase_order (
    order_no, user_id, game_id, sku_code, sku_name, amount_fen, status, created_at, paid_at, updated_at
)
values
    ('IAP-20260518-0001', 1, 2, 'starter-pack', '星际守守礼包', 600, 'PAID',
     '2026-05-18 20:10:00+08'::timestamptz, '2026-05-18 20:11:00+08'::timestamptz, '2026-05-18 20:11:00+08'::timestamptz),
    ('IAP-20260518-0002', 1, 1, 'energy-pack', '像素冒险体力包', 300, 'CREATED',
     '2026-05-18 20:20:00+08'::timestamptz, null, '2026-05-18 20:20:00+08'::timestamptz)
on conflict (order_no) do nothing;
```

- [ ] **Step 3: 保持迁移可重复执行**

确认所有插入都能重复跑，不依赖手工清库。

- [ ] **Step 4: 运行完整 bootstrap 测试确认数据库可启动**

Run:

```powershell
mvn -f "E:\claude\project\SeiBox\projects\mini-game-box\box-backend\pom.xml" -pl box-bootstrap -am test
```

Expected:
- Flyway 能从 `V1` 到 `V5` 顺利执行
- `ProfileControllerTest` 通过
- 其他 bootstrap 测试不回归

---

### Task 4: 同步文档并提交

**Files:**
- Modify: `README.md`
- Modify: `projects/mini-game-box/docs/mini-game-box-执行总计划.md`
- Modify: `projects/mini-game-box/docs/2026-05-18-backend-progress.md` 或新建阶段总结文档

- [ ] **Step 1: 更新核心维护文档**

补充本次迁移后的架构说明、资料页数据流和剩余待做项。

- [ ] **Step 2: 检查计划状态**

确认“账号与登录迁移”已进入数据库驱动阶段，记录已完成与待完成内容。

- [ ] **Step 3: 提交代码**

```bash
git add README.md projects/mini-game-box/docs/mini-game-box-执行总计划.md projects/mini-game-box/docs/2026-05-18-backend-progress.md box-backend/box-auth box-backend/box-bootstrap
git commit -m "feat: migrate profile page to database-backed data"
```


## 本阶段完成记录

- `ProfileService` 已切换为数据库驱动的资料页聚合实现。
- `ProfileQueryRepository` 已接管统计值、最近启动记录和最近订单查询。
- `V5__seed_profile_demo_history.sql` 已补齐资料页演示数据，且 `ProfileControllerTest` 已通过。

## 下一步行动

1. 推进 `auth` 的真实 JWT 替换。
2. 继续迁移 `save`、`iap`、`community`、`file`。
3. 保持每个阶段完成后同步更新 README、总计划与进度文档。
