# 低代码页面设计平台 · Java 版

一个基于 Vue 和 Spring Boot 的低代码页面设计平台，支持拖拽编辑、页面保存、历史版本查看和恢复。项目通过 Docker Compose 启动前端、后端、MySQL、Redis 和 RabbitMQ。

## 项目功能

- **画布编辑与校验**。前端生成画布 JSON，后端在保存前校验组件结构、嵌套深度和请求体大小。
- **页面版本管理**。保存和删除时检查客户端持有的版本号。旧版本提交会返回 `409`，避免覆盖其他标签页已经保存的内容。恢复历史会生成一个新版本，保留已有历史。
- **页面列表缓存**。使用 Redis 缓存页面列表，有效期为 30 秒。新增、删除、修改和恢复成功后，旧列表缓存失效。
- **页面保存事件**。保存修改的 MySQL 事务提交后，后端尝试向 RabbitMQ 发送事件。消费者按 `eventId` 去重，将成功处理的事件写入 MySQL 审计表。消费失败可有限重试，无法解析的 JSON 跳过重试，最终被拒绝的消息进入死信队列。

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

## MySQL 建表

使用空数据卷首次启动时，MySQL 容器会执行 `backend-java/com/src/main/java/lowcode/com/sql/` 中的建表脚本。

| 脚本 | 用途 |
| --- | --- |
| `001_create_pages.sql` | 创建页面表 |
| `002_create_page_versions.sql` | 创建历史版本表 |
| `003_create_page_saved_audit.sql` | 创建消息消费审计表，按 `event_id` 主键去重 |

已有 MySQL 数据卷时，重启容器不会重新执行初始化脚本。若缺少审计表，在 Navicat 打开连接到 **3307** 的 `lowcode_java`，新建查询并执行 `003_create_page_saved_audit.sql`。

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
| 后端镜像 | `backend-java/com/Dockerfile` |
| 画布校验 | `backend-java/com/src/main/java/lowcode/com/PageSchemaValidator.java` |
| 缓存配置 | `backend-java/com/src/main/java/lowcode/com/PageCacheConfig.java` |
| RabbitMQ 发布和消费 | `backend-java/com/src/main/java/lowcode/com/PageSavedMessaging.java` |
| 消费去重与审计 | `backend-java/com/src/main/java/lowcode/com/PageSavedAuditRepository.java` |
| 版本冲突回归脚本 | `scripts/test-page-revision.ps1` |

## 当前消息可靠性边界

页面保存事务提交后，应用才尝试向 RabbitMQ 发布事件。如果进程在提交后、发送前退出，或者发送失败，这条事件可能丢失，已保存的页面仍然有效。后续可通过事务发件箱和发布确认增强投递可靠性。
