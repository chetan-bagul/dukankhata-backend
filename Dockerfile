FROM eclipse-temurin:25-jre-noble

RUN apt-get update \
    && DEBIAN_FRONTEND=noninteractive apt-get upgrade -y \
    && apt-get clean \
    && rm -rf /var/lib/apt/lists/*

WORKDIR /app

COPY --chown=10001:10001 target/demo-0.0.1-RC6.jar /app/api.jar

USER 10001:10001

EXPOSE 8080

ENTRYPOINT ["java","-XX:MaxRAMPercentage=55","-XX:+ExitOnOutOfMemoryError","-Duser.timezone=UTC","-jar","/app/api.jar"]
