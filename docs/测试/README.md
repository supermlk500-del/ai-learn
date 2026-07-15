# 领域大模型平台测试交付说明

本目录集中存放本轮用户视角验收测试的策略、用例、自动化脚本、执行结果与截图证据。测试入口从前端登录/注册开始，覆盖游客、学生和管理员全部可见功能，并补充接口、权限、数据一致性和异常场景验证。

## 目录结构

- `测试策略.md`：范围、环境、优先级、准入准出和风险说明。
- `功能拆解与测试用例.md`：按角色及业务流程拆解的测试用例库。
- `测试用例执行状态.md`：95条用例逐条对应通过、失败、部分通过或静态确认及证据。
- `缺陷报告.md`：实际执行后发现的问题、复现步骤和严重级别。
- `测试执行报告.md`：自动化和人工检查的执行结论。
- `脚本/api-regression.cjs`：接口、权限与核心业务回归脚本。
- `脚本/e2e-user-journey.cjs`：基于 Playwright 的真实浏览器用户旅程脚本。
- `脚本/security-negative.cjs`：账号安全、格式校验和异常语义负向脚本；`OBSERVED` 表示复现了缺陷。
- `脚本/auth-boundary.cjs`：短密码、错误码、重复手机/QQ、发送限流与伪造JWT边界回归。
- `脚本/jupyter-sso-smoke.cjs`：JupyterHub一次性SSO、OAuth和独立容器冒烟脚本。
- `脚本/admin-cascade.cjs`：验证删除含下级数据的分类时不遗留课程、章节或资源孤儿数据。
- `脚本/minimal-theme-audit.cjs`：读取浏览器计算样式，核对极简配色色值、无渐变、响应式与后台独立滚动。
- `脚本/guest-mode-regression.cjs`：验证从已有学生/管理员会话进入游客模式时只清理学生会话，不串用旧账号。
- `脚本/legacy-content-regression.cjs`：验证旧版 4 门课程、50 题、9 文件、8 游戏与经验幂等。
- `证据/`：JSON 原始结果、页面截图和浏览器日志。

旧内容迁移的环境级证据分别保存在 `legacy-content-regression-h2.json`、`legacy-content-regression-mysql.json`；Notebook 容器执行证据保存在 `notebook-execution-latest.json`，避免用单一“latest”文件混淆数据库场景。

## 注册规则基线

最低注册信息为：昵称、手机号、QQ 号、密码、QQ 邮箱验证码。学校、学院为选填。密码至少 6 位；手机号和 QQ 号不可重复；验证码需匹配用途、未过期且未使用。注册成功后自动登录，角色固定为 `STUDENT`，初始等级 Lv.1、经验值 0。

## 一键执行

先保证前端运行于 `http://localhost:5173`、后端运行于 `http://localhost:8099`，再执行：

```powershell
$node = 'C:\Users\lhr\.cache\codex-runtimes\codex-primary-runtime\dependencies\node\bin\node.exe'
$modules = 'C:\Users\lhr\.cache\codex-runtimes\codex-primary-runtime\dependencies\node\node_modules'
$env:NODE_PATH = "$modules;$modules\.pnpm\node_modules"
& $node .\docs\测试\脚本\api-regression.cjs
& $node .\docs\测试\脚本\e2e-user-journey.cjs
& $node .\docs\测试\脚本\security-negative.cjs
& $node .\docs\测试\脚本\auth-boundary.cjs
& $node .\docs\测试\脚本\jupyter-sso-smoke.cjs
& $node .\docs\测试\脚本\guest-mode-regression.cjs
& $node .\docs\测试\脚本\minimal-theme-audit.cjs
$env:LEGACY_MIGRATION_FIXTURE = 'adopted' # 空 MySQL 改为 clean
& $node .\docs\测试\脚本\legacy-content-regression.cjs
```

脚本使用唯一测试账号，执行结束后由管理员接口物理删除测试学生；后台临时分类、课程、章节和资源也会清理。
