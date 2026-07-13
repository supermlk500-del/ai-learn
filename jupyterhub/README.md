# JupyterHub 独立实验服务

本目录提供方案 A 的本地实现：JupyterHub 使用 Spring Boot OIDC 登录，DockerSpawner 为每名学生启动独立 JupyterLab 容器，并使用独立 Docker Volume 保存工作目录。

启动前需要 Docker Desktop。项目根目录执行：

```bash
docker compose up -d mysql jupyterhub
```

首次启动会拉取 `quay.io/jupyter/scipy-notebook:python-3.12`。访问平台并登录学生账号，从 Notebook 实验资源点击“启动实验”，后端一次性 SSO 票据会建立 OAuth2 会话，然后自动进入 `http://localhost:8000`。

关键隔离规则：

- 用户容器名：`python-ai-lab-student-{userId}`。
- 用户卷：`python-ai-user-student-{userId}`，可读写并持久化。
- 课程 Notebook 随实验镜像发布，在学生容器内以只读权限保存到 `/home/jovyan/course`。
- OAuth client secret 仅存在于 Spring Boot 与 JupyterHub 服务端环境变量中。
