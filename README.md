# 领域大模型

面向计算机初学者和 AI 学习者的课程、视频、题库、Notebook 实验、互动游戏、AI 助手与成长平台。

当前重构采用 Spring Boot 3 + Vue 3 + Ant Design Vue + MySQL，保留旧项目八个小游戏，并增加版本化游戏包、完整题组、随机练习、排行榜、学习统计和管理员仪表盘。

> 当前审查状态（2026-08-05）：前端类型检查、生产构建和 Docker Compose 配置检查通过；`mvn -q test` 尚未通过，旧版内容迁移集成测试因 `linear-regression`、`neural-terms` 两个游戏包哈希与 `legacy-content/manifest.json` 不一致而失败。修复游戏包或重新生成清单并重新跑通后，才可把迁移文档中的“完整通过”作为当前结论。

## 工程结构

```text
new-ai/
|- backend/              Spring Boot API、OAuth2、题库与游戏业务
|- frontend/             Vue 3 官网、/learn 学生端、/admin 管理端和 Nginx
|- face-service/         人脸识别 FastAPI/OpenCV 独立服务
|- game-content/         八个内置游戏及活动版本
|- question-assets/      题目图片持久化目录
|- jupyterhub/           JupyterHub、DockerSpawner 和课程镜像
|- tools/                旧题库迁移脚本
|- docs/                 与代码同步的开发者文档
`- docker-compose.yml    单服务器完整编排
```

## 本地开发

后端默认使用 H2 文件库：

```powershell
cd D:\lhr\Desktop\ai\new-ai\backend
mvn spring-boot:run
```

后端地址：`http://localhost:8099`。

默认 H2 启动只初始化账号、等级、奖励规则和系统配置，不自动创建课程、题库或游戏绑定。课程内容由管理员自行录入；自动化测试仍使用完整示例数据。

前端：

```powershell
cd D:\lhr\Desktop\ai\new-ai\frontend
npm install
npm run dev
```

前端地址：`http://localhost:5173`。公开官网位于 `/`，学生学习平台位于 `/learn`；Vite 代理 `/api`、`/games` 和 `/question-assets` 到后端。

本地 H2 演示账号：

- 学生：`13800000000 / 123456`
- 管理员：`admin / admin`（仅本地演示；首次部署必须立即修改或禁用该种子账号，禁止直接用于公网）

管理端入口：`http://localhost:5173/admin`。

## 测试与构建

```powershell
cd backend
mvn test
mvn -DskipTests package

cd ..\frontend
npm run typecheck
npm run build

cd ..
python -m py_compile face-service\app\main.py tools\generate_legacy_content_seed.py
```

截至 2026-08-05，前端检查已通过，但后端 `mvn -q test` 会在旧版内容迁移集成测试中因两个游戏包哈希不一致失败；不要依据旧验收记录判断后端测试为全绿。

## MySQL 开发

```powershell
docker compose up -d mysql
cd backend
mvn spring-boot:run -Dspring-boot.run.profiles=mysql
```

全新 MySQL 卷依次执行：

1. `schema.sql`
2. `platform-seed-mysql.sql`

`schema.sql` 不再创建或切换固定库名，而是在 Compose 通过 `MYSQL_DATABASE`（与后端 `DB_NAME` 相同）选中的数据库中建表；因此自定义 `DB_NAME` 也能完成空库初始化。

默认部署不写入课程。需要迁入旧版完整课程时，使用版本化 `legacy-content/` 内容包和管理员迁移接口；`content-seed-mysql.sql` 仅保留为历史测试夹具。

已有数据库先执行 `migration-v2-question-game.sql` 和 `migration-v3-legacy-content.sql`，详见 [旧版课程内容迁移操作手册.md](docs/旧版课程内容迁移操作手册.md) 与 [数据迁移方案.md](docs/数据迁移方案.md)。

## 旧版课程内容迁移

当前内容包包含 4 门课程、13 章、22 个资源、50 道题、5 个题组、4 个 Notebook、4 份 Python 代码、1 个视频和 8 个小游戏。

内容包生成器将 Notebook、Python 和清单统一写为 UTF-8 无 BOM、LF 行尾，保证 Windows 生成后提交到 Linux 服务器时文件哈希不漂移。

管理员登录后先执行：

```http
GET /api/admin/migrations/legacy-content/preview
POST /api/admin/migrations/legacy-content
```

迁移可重复执行，不会重复创建内容。成功后应为 123 条迁移登记、9 个文件映射且 `orphanManagedFiles=0`。已有同哈希上传文件会原路径复用，因此应通过迁移登记和下载哈希验收，不能只统计 `uploads-new/legacy` 目录。服务器操作和回滚步骤以迁移手册为准。

## 完整服务器部署

```bash
cp .env.example .env
# 修改域名、JWT、MySQL、QQ 邮箱、OAuth2 和 AI 密钥
docker compose up -d --build
```

外部统一访问 Nginx：

- `/`：Vue
- `/api/`：Spring Boot
- `/games/`：版本化游戏内容
- `/question-assets/`：题目图片
- `/game-services/face/`：人脸识别服务
- `/hub/`：JupyterHub

正式环境必须使用 HTTPS、关闭 `EMAIL_DEBUG`，并确保 MySQL、8099、8001、8000 不直接暴露公网。

## 题库

支持：

- 单选 `SINGLE`
- 多选 `MULTIPLE`
- 判断 `TRUE_FALSE`
- 填空 `FILL_BLANK`
- 课程固定题组
- 题组随机抽题
- 独立随机练习
- 登录学生单题首次答对奖励
- 游客完整作答但不保存进度和经验
- 答题后 AI 解析

管理端可单题维护，也可上传 XLSX 或含图片的 ZIP。模板见 [题库导入模板.xlsx](docs/题库导入模板.xlsx)。

## 游戏

八个内置游戏：

1. 线性回归可视化挑战
2. 神经网络术语挑战
3. 可视化构建神经网络
4. 前向传播与反向传播体验
5. LeNet 手写数字识别
6. 人脸识别训练实验
7. 卷积神经网络特征提取
8. Embedding 高维向量探索

游戏以标准 ZIP 包上传，必须包含 `game-manifest.json`。版本使用语义化版本号，禁止覆盖。iframe 只持有一次性 `session + nonce`，不持有 JWT。

## 经验规则

- 视频观看到 100% 后首次奖励。
- 每道题首次答对奖励，答错不扣。
- 游戏达到该版本及格分后，资源首次完成奖励。
- Notebook、代码按资源首次完成奖励。
- 升级不消耗经验。
- 排行榜按学生累计总经验排序。

## 文档

从 [文档索引.md](docs/文档索引.md) 开始。题库和游戏制作必须遵循 [题库与游戏资源管理说明.md](docs/题库与游戏资源管理说明.md)。

代码修改如果改变接口、表结构、环境变量、状态或上传格式，必须在同一轮同步更新 `docs/` 与 `D:\lhr\Desktop\ai\docs\gaixie`。

## Git 仓库约定

仓库只提交源码、配置模板、文档和八个可独立运行的游戏包。以下内容由本机或部署环境生成，不进入 Git：

- `frontend/node_modules`、`frontend/dist`、`backend/target`
- `.idea`、`.qa-logs`、`frontend/.artifacts`
- `data`、`backups`、`uploads-new` 与实际题目上传文件
- `.env`、日志、PID、Python 缓存和虚拟环境

首次暂存前必须保留根目录 `.gitignore`，再在 `new-ai` 目录执行 `git add -A`。Embedding 小游戏的数据文件虽然较大，但都被游戏配置实际引用，属于交付内容，不得作为构建垃圾删除。
