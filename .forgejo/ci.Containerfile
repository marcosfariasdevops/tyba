# why: the check job's tools and the libraries the desktop tests load, installed once instead of on every run
# (about 95 s a job); scripts/ci-image.sh builds it on the runner's host under the tag .forgejo/workflows/mstack.yml names
FROM docker.io/library/eclipse-temurin:25-jdk-noble
RUN apt-get update -qq \
 && apt-get install -y -qq --no-install-recommends git curl unzip ca-certificates libgl1 libx11-6 libxext6 libxrender1 libxtst6 libxi6 \
 && rm -rf /var/lib/apt/lists/*
ARG GITLEAKS=8.30.1
RUN curl -sSL "https://github.com/gitleaks/gitleaks/releases/download/v$GITLEAKS/gitleaks_${GITLEAKS}_linux_x64.tar.gz" | tar xz -C /usr/local/bin gitleaks
