# Mini Game Box 后端阶段进度

日期：2026-05-18

## 当前已完成

- Maven 多模块单机后端骨架
- `POST /api/auth/login`
- `GET /api/auth/me`
- `GET /api/profile/me`
- `GET /api/games/home`
- `GET /api/games/{gameId}`
- `POST /api/launcher/prepare`
- `POST /api/saves/{gameId}`
- `GET /api/saves/{gameId}`
- `POST /api/iap/order`
- `POST /api/iap/order/{orderNo}/pay`
- `GET /api/posts`
- `GET /api/posts/{postId}`
- `POST /api/posts/{postId}/comments`

## 当前接口形状

- 首页仍然是游戏陈列，强调标签和详情页启动按钮
- 社区采用统一信息流，不拆单游戏社区
- 个人页采用聚合数据返回，方便 Flutter 直接渲染
- 启动器第一阶段固定走远程 H5
- 存储第一阶段使用内存态和本地目录思路，后续再替换持久化

## 下一步

- 接 Flutter Android 壳子
- 继续补 WebView 页面态、登录态和支付结果页的真机验证
- 把 demo 数据替换为数据库持久化
- 再补本地 H5 缓存与增量更新

## Flutter 骨架

- 已开始搭建 `app/` 目录
- 四个主 Tab：首页、社区、游戏库、我的 已完成
- 游戏详情页、启动页、WebView 容器和 JS Bridge 适配已完成
- 登录态 token 注入、存档冲突提示和支付结果页已完成
- 后续继续补社区详情页和真机验证

## 壳页改造补充（2026-05-19）
- 启动器响应已扩展为壳页会话 + manifest 清单。
- `box-file` 新增 manifest、版本和资源接口。
- `LaunchFlowTest` 的断言已同步到 shell-first 契约。

## 阶段更新

- 已完成 `auth/profile` 数据库化，资料页从 `mini_launch_session`、`mini_save_snapshot`、`mini_purchase_order` 聚合数据展示。
- 已补齐 `V5__seed_profile_demo_history.sql`，让 `ProfileControllerTest` 在 embedded Postgres 下稳定通过。
- 已完成 `JwtService` 真实签发与验签，`AuthWebMvcConfig` 已统一拦截 Bearer JWT。
- 已完成 `launch`、`save`、`iap`、`community` 的当前用户维度数据库读写，评论新增不再允许伪造作者身份。
- 已新增 `V6__seed_community_demo_data.sql`，把社区结构增强和种子数据放进新 migration，修复了历史迁移误改导致的 Flyway checksum 风险。
- 当前下一阶段聚焦 `mini_wallet_ledger`、`mini_file_object` 和更完整的 JWT 认证治理。
