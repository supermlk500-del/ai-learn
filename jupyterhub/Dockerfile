FROM jupyterhub/jupyterhub:5.3

RUN python -m pip install --no-cache-dir \
    oauthenticator==17.3.0 \
    dockerspawner==14.0.0

COPY jupyterhub_config.py /srv/jupyterhub/jupyterhub_config.py

CMD ["jupyterhub", "-f", "/srv/jupyterhub/jupyterhub_config.py"]
