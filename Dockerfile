FROM eclipse-temurin:21-jre-alpine

ARG APP_VERSION=dev
ARG APP_JAR=web/build/libs/web.jar

LABEL org.opencontainers.image.title="ChoreDebt web" \
      org.opencontainers.image.description="Group debts and household chores web/API" \
      org.opencontainers.image.version="${APP_VERSION}" \
      org.opencontainers.image.source="https://git.sourcecraft.dev/nasevich-vlasd-03/choredebt"

WORKDIR /app

COPY ${APP_JAR} /app/choredebt.jar

USER 10001:10001

EXPOSE 8080

HEALTHCHECK --interval=15s --timeout=5s --start-period=180s --retries=6 \
    CMD wget -q --spider http://127.0.0.1:8080/ || exit 1

ENTRYPOINT ["java", "-jar", "/app/choredebt.jar"]
