# 低代码平台

基于 Vue 3、TypeScript 和 Pinia 的可视化页面编辑器，支持物料拖入、容器嵌套、属性编辑、复制粘贴、撤销重做、服务端页面与版本管理，以及浏览器本地草稿恢复。

## 本地开发

```bash
npm ci
npm run dev
```

按终端输出打开地址，应用部署基路径为 `/lowcodeDemo/`。页面和版本 API 默认指向使用本地配置启动的 Java 后端 `../backend-java/com`，地址为 `http://localhost:8080/api`。如需连接其他后端，可以在启动 Vite 前设置 `VITE_API_BASE_URL`。

```bash
npm run build
npm run preview
```

默认构建输出为 `docs/`，由 `npm run deploy` 发布。仅做本地构建验证时可以执行 `npx vite build --outDir dist`，避免更新部署产物。

## 本地草稿恢复

- 编辑画布后，500ms 防抖保存，连续输入最多等待 2 秒触发一次备份。状态栏区分等待、保存中、已备份和失败。
- 首次进入不自动替换画布；点击“本地草稿”，明确选择一份草稿恢复。
- 草稿保存 Schema、页面身份、原服务端版本及已保存基线。恢复旧版本时提示差异，后续保存仍使用原 `expectedVersion`，不绕过 409 冲突保护。
- 切页和新建前主动写入当前草稿；保存成功后清理本会话备份。保存期间若有新修改，按新基线继续备份这些修改。
- 不同标签页/编辑会话使用不同草稿 ID。恢复来源先复制，再按内容条件删除，避免删除原标签页在恢复期间刚写入的新编辑。
- 原服务端页面返回 404 时，可恢复为新页面另存；离线时也能按原基线恢复。
- 本地存储失败会显示错误，提供重试和下载入口，不阻断服务端保存。恢复覆盖当前画布前，如果当前修改备份失败，则取消恢复。
- 页面隐藏或离开时会尝试立即写入，但浏览器关闭和进程终止不能保证异步事务完成，因此保留原有未保存提醒。以“草稿已保存在此浏览器”为成功反馈。

草稿只存在于当前浏览器的当前站点，清除站点数据会删除备份，不会跨设备同步。未支持的草稿格式保留原件，不自动删除。当前后端尚无登录，草稿按后端 API 地址隔离；未来接入账号后需通过 `useDraftWorkspace` 的 `scope` 参数进一步按用户隔离。

## 代码组织

| 模块 | 职责 |
| --- | --- |
| `src/drafts/schema.ts` | Zod 校验草稿版本、页面元数据、基线和组件树 |
| `src/drafts/repository.ts` | 使用 idb 封装 IndexedDB，提供按作用域读写及事务内条件删除 |
| `src/composables/usePageWorkspace.ts` | 服务端页面、版本和编辑基线管理 |
| `src/composables/useDraftWorkspace.ts` | 组合页面操作与草稿生命周期，串行写入、防抖及恢复竞态处理 |
| `src/components/DraftRecovery.vue` | 备份状态、草稿选择、恢复和删除界面 |
| `src/types/workspace.ts` | 页面编辑快照协议 |

新功能使用 idb 处理 IndexedDB、VueUse 处理防抖和事件清理、Zod 校验持久化数据。组件类型常量集中在 `src/schema/components.ts`，由拖拽和草稿校验共同使用。

## 验证

```bash
# 原有 Node 回归 + Vitest 草稿测试（fake-indexeddb，不需要后端）
npm test

# 仅草稿仓库、工作区及竞态用例
npm run test:drafts

# 类型检查
npx vue-tsc -b

# 真实浏览器 IndexedDB：刷新恢复、版本冲突（模拟 HTTP，不连接真实数据库）
npm run test:e2e
```

端到端测试自动启动 `127.0.0.1:4178` 上的 Vite。默认使用本机 Chrome；可以通过 `PLAYWRIGHT_CHANNEL=msedge` 选择已安装的 Edge，或设置为 `chromium` 并先执行 `npx playwright install chromium`。浏览器无头运行，失败 trace 和截图写入已忽略的 `test-results/`。

测试分别验证：IndexedDB 重载持久化、作用域隔离、未知格式保护、旧基线冲突、保存期间继续编辑、切页防抖、两个编辑会话互不覆盖，以及存储故障降级。存储测试不调用模型或真实设备。
