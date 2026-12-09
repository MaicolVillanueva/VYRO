# Etapa 1: compilar con Java 21 (coincide con java.version del pom)
FROM eclipse-temurin:21-jdk AS build
WORKDIR /app
COPY . .
RUN sed -i 's/\r$//' mvnw && chmod +x mvnw
RUN ./mvnw -B -DskipTests package

# Etapa 2: imagen liviana para Render / contenedores de 512 MB
FROM eclipse-temurin:21-jre
WORKDIR /app

RUN groupadd --system vyro \
    && useradd --system --gid vyro --home-dir /app --shell /usr/sbin/nologin vyro \
    && mkdir -p /app/uploads \
    && chown -R vyro:vyro /app

COPY --from=build --chown=vyro:vyro /app/target/*.jar app.jar

ENV SPRING_PROFILES_ACTIVE=prod
ENV PORT=8080

EXPOSE 8080
USER vyro

HEALTHCHECK --interval=30s --timeout=5s --start-period=60s --retries=3 \
    CMD ["bash", "-c", "exec 3<>/dev/tcp/127.0.0.1/${PORT:-8080}"]

ENTRYPOINT ["java", "-Xms128m", "-Xmx320m", "-XX:+UseSerialGC", "-jar", "/app/app.jar"]
