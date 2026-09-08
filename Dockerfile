FROM eclipse-temurin:21-jre-alpine

ARG APP_VERSION=dev

LABEL org.opencontainers.image.title="ChoreDebt" \
      org.opencontainers.image.description="Group debts and household chores service" \
      org.opencontainers.image.version="${APP_VERSION}" \
      org.opencontainers.image.source="https://git.sourcecraft.dev/nasevich-vlasd-03/choredebt"

WORKDIR /app

COPY bootstrap/build/libs/bootstrap.jar /app/choredebt.jar

USER 10001:10001

EXPOSE 8080

HEALTHCHECK --interval=15s --timeout=5s --start-period=180s --retries=6 \
    CMD wget -q --spider http://127.0.0.1:8080/ || exit 1

ENTRYPOINT ["java", "-jar", "/app/choredebt.jar"]
