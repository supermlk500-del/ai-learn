# JupyterHub 集成说明

> 实现状态（2026-08-05）：方案 A 已落地。Spring Boot 已集成 Authorization Server，JupyterHub 已配置 `generic-oauth` + DockerSpawner；平台通过 2 分钟一次性 SSO 票据建立 Spring 会话，然后自动进入 OAuth2 Authorization Code 流程，无需学生再次输入密码。`jupyterhub/` 目录和根目录 `docker-compose.yml` 提供本地启动配置，但后端全量测试当前仍受游戏包哈希不一致阻断。

## 1. 集成目标

新版平台保留 JupyterHub/JupyterLab 实验环境，并采用独立服务部署。

目标：

- Spring Boot 平台负责用户登录和 OAuth2 授权。
- JupyterHub 作为 OAuth2 Client。
- 学生点击实验后进入自己的 JupyterLab。
- 不同学生使用独立容器和独立持久化工作目录。
- 课程 Notebook 由后台管理。

## 2. 推荐方案

采用方案 A：

```text
Vue 前端
  -> Spring Boot
  -> OAuth2 Authorization Server
  -> JupyterHub OAuth Client
  -> DockerSpawner
  -> 用户独立 JupyterLab 容器
```

## 3. 登录流程

```mermaid
sequenceDiagram
    participant U as 学生
    participant V as Vue前端
    participant B as SpringBoot
    participant H as JupyterHub
    participant C as JupyterLab容器

    U->>V: 点击进入实验
    V->>B: POST /api/jupyter/labs/{id}/launch
    B-->>V: 返回 JupyterHub 启动地址
    V->>H: 打开 JupyterHub
    H->>B: 跳转 OAuth2 授权
    B->>B: 校验平台登录态
    B-->>H: 返回授权码
    H->>B: 换取 access_token
    H->>B: 获取 userinfo
    H->>C: 启动用户容器
    C-->>U: 打开 JupyterLab
```

## 4. Spring Boot 端职责

Spring Boot 需要提供：

- `/oauth2/authorize`
- `/oauth2/token`
- `/oauth2/jwks`
- `/userinfo`
- JupyterHub client 注册。
- 当前登录用户到 OAuth2 用户信息的映射。
- 实验资源管理。
- 实验启动 URL 生成。
- 实验完成状态记录。

## 5. OAuth2 用户信息

`/userinfo` 返回示例：

```json
{
  "sub": "1",
  "username": "13800000000",
  "nickname": "学生",
  "role": "STUDENT"
}
```

JupyterHub 使用 `username` 或 `sub` 作为用户标识。

推荐使用稳定的内部用户 ID 生成 Jupyter 用户名：

```text
student-{userId}
```

避免手机号变更影响实验目录。

## 6. JupyterHub 配置要点

当前仓库的实际配置如下，变量名和容器地址不要替换为旧示例中的占位值：

```python
import os

c.JupyterHub.authenticator_class = "generic-oauth"
c.GenericOAuthenticator.client_id = os.getenv("JUPYTERHUB_CLIENT_ID", "jupyterhub")
c.GenericOAuthenticator.client_secret = os.getenv("JUPYTERHUB_CLIENT_SECRET", "jupyterhub-local-secret")
c.GenericOAuthenticator.authorize_url = os.getenv(
    "OAUTH2_AUTHORIZE_URL", "http://localhost:8099/oauth2/authorize"
)
c.GenericOAuthenticator.token_url = os.getenv(
    "OAUTH2_TOKEN_URL", "http://host.docker.internal:8099/oauth2/token"
)
c.GenericOAuthenticator.userdata_url = os.getenv(
    "OAUTH2_USERINFO_URL", "http://host.docker.internal:8099/userinfo"
)
c.GenericOAuthenticator.username_claim = "username"
c.GenericOAuthenticator.scope = ["openid", "profile"]
c.GenericOAuthenticator.allow_all = True
c.GenericOAuthenticator.auto_login = True
```

实际路径以 Spring Authorization Server 配置为准。

## 7. DockerSpawner 用户隔离

每个用户一个容器：

```python
c.JupyterHub.spawner_class = "dockerspawner.DockerSpawner"
c.DockerSpawner.image = "python-ai-platform-jupyterlab:local"
c.DockerSpawner.name_template = "python-ai-lab-{username}"
c.DockerSpawner.network_name = "new-ai_default"
c.DockerSpawner.notebook_dir = "/home/jovyan"
```

每个用户一个持久化目录：

```python
c.DockerSpawner.volumes = {
    "python-ai-user-{username}": {
        "bind": "/home/jovyan/work",
        "mode": "rw",
    },
}
```

说明：

- 用户工作目录可读写。
- 课程目录只读，防止学生改动公共 Notebook。
- 课程镜像在构建时把 `jupyterhub/course` 复制到 `/home/jovyan/course` 并设置为只读。
- 学生可以复制课程 Notebook 到自己的工作目录后修改；工作目录使用 `python-ai-user-{username}` 独立卷。

## 8. Notebook 资源管理

后台维护实验资源：

- 标题。
- 描述。
- 所属分类、课程、章节。
- Notebook 文件。
- JupyterHub 内部路径。
- 难度。
- 经验。
- 排序。

Spring Boot 上传 Notebook 后，需要同步到 JupyterHub 可读课程目录，例如：

```text
/home/jovyan/course/{courseCode}/{notebookName}.ipynb
```

## 9. 实验启动 URL

后端根据实验配置生成：

```text
${PUBLIC_BASE_URL}/hub/user-redirect/lab/tree/course/{courseCode}/{notebookName}.ipynb
```

前端新窗口打开该地址。

## 10. 实验完成规则

第一版采用用户主动完成：

```http
POST /api/jupyter/labs/{labId}/complete
```

后端：

1. 校验用户登录。
2. 校验实验存在。
3. 校验用户等级。
4. 标记 `lab_progress.completed=true`。
5. 首次完成时发放经验。

## 11. 安全注意事项

- JupyterHub 必须通过 HTTPS 对外访问。
- OAuth client secret 不写入前端。
- JupyterHub 用户名必须由后端用户 ID 生成。
- 课程目录只读挂载。
- 用户目录独立卷。
- Cookie SameSite、Secure 配置要与域名和 HTTPS 保持一致。

## 12. 开发阶段本地运行

本地或单服务器部署时，JupyterHub 可以作为独立服务运行：

```text
Spring Boot: http://localhost:8099
Vue/Nginx: http://localhost:5173
JupyterHub: http://localhost:8000
MySQL: localhost:3306
```

当 Vue 和 Spring Boot 直接运行在宿主机的 `5173`、`8099` 时，使用独立的本地实验编排，避免启动第二套后端和 MySQL：

```bash
docker compose -f docker-compose.jupyter-dev.yml up -d --build
```

该编排把 JupyterHub 映射到宿主机 `8000`，浏览器授权地址使用 `http://localhost:8099`，JupyterHub 容器通过 `host.docker.internal:8099` 完成令牌交换和用户信息读取。首次构建完成后，可通过以下地址检查服务：

```text
http://localhost:8000/hub/health
```

停止本地实验服务：

```bash
docker compose -f docker-compose.jupyter-dev.yml down
```

需要保证：

- JupyterHub 能访问 Spring Boot OAuth2 端点。
- Spring Boot 中配置的 redirect_uri 与 JupyterHub 回调一致。
- 浏览器能访问 JupyterHub 地址。

## 13. 常见问题

| 问题 | 处理 |
| --- | --- |
| OAuth 回调失败 | 检查 redirect_uri 是否完全一致 |
| 用户重复登录异常 | 检查 username_key 和用户 ID 映射 |
| Notebook 文件不存在 | 检查 `/opt/course` 挂载和后台路径 |
| 学生文件丢失 | 检查 Docker volume 是否持久化 |
| iframe 或弹窗打不开 | 检查 CSP、SameSite、HTTPS 配置 |

## 14. 旧版课程 Notebook 迁移

本次已迁入并挂载 4 份课程 Notebook：

- `linear_regression_tutorial.ipynb`
- `CNNImage.ipynb`
- `MLPNumber.ipynb`
- `ShakespereRNN001.ipynb`

`tools/prepare_legacy_content_bundle.py` 会清空旧执行输出、补充稳定单元 ID，并同步到 `jupyterhub/course/`。`Dockerfile.lab` 已安装 TensorFlow；CNN 优先使用本地 CIFAR-10 缓存，缺失时使用 sklearn 内置 digits，RNN 优先使用本地 Shakespeare 缓存，缺失时使用内置文本，因此服务器无外网也能完成实验。

2026-07-15 已验证 4 份 Notebook 全量执行无单元错误，并验证 Spring Boot 一次性 SSO、JupyterHub OAuth2、学生独立容器和课程目录只读挂载。更新 Notebook 后必须重建 `python-ai-platform-jupyterlab:local` 并重新执行四份实验。
