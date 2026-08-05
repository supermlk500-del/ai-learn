# Spring Boot 后端开发文档

> 版本：2.2，最后同步 2026-08-05。
> 本文描述当前 `new-ai/backend` 的实际实现，不是未来设想。

> 当前验证提示：前端类型检查、生产构建和 Python 编译检查通过；`mvn -q test` 当前不是全绿，`LegacyContentMigrationIntegrationTest` 的 3 个测试中有 1 个断言失败、2 个执行错误，原因是 `linear-regression`、`neural-terms` 游戏包目录哈希与迁移清单不一致。修复清单或游戏包后必须重新执行后端测试。

## 1. 技术栈

- Java 21
- Spring Boot 3.3.7
- Spring Security + JWT accessToken/refreshToken
- Spring Authorization Server，用于 JupyterHub OAuth2
- Spring JDBC；MyBatis-Plus 已接入，分类模块已有 Mapper 示例
- MySQL 8.4，H2 仅用于本地演示和测试
- Apache POI 5.3，用于题库 XLSX 解析与模板生成
- Spring Mail，通过 QQ SMTP 发送注册和重置密码验证码
- springdoc-openapi

## 2. 工程结构

```text
backend/src/main/java/com/aiplatform/
|- common/                 统一响应与异常处理
|- config/                 Security、OAuth2、静态内容映射
|- controller/             REST 接口
|- mapper/                 MyBatis-Plus Mapper
|- model/                  API 领域模型
|- security/               JWT 过滤器、当前用户
`- service/                账号、课程、题库、游戏、AI、文件、Jupyter 业务
```

本轮新增的核心类：

- `QuestionBankService`：题目/题组 CRUD、随机练习、答题会话、判分和单题奖励。
- `QuestionImportService`：XLSX/ZIP 预检、错误报告、事务提交和模板生成。
- `GamePackageService`：游戏包安全解压、版本发布、运行会话和物理删除。
- `AdminQuestionBankController`：管理端题库接口。
- `QuestionSessionController`：学生/游客答题会话接口。
- `AdminGamePackageController`：游戏包和版本管理接口。
- `GameRuntimeController`：游戏启动与完成接口。
- `ContentResourceConfig`：`/games/**` 和 `/question-assets/**` 文件映射及只读 CORS。

## 3. 认证与权限

### 3.1 JWT

登录成功返回：

```json
{
  "accessToken": "...",
  "refreshToken": "...",
  "tokenType": "Bearer"
}
```

accessToken 默认 7200 秒，refreshToken 默认 604800 秒。生产环境必须通过 `JWT_SECRET` 配置高强度随机密钥。

API 安全链显式区分认证和授权失败：没有有效身份返回 HTTP 401，身份有效但缺少 `ROLE_ADMIN` 返回 HTTP 403。该约定保证前端只在 401 时刷新 Token，避免把学生 Token 在管理接口上的 403 误判为过期。

### 3.2 角色

- `STUDENT`：保存学习进度、经验、AI 对话、实验和成绩。
- `ADMIN`：访问 `/api/admin/**` 和 `/api/files/**`。
- 游客不是数据库角色，没有 JWT，只能调用公开接口。

### 3.3 公开能力

游客可读取课程、排行榜、已发布题组，创建匿名答题会话，提交答案，启动和完成匿名游戏会话。匿名会话不写个人答题记录，不增加经验，不进入排行榜。

AI 解析、AI 对话、受保护文件、JupyterLab、个人进度和管理接口必须登录。

## 4. 内容模型

`learning_resource` 仍是章节内统一编排入口，但不同资源的业务明细拆分维护：

- `QUESTION` 资源通过 `question_set.resource_id` 指向一个题组；题组再关联多道 `question_bank`。
- `GAME` 资源通过 `game_definition.resource_id` 指向游戏定义；定义拥有多个 `game_version`。
- 视频、代码、Notebook 继续通过 `file_resource_id` 绑定上传文件。

保留 `question_detail` 和旧 `/api/learning/questions/{resourceId}/submit` 仅用于兼容旧测试和迁移过渡。新页面不得继续按“一资源一道题”开发。

## 5. 题库业务

### 5.1 题型

- `SINGLE`
- `MULTIPLE`
- `TRUE_FALSE`
- `FILL_BLANK`

多选判分忽略顺序；填空先去首尾空格、合并连续空白并忽略英文大小写。同义答案用 `|`，多空用 `;;`。

### 5.2 会话

每次开始题组或随机练习都会创建 `question_session`，并把本次实际抽到的题固定写入 `question_session_item`。这样刷新、重试接口和服务器多实例环境不会重新随机。

会话默认 24 小时过期。绑定用户的会话只能由同一用户访问；匿名会话依靠高熵 UUID 标识。

### 5.3 奖励

每道题首次答对后写入 `experience_log`：

```text
source_type = QUESTION_ITEM
source_id   = question_bank.id
```

已存在同一用户、同一题目的流水时奖励为 0。答错只记录结果，不扣经验。题组本身不再额外重复发经验。

### 5.4 导入

导入分两步：

1. `preview`：解析、校验、保存临时批次和图片资源，绝不写正式题目。
2. `commit`：管理员确认后在单个数据库事务中写入，状态统一为 `DRAFT`。

预检报告保存在 `question_import_batch`，默认 24 小时过期。ZIP 受条目数和总解压体积限制，并进行规范化路径检查。

## 6. 游戏业务

### 6.1 包校验

游戏上传必须包含根目录 `game-manifest.json`。后端校验编码、语义化版本、入口文件、运行方式、权限、服务地址、危险扩展名、Zip Slip、压缩炸弹和本地专用地址。

版本目录：

```text
${GAME_STORAGE_DIR}/{gameCode}/{version}/
```

同一 `gameCode + version` 不可覆盖。上传只创建草稿版本，管理员调用激活接口后才成为当前活动版本。

### 6.2 运行会话

启动游戏生成 `game_session.id` 和随机 `nonce`，有效期 4 小时。Vue 把二者传给 iframe，游戏 SDK 完成后通过 `postMessage` 返回。Vue 校验 iframe 来源、session 和 nonce，再由父页面调用后端。

游戏 iframe 使用不含 `allow-same-origin` 的 sandbox，因此不能读取父页面 `localStorage`，不会接触 JWT。

### 6.3 完成与奖励

后端以活动版本的 `pass_score` 判定。登录学生的每次挑战写入 `game_attempt`，同时保存 `game_session_id` 和 `game_version_id`。游戏资源经验仍按资源只奖励一次；失败不扣经验。

## 7. 文件与独立服务

- 普通上传：`${UPLOAD_DIR}`。
- 游戏：`${GAME_STORAGE_DIR}`。
- 题目图片：`${QUESTION_ASSET_DIR}`。
- 人脸服务：`face-service` FastAPI + OpenCV LBPH，Spring Boot 不处理图片模型训练。
- JupyterHub：独立服务，Spring Boot 负责 OAuth2 和一次性 SSO 票据。

所有管理员上传目录必须映射到宿主机目录或 Docker Volume，不能写入 JAR。

## 8. 关键配置

```yaml
app:
  storage:
    upload-dir: ${UPLOAD_DIR:uploads-new}
    game-dir: ${GAME_STORAGE_DIR:../game-content}
    question-asset-dir: ${QUESTION_ASSET_DIR:../question-assets}
  content-import:
    max-archive-entries: ${CONTENT_MAX_ARCHIVE_ENTRIES:2000}
    max-uncompressed-bytes: ${CONTENT_MAX_UNCOMPRESSED_BYTES:1073741824}
```

正式环境还必须配置 MySQL、QQ 邮箱、公开域名、OAuth2、Kimi 和 JupyterHub 变量，详见《部署架构说明》。

## 9. 本地运行与测试

```powershell
cd D:\lhr\Desktop\ai\new-ai\backend
mvn spring-boot:run
```

默认地址 `http://localhost:8099`，Swagger 为 `/swagger-ui.html`。

```powershell
mvn test
mvn -DskipTests package
```

测试覆盖旧接口兼容、题目答案隐藏、题组游客会话、单题奖励幂等、游戏会话、管理员模板下载和导入预检。

## 10. 开发约束

- 所有外部输入先校验，再进入事务。
- 题目答案和解析不得出现在未作答的学生响应中。
- 游戏包路径必须 `normalize` 后确认仍位于内容根目录。
- 文件删除在数据库提交后执行；导入事务回滚时清理新目录。
- 不允许游戏 iframe 持有 JWT。
- 新增题型、Manifest 字段、表或接口时必须同步修改模板、前端和 `docs/gaixie`、`new-ai/docs`。

## 11. 旧版课程内容迁移

`LegacyContentMigrationService` 负责读取 `${LEGACY_CONTENT_DIR}/manifest.json`，按稳定迁移键依次处理文件、分类、课程、章节、资源、题目、题组和游戏。`StoragePathResolver` 统一解析可配置路径，避免 JAR 工作目录变化导致文件找不到。

实现约束：

- 预检完成前不允许进入写事务。
- 每个对象写入 `content_migration_record`，重复执行更新原目标。
- 接管已有对象时按稳定编码和显式别名匹配，出现多个候选立即失败。
- 文件大小和 SHA-256 必须等于清单。
- 受管文件使用 `legacy/{hash前两位}/{hash}.{ext}`，只清理迁移命名空间中的孤儿。
- 游戏定义与版本必须关联现有课程 `GAME` 资源，活动版本统一发布。
- 执行响应返回数据库实际数量，不能只根据循环次数宣称成功。

核心集成测试为 `LegacyContentMigrationIntegrationTest`，覆盖首次迁移、二次幂等、已有课程接管、文件原 ID 更新和受管孤儿清理。

## 12. 变更记录

- 2026-07-12：题目从单资源明细升级为题库、题组和答题会话；增加 XLSX/ZIP 导入。
- 2026-07-12：游戏升级为标准包、多版本、运行会话和独立人脸服务；迁入八个旧游戏。
- 2026-07-12：明确 API 401/403 语义，配合前端隔离学生与管理员 JWT 会话。
- 2026-07-15：新增清单驱动的完整旧课程迁移、路径解析、迁移登记和受管文件清理。
- 2026-07-15：MySQL 初始化脚本改为遵循 `MYSQL_DATABASE/DB_NAME` 当前库，并通过非默认库名空库回归。
