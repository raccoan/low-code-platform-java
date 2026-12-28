# 低代码页面设计平台 · Java 版

一个基于 Vue 3 和 Spring Boot 的低代码页面设计平台，支持拖拽编辑、账号登录、独立页面管理、历史版本查看和恢复。项目通过 Docker Compose 启动前端、后端、MySQL、Redis 和 RabbitMQ，使用 GitHub Actions 自动化验证测试与构建。

## 项目功能

- **画布编辑与校验**。前端生成画布 JSON，后端在保存前校验组件结构、嵌套深度和请求体大小。
- **用户认证与权限隔离**。支持注册、登录、退出，BCrypt 保存密码哈希，Session 确认身份，CSRF 保护写请求；页面及历史版本按所属用户授权。同一用户的页面名称唯一，不同用户可以使用相同名称。
- **页面版本管理**。保存和删除时检查客户端持有的版本号。旧版本提交会返回 `409`，避免覆盖其他标签页已经保存的内容。恢复历史会生成一个新版本，保留已有历史。
- **页面列表缓存**。使用 Redis 按用户 ID 缓存页面列表，有效期为 30 秒。新增、删除、改名、保存和恢复成功后，所属用户的旧列表缓存失效。
- **页面保存事件**。保存修改的 MySQL 事务提交后，后端尝试向 RabbitMQ 发送事件。消费者按 `eventId` 去重，将成功处理的事件写入 MySQL 审计表。消费失败可有限重试，无法解析的 JSON 跳过重试，最终被拒绝的消息进入死信队列。

## 技术栈与架构

| 层次 | 技术及职责 |
| --- | --- |
| 前端 | Vue 3、TypeScript、Pinia、Vite；画布编辑、API 调用、本地草稿恢复 |
| 后端 | Java 21、Spring Boot 4.0.10、Spring MVC、Spring Security；接口、认证、业务规则 |
| 数据访问 | MyBatis、MySQL 8.4；页面、版本、用户和审计记录 |
| 缓存与消息 | Redis 7.4、RabbitMQ 4.2；按账号缓存列表、保存事件消费 |
| 部署与验证 | Docker Compose、Nginx、GitHub Actions；本地启动、自动测试、镜像构建 |

```mermaid
flowchart LR
    Vue[Vue 工作台] --> Nginx[Nginx /api 代理]
    Nginx --> Security[Spring Security]
    Security --> Controller[Controller]
    Controller --> Service[Service]
    Service --> Redis[(Redis 用户缓存)]
    Service --> Repository[Repository / MyBatis]
    Repository --> MySQL[(MySQL)]
    Service --> RabbitMQ[RabbitMQ 保存事件]
    RabbitMQ --> Audit[审计消费者]
    Audit --> MySQL
```

Controller 从 HTTP 请求和认证对象获取页面 ID、版本号、用户 ID 等参数，Service 负责业务、事务和权限规则，Repository 负责调用 Mapper 并转换数据。Mapper 使用参数化 SQL 查询或修改对应用户的记录。

## 本地启动

需要安装并启动 Docker Desktop，且 Linux 引擎可用。在仓库根目录打开 PowerShell，执行：

```powershell
docker --context desktop-linux version
docker compose version
```

第一条同时显示 `Client` 和 `Server` 时，可以继续。第一次配置项目时，从模板复制本地环境文件：

```powershell
Copy-Item .env.example .env
```

如果已经有 `.env`，直接打开现有文件。将下面三个变量分别填上自己的本地密码：

| 变量 | 用途 |
| --- | --- |
| `LOWCODE_MYSQL_PASSWORD` | MySQL 应用账号 `lowcode_app` 的密码 |
| `LOWCODE_MYSQL_ROOT_PASSWORD` | MySQL 管理员 `root` 的密码 |
| `LOWCODE_RABBITMQ_PASSWORD` | RabbitMQ 管理账号 `lowcode_admin` 的密码 |

`.env` 已被 Git 忽略。共享的 `.env.example` 只保留空白配置项。

```powershell
docker --context desktop-linux compose config -q
docker --context desktop-linux compose up -d --build
docker --context desktop-linux compose ps
```

`config -q` 检查 Compose 配置。`up -d --build` 构建前后端镜像并在后台启动服务。`ps` 查看各容器的运行状态。首次启动会下载镜像和构建依赖。

| 入口 | 地址 |
| --- | --- |
| Vue 页面设计器 | `http://localhost:8081/lowcodeDemo/` |
| Spring Boot 数据库连通检查 | `http://localhost:8080/ready` |
| 页面列表 API（经 Nginx 转发，需登录） | `http://localhost:8081/api/pages` |
| RabbitMQ 管理页 | `http://localhost:15672` |
| Navicat 的 MySQL 连接 | 主机 `127.0.0.1`，端口 `3307`，用户名 `lowcode_app`，数据库 `lowcode_java` |

首次使用时打开 Vue 页面设计器，注册账号后登录，即可创建和管理自己的页面。退出后浏览器返回登录页。

## MySQL 建表

使用空数据卷首次启动时，MySQL 容器会执行 `backend-java/com/src/main/java/lowcode/com/sql/` 中的建表脚本。

| 脚本 | 用途 |
| --- | --- |
| `001_create_pages.sql` | 创建页面表 |
| `002_create_page_versions.sql` | 创建历史版本表 |
| `003_create_page_saved_audit.sql` | 创建消息消费审计表，按 `event_id` 主键去重 |
| `004_create-users.sql` | 创建用户表，保存唯一用户名和密码哈希 |
| `005_add_page_owner.sql` | 为页面增加用户归属外键 |
| `006_require_page_owner.sql` | 将页面归属字段设为非空 |
| `007_scope_page_name_to_owner.sql` | 建立用户 ID 与规范化页面名称的联合唯一索引 |

已有 MySQL 数据卷时，重启容器不会重新执行初始化脚本。根据实际数据库结构按顺序补执行缺少的迁移；执行 `006` 前，需要明确旧页面归属并确认 `owner_id IS NULL` 的记录数为零。可在 Navicat 中连接 **3307** 的 `lowcode_java` 执行迁移，并保留现有数据卷。

## 认证与页面 API

登录使用表单格式，注册及页面写入使用 JSON（删除和清理接口通过查询参数传递 `expectedVersion`）。先获取 `/api/auth/csrf` 返回的 `headerName` 与 `token`，登录请求携带该请求头；后续用同一会话 Cookie 访问接口，写操作重新获取当前 CSRF Token。`/api/auth/me` 返回后端确认的用户身份。

| 方法及路径 | 功能 |
| --- | --- |
| `POST /api/auth/register` | 注册 |
| `GET /api/auth/csrf` | 获取当前会话的 CSRF Token |
| `POST /api/auth/login`、`POST /api/auth/logout` | 登录、退出 |
| `GET /api/auth/me` | 查询当前用户 |
| `GET /api/pages`、`POST /api/pages` | 列表、创建 |
| `GET /api/pages/{id}`、`PUT /api/pages/{id}`、`DELETE /api/pages/{id}` | 详情、保存、删除 |
| `PATCH /api/pages/{id}/name` | 改名 |
| `GET /api/versions/page/{pageId}` | 历史版本列表 |
| `GET /api/versions/page/{pageId}/{version}` | 历史版本详情 |
| `POST /api/versions/page/{pageId}/{version}/restore` | 恢复旧快照为新的当前版本 |
| `DELETE /api/versions/page/{pageId}` | 清理旧快照，保留当前版本 |

认证后的页面和历史接口使用 Session 中的用户 ID 筛选所属页面。常见返回状态：`401` 未登录，`403` CSRF 校验失败，`404` 页面或历史不存在或无权访问，`409` 版本冲突或同一用户重名。历史恢复和清理同时校验归属及客户端预期版本。

## RabbitMQ 死信策略

Spring Boot 启动后会声明主队列 `lowcode.page.saved`、死信交换机 `lowcode.dlx` 和死信队列 `lowcode.page.saved.dlq`。首次使用空 RabbitMQ 数据卷时，还要为主队列配置死信策略。

1. 打开 `http://localhost:15672`。用户名填 `lowcode_admin`，密码使用本地 `.env` 中的 `LOWCODE_RABBITMQ_PASSWORD`。
2. 点 **Queues and Streams**，确认主队列和死信队列已经出现。
3. 点 **Admin → Policies → Add / update a policy**，按下表填写：

| 选项 | 值 |
| --- | --- |
| Virtual host | `/` |
| Name | `lowcode-page-saved-dlx` |
| Pattern | `^lowcode\.page\.saved$` |
| Apply to | `Queues` |
| Priority | `0` |
| Definition | `dead-letter-exchange` = `lowcode.dlx`，类型 `String` |
| Definition | `dead-letter-routing-key` = `lowcode.page.saved.dlq`，类型 `String` |

策略生效后，消费者最终拒绝的消息会被转发到死信队列，供排查。

## 回归验收

在仓库根目录执行：

```powershell
Invoke-RestMethod 'http://localhost:8080/ready'
.\scripts\test-page-revision.ps1
```

- `/ready` 应返回 `success=True` 和 `database=lowcode_java`，表示后端能查询 MySQL。
- 回归脚本会提示输入已注册的低代码账号，登录后使用同一 Session 和当前 CSRF Token 创建、保存及查询页面。成功保存为 `v2` 后，用旧版本提交一次，预期看到 `Stale save returned HTTP 409.` 和 `PASS: current version 2, history 1,2.`。测试页保留在所登录账号的名下，供页面和历史记录验收。
- 使用 `.\scripts\test-page-revision.ps1 -BaseUrl 'http://localhost:8081'` 可通过 Nginx 转发地址执行同一套回归。也可传入 `-Credential` 参数复用 `Get-Credential` 获得的凭据。

用脚本打印的页面 ID 查后端消费日志：

```powershell
$pageId = '填入脚本打印的页面 ID'
docker --context desktop-linux compose logs --tail 100 backend |
    Select-String -SimpleMatch "pageId=$pageId"
```

预期看到一条该页面的 `version=2` 消费记录。最后使用同一个账号登录 Vue 页面设计器，点「打开页面」，确认列表里能找到这张测试页。

### 自动化测试与 CI

- `AuthControllerTests` 验证认证、Session、CSRF 和历史接口的匿名访问限制。
- `PageServiceUpdateTests` 验证保存冲突以及历史读取、清理的归属规则。
- `PageOwnershipIntegrationTests` 启动真实 Spring Boot HTTP 服务，验证匿名访问、双账号会话、页面权限、Redis 缓存隔离及版本冲突。
- 前端 `npm test` 验证编辑器、页面工作区、API 请求及本地草稿；`npm run build` 执行 TypeScript 检查与生产构建。

GitHub Actions 工作流位于 `.github/workflows/ci.yml`，推送 `main`、面向 `main` 的 PR 或手动触发时运行：

1. 后端使用 Java 21、Maven Wrapper 和临时 MySQL、Redis、RabbitMQ，初始化全部 SQL 后执行 `bash ./mvnw -B verify`。
2. 前端使用 Node.js 24，执行 `npm ci`、`npm test`、`npm run build`。
3. 前两个任务成功后，分别验证后端与前端 Docker 镜像构建。

打开 [GitHub Actions](https://github.com/raccoan/low-code-platform-java/actions) 查看三个任务的日志及状态。集成测试会注册独立测试账号并写入测试页面，建议使用 CI 的临时数据库与缓存环境执行。

### 常见排查

- **8080 已被占用**。先执行 `docker --context desktop-linux compose ps`，确认 Docker 后端是否已经占用 `8080`。使用 Docker 运行项目时，通过容器访问后端即可。
- **页面能打开，但 API 调用失败**。检查 `http://localhost:8080/ready`，再通过 8080 和 8081 分别运行登录后的回归脚本，判断问题在后端还是 Nginx 转发。匿名访问受保护的读取接口返回 401；写入缺少有效 CSRF Token 时返回 403。
- **收到拒绝日志，但死信队列没增加**。在 RabbitMQ 管理页确认策略的正则匹配主队列，并核对死信交换机和路由键的名称。

## 主要代码位置

| 内容 | 路径 |
| --- | --- |
| 容器编排 | `compose.yaml` |
| Vue 编辑器 | `lowcode-demo/src/` |
| 前端构建与 API 转发 | `lowcode-demo/Dockerfile`、`lowcode-demo/nginx.conf` |
| Java 后端 | `backend-java/com/src/main/java/lowcode/com/` |
| 认证与注册 | `SecurityConfig.java`、`AuthController.java`、`RegistrationService.java`、`LoginUserService.java`、`UserMapper.java`（均位于上述 Java 后端目录） |
| 页面业务与数据访问 | `PageController.java`、`PageService.java`、`PageRepository.java`、`PageVersionMapper.java`（均位于上述 Java 后端目录） |
| 双用户集成测试 | `backend-java/com/src/test/java/lowcode/com/PageOwnershipIntegrationTests.java` |
| CI 工作流 | `.github/workflows/ci.yml` |
| 后端镜像 | `backend-java/com/Dockerfile` |
| 画布校验 | `backend-java/com/src/main/java/lowcode/com/PageSchemaValidator.java` |
| 缓存配置 | `backend-java/com/src/main/java/lowcode/com/PageCacheConfig.java` |
| RabbitMQ 发布和消费 | `backend-java/com/src/main/java/lowcode/com/PageSavedMessaging.java` |
| 消费去重与审计 | `backend-java/com/src/main/java/lowcode/com/PageSavedAuditRepository.java` |
| 版本冲突回归脚本 | `scripts/test-page-revision.ps1` |

## 当前消息可靠性边界

页面保存事务提交后，应用才尝试向 RabbitMQ 发布事件。如果进程在提交后、发送前退出，或者发送失败，这条事件可能丢失，已保存的页面仍然有效。后续可通过事务发件箱和发布确认增强投递可靠性。
