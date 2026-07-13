# 人脸识别实验服务

该服务只负责“人脸识别训练实验”小游戏的图片样本、LBPH 模型训练和识别。平台业务、用户身份、经验发放仍由 Spring Boot 管理。

服务通过 Docker 内网运行，由 Nginx 将 `/game-services/face/` 反向代理到 `face-service:8001/`。训练数据和模型写入 `/data` 持久化卷，不写入容器镜像。

健康检查：`GET /health`

实验接口：

- `POST /api/datasets`
- `POST /api/train`
- `POST /api/recognize`
