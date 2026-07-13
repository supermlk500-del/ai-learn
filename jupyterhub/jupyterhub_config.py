import os


c = get_config()  # noqa: F821

c.JupyterHub.bind_url = "http://0.0.0.0:8000"
c.JupyterHub.hub_ip = "0.0.0.0"
c.JupyterHub.hub_connect_url = os.getenv("JUPYTERHUB_HUB_CONNECT_URL", "http://jupyterhub:8081")
c.JupyterHub.authenticator_class = "generic-oauth"

c.GenericOAuthenticator.client_id = os.getenv("JUPYTERHUB_CLIENT_ID", "jupyterhub")
c.GenericOAuthenticator.client_secret = os.getenv("JUPYTERHUB_CLIENT_SECRET", "jupyterhub-local-secret")
c.GenericOAuthenticator.oauth_callback_url = os.getenv(
    "JUPYTERHUB_CALLBACK_URL", "http://localhost:8000/hub/oauth_callback"
)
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

c.JupyterHub.spawner_class = "dockerspawner.DockerSpawner"
c.DockerSpawner.image = os.getenv("JUPYTERLAB_IMAGE", "python-ai-platform-jupyterlab:local")
c.DockerSpawner.name_template = "python-ai-lab-{username}"
c.DockerSpawner.network_name = os.getenv("DOCKER_NETWORK_NAME", "new-ai_default")
c.DockerSpawner.use_internal_ip = True
c.DockerSpawner.remove = True
c.DockerSpawner.pull_policy = "ifnotpresent"
c.DockerSpawner.notebook_dir = "/home/jovyan"
c.DockerSpawner.volumes = {
    "python-ai-user-{username}": {"bind": "/home/jovyan/work", "mode": "rw"},
}
c.Spawner.default_url = "/lab"
c.Spawner.http_timeout = 120
c.Spawner.start_timeout = 120

c.JupyterHub.cookie_secret_file = "/data/jupyterhub_cookie_secret"
c.JupyterHub.db_url = "sqlite:////data/jupyterhub.sqlite"
