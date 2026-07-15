# Vue 3 前端开发文档

> 版本：2.0，最后同步 2026-07-12。  
> 技术栈：Vue 3.5、Vite 6、TypeScript、Ant Design Vue 4.2、Axios、Vue Router。

## 1. 页面与路由

| 路由 | 用途 |
|---|---|
| `/` | 公开网站首页，复用老版本 Home 页的信息结构与视觉风格 |
| `/learn` | 学生学习平台，游客也可访问公开内容 |
| `/login` | 学生登录 |
| `/register` | QQ 邮箱验证码注册 |
| `/admin/login` | 管理员登录 |
| `/admin` | 独立管理端入口 |

公开首页通过“查看资源”或“访客模式”进入 `/learn`。“查看资源”保留现有学生登录态；“访客模式”会清除学生会话并强制以游客身份进入，但不影响独立的管理员会话。学生页面不展示“管理端切换”，管理入口只通过 `/admin` 访问。

## 2. 主要组件

学生端：

- `StudentDashboard.vue`：学习首页。
- `CourseCenter.vue`：课程列表。
- `CourseDetail.vue`：按章节串联视频、题组、实验、游戏和代码。
- `QuestionSetPlayer.vue`：完整题组播放器，支持四种题型与答后解析。
- `LearningGame.vue`：真实游戏 iframe 运行器。
- `AiAssistant.vue`、`DiscussionPage.vue`、`RankingPage.vue`、`ProfilePage.vue`。

管理端：

- `AdminDashboard.vue`、`AdminUsers.vue`。
- `AdminCourseManage.vue`：维护分类、课程编码、章节编码。
- `AdminResourceArrange.vue`：章节资源排序。
- `AdminQuestionBank.vue`：题目、题组、模板下载和批量导入。
- `AdminGamePackages.vue`：ZIP 上传、版本查看、启用和物理删除。
- 其余视频、代码、实验仍使用 `AdminTable.vue`。

## 3. 状态与 API

`src/api.ts` 统一处理：

- `Authorization: Bearer {accessToken}`。
- 仅在 401（未登录、Token 失效）时使用对应 refreshToken 刷新一次并重放请求；403 表示账号已登录但角色不足，不做刷新。
- 统一解包 `{ code, message, data }`。
- `apiUpload` 处理 Multipart。
- `apiDownload` 处理受保护的二进制模板。

Token 保存在父应用 `localStorage`，但学生端与管理端使用独立命名空间：`auth.student.*` 和 `auth.admin.*`。`src/authStorage.ts` 根据当前路由选择会话，因此同一浏览器可以同时打开学生端和管理端，登录一端不会覆盖另一端。旧版共享 Token 只有在 accessToken、refreshToken 的角色一致时才迁移，否则要求从对应入口重新登录。清除任一当前会话时同时删除旧版共享 Token，防止已退出账号被兼容迁移逻辑重新恢复。

任何不受信任的 iframe 都必须使用沙箱唯一来源，不能同时设置 `allow-scripts` 和 `allow-same-origin`。

## 4. 题组交互

`QuestionSetPlayer` 打开时调用：

```http
POST /api/learning/question-sessions
{ "resourceId": 1002 }
```

后端返回本次固定题目列表，但不返回未作答题目的答案和解析。组件根据 `questionType` 选择控件：

- 单选：`a-radio-group`
- 多选：`a-checkbox-group`
- 判断：TRUE/FALSE 单选
- 填空：按 `blankCount` 渲染输入框

提交后先显示人工基础解析；登录用户自动调用 AI 解析接口。游客可完成整套练习，但响应中的 `authRequiredForReward=true`，前端提示登录后才保存。

题组完成事件只用于刷新课程和经验数据，不再调用旧的单题资源完成接口。

## 5. 游戏 iframe

`LearningGame` 先获取活动版本和运行会话：

```http
GET /api/learning/games/{resourceId}/launch
```

iframe 属性：

```html
<iframe sandbox="allow-scripts allow-forms allow-downloads" />
```

消息验证必须保留：

```ts
if (event.source !== gameFrame.value?.contentWindow) return
if (!['null', window.location.origin].includes(event.origin)) return
if (payload.sessionId !== launchInfo.sessionId) return
if (payload.nonce !== launchInfo.nonce) return
```

验证通过后父页面调用 `/api/learning/game-sessions/{sessionId}/complete`。JWT 只由 Axios 拦截器附加，iframe 无法读取。

## 6. 管理端题库

`AdminQuestionBank` 有三页：

1. 题目：筛选、单题新建、编辑、物理删除。
2. 题组：绑定课程/章节、选择多道题、顺序/随机、及格分和发布状态。
3. 批量导入：上传 XLSX/ZIP、显示逐行错误、覆盖确认、提交草稿。

发布题组时后端同步发布关联题目。导入后默认草稿，不应在前端绕过复核自动发布。

## 7. 管理端游戏

`AdminGamePackages` 上传 ZIP 时必须选择章节。上传结果是草稿版本；管理员在版本抽屉中点击“启用”后，学生端才运行该版本。

当前活动版本不能单独删除。删除整个游戏是高风险物理删除，必须保留二次确认。

## 8. 游客与登录态

游客可以：

- 浏览分类、课程、章节和排行榜。
- 创建匿名题目会话并作答。
- 启动匿名游戏会话并完成游戏。
- 浏览公开讨论。

以下动作必须引导登录：AI 对话、AI 题目解析、个人中心、我的学习、受保护文件、JupyterLab、保存经验与进度。

用户主动点击“访客模式”时，前端必须先清除 `auth.student.*` 和旧版共享 Token，再进入 `/learn`；刷新后仍保持游客态。该操作不得删除 `auth.admin.*`，也不得影响另一个浏览器标签页中的管理员登录。普通“查看资源”入口不清除学生会话。

## 9. 样式原则

- 页面背景 `#F8FAFC`，侧栏和内容面板以白色为主。
- 主行动色只使用科技蓝 `#2563EB`。
- 导航激活态使用 `#EFF6FF`、`#2563EB` 和左侧 3px 强调线，不使用大面积渐变。
- 标签统一低饱和浅灰，避免不同题型、分类使用高饱和随机色。
- 卡片优先 `1px solid #E2E8F0`，阴影只使用极淡层级。
- 管理端保持信息密度和可扫描性，不使用营销式大标题或装饰背景。

### 9.1 样式文件职责

- `src/styles.css`：保留既有业务组件、登录注册、课程详情、题组、游戏和管理表单的基础样式。
- `src/workspace-redesign.css`：最终设计系统层，在 `main.ts` 中最后引入；统一令牌、工作台壳层、首页、课程中心、管理仪表盘和响应式覆盖。
- 新页面应优先复用 `workspace-redesign.css` 中的令牌与页面结构，不得继续在 `styles.css` 末尾叠加相互冲突的全局规则。

### 9.2 信息层级

学生首页按以下顺序组织：

1. 紧凑欢迎区和唯一的“建议下一步”主行动。
2. 今日学习时长、视频、题目、实验、游戏五项统计。
3. 居中的推荐课程区，课程内部包含章节、资源、经验和进度。
4. 继续学习的资源完成汇总。
5. 最近经验流水。

学习等级不在左侧导航中重复占用固定空间。顶部账号区域显示昵称和等级摘要，桌面端悬停后通过 Ant Design Vue `Popover` 展示等级名称、升级进度、累计经验、个人中心和退出登录；点击账号直接进入个人中心。移动端点击账号直接进入个人中心，完整等级信息与退出入口在个人中心首屏展示。顶部栏不再保留独立退出图标；管理员退出入口同样位于管理员账号悬浮层。

课程必须作为学习主线。视频、题组、Notebook 实验、小游戏和代码不是并列一级入口，而是挂在课程章节下的配套资源。

管理端沿用相同令牌，但采用更紧凑的运营工作台：九项平台指标、近七天学习趋势、排行榜概览和高密度表格，不使用学生端欢迎区。

### 9.3 设计令牌

| 用途 | 色值 |
| --- | --- |
| 页面背景 | `#F8FAFC` |
| 面板背景 | `#FFFFFF` |
| 弱背景 | `#F1F5F9` |
| 激活弱背景 | `#EFF6FF` |
| 主文字 | `#0F172A` |
| 正文 | `#475569` |
| 辅助文字 | `#64748B` |
| 边框 | `#E2E8F0` |
| 主行动 | `#2563EB` |
| 主行动悬停 | `#1D4ED8` |

指标图标可小面积使用蓝、紫、绿、橙、青的浅色背景，但课程分类标签必须保持统一浅灰，避免视觉碎片化。

### 9.4 响应式规则

- `> 1280px`：学生统计五列，推荐课程三列，管理指标五列。
- `901px - 1280px`：学生统计三列，推荐课程两列，管理指标三列。
- `<= 900px`：隐藏固定侧栏，使用 Ant Design Vue `Drawer`；顶部高度降为 64px。
- `<= 700px`：学生统计两列，推荐课程和课程目录单列；课程封面改为横向顶部区域。
- `<= 420px`：下一步行动改为单列，资源汇总允许横向滚动，任何页面不得产生整体横向滚动。

登录和注册继续使用已确认的老项目双栏结构，但颜色统一到本节令牌；学生端 `/login`、`/register` 与管理端 `/admin/login` 保持独立路由。

## 10. 本地运行

```powershell
cd D:\lhr\Desktop\ai\new-ai\frontend
npm install
npm run dev
```

Vite 默认 `http://localhost:5173`，代理 `/api`、`/games` 和 `/question-assets` 到 `http://localhost:8099`。

生产构建：

```powershell
npm run build
```

## 11. 新增内容类型时

1. 先定义数据库和 API 状态。
2. 更新 `CourseModels.Resource` 或独立 DTO。
3. 在 `CourseDetail` 增加正文预览、抽屉组件和完成事件。
4. 在管理端增加可校验的配置界面。
5. 增加游客/学生/管理员三类边界测试。
6. 同步接口、数据库、业务流程和资源格式文档。

## 12. 变更记录

- 2026-07-14：修复访客模式沿用上次学生登录态的问题，区分“访客模式”与“查看资源”，并新增五场景浏览器回归测试。
- 2026-07-14：将老版本 Home 页迁移为 Vue 公开官网 `/`，学生学习平台迁移到 `/learn`，并统一登录、注册和游客跳转。
- 2026-07-13：删除顶部独立退出图标；学生退出入口迁入账号悬浮层和个人中心，管理员退出入口迁入账号悬浮层。
- 2026-07-13：移除桌面与移动侧栏等级卡片，将等级详情合并到顶部账号悬浮层和个人中心。
- 2026-07-13：重做个人中心的等级概览、学习统计、课程进度、经验流水和最近完成资源。
- 2026-07-13：重做顶部栏、侧栏、移动抽屉和账号入口，学生端与管理端继续使用独立路由和登录态。
- 2026-07-13：重做学生首页、课程中心和管理仪表盘，建立课程主线与下一步行动层级。
- 2026-07-13：新增 `workspace-redesign.css`，统一设计令牌、卡片、表格、空状态和 1280/900/700/420 响应式断点。
- 2026-07-13：登录注册保留老项目结构，配色归一到科技蓝和天青灰。
- 2026-07-12：新增题组播放器、四题型交互和游客答题。
- 2026-07-12：用真实版本化 iframe 替换通用滑块占位游戏。
- 2026-07-12：新增题库导入和游戏包管理页面。
- 2026-07-12：隔离学生端与管理端 JWT 存储，修复跨页面登录导致管理操作 403。
