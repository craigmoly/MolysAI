# Standalone Docker build runner for MolysAI (zero GitHub Actions required).
# Provides OpenJDK 21, Android SDK 36, Build Tools 36.0.0, git, and the HTTP build API.

FROM eclipse-temurin:21-jdk-jammy

ARG CMDLINE_TOOLS_VERSION=11076708
ENV ANDROID_HOME=/opt/android-sdk \
    ANDROID_SDK_ROOT=/opt/android-sdk \
    DEBIAN_FRONTEND=noninteractive \
    PORT=8787 \
    WORK_DIR=/var/lib/molys-builds \
    GRADLE_USER_HOME=/var/cache/gradle \
    JAVA_OPTS="-Xmx2g"

ENV PATH="${PATH}:${ANDROID_HOME}/cmdline-tools/latest/bin:${ANDROID_HOME}/platform-tools"

RUN apt-get update && apt-get install -y --no-install-recommends \
    ca-certificates \
    curl \
    git \
    unzip \
    python3 \
    && curl -fsSL https://deb.nodesource.com/setup_22.x | bash - \
    && apt-get install -y --no-install-recommends nodejs \
    && rm -rf /var/lib/apt/lists/*

RUN mkdir -p "${ANDROID_HOME}/cmdline-tools" \
    && curl -fsSL "https://dl.google.com/android/repository/commandlinetools-linux-${CMDLINE_TOOLS_VERSION}_latest.zip" -o /tmp/cmdline-tools.zip \
    && unzip -q /tmp/cmdline-tools.zip -d "${ANDROID_HOME}/cmdline-tools" \
    && mv "${ANDROID_HOME}/cmdline-tools/cmdline-tools" "${ANDROID_HOME}/cmdline-tools/latest" \
    && rm -f /tmp/cmdline-tools.zip

RUN yes | sdkmanager --licenses > /dev/null \
    && sdkmanager \
      "platform-tools" \
      "platforms;android-36" \
      "build-tools;36.0.0"

# Run as an unprivileged user inside the container
RUN groupadd --system molys && useradd --system --gid molys --home-dir /app --create-home molys \
    && mkdir -p "${WORK_DIR}" "${GRADLE_USER_HOME}" \
    && chown -R molys:molys /app "${WORK_DIR}" "${GRADLE_USER_HOME}" "${ANDROID_HOME}"

WORKDIR /app
COPY --chown=molys:molys server.js ./server.js

USER molys
VOLUME ["${WORK_DIR}", "${GRADLE_USER_HOME}"]
EXPOSE 8787

HEALTHCHECK --interval=30s --timeout=5s --start-period=10s --retries=3 \
  CMD curl -fsS "http://127.0.0.1:${PORT}/health" || exit 1

CMD ["node", "server.js"]
