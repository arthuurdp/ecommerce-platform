# syntax=docker/dockerfile:1
#
# One Dockerfile for every Spring Boot app in the repository.
# Build from the repository root and pass the module path:
#   docker build -f docker/spring-app.Dockerfile --build-arg MODULE=services/auth-service .

# ---------- Stage 1: build the jar with Maven ----------
FROM eclipse-temurin:21-jdk AS build
ARG MODULE
WORKDIR /workspace

# Maven wrapper and root POM first, so these layers are cached between builds.
COPY mvnw pom.xml ./
COPY .mvn .mvn
RUN chmod +x mvnw

# All module sources: the reactor needs every module's pom.xml to resolve the build.
# .dockerignore keeps docs, deployment files, build output and secrets out.
COPY . .

# Build only the requested module (and what it depends on). The cache mount
# keeps downloaded dependencies between image builds.
RUN --mount=type=cache,target=/root/.m2,sharing=locked \
    ./mvnw -B -q -pl ${MODULE} -am package -DskipTests

# Split the fat jar into layers: dependencies change rarely, application code often.
RUN java -Djarmode=tools -jar ${MODULE}/target/*.jar extract --layers --launcher --destination /extracted

# ---------- Stage 2: small runtime image ----------
FROM eclipse-temurin:21-jre AS runtime

# curl is used by Docker / Compose health checks.
RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/*

# Never run the app as root.
RUN groupadd --system spring && useradd --system --gid spring --no-create-home spring

WORKDIR /app
# Least-changing layers first, so a code-only change rebuilds only the last layer.
COPY --from=build /extracted/dependencies/ ./
COPY --from=build /extracted/spring-boot-loader/ ./
COPY --from=build /extracted/snapshot-dependencies/ ./
COPY --from=build /extracted/application/ ./

# Size the heap from the container memory limit instead of the host's RAM.
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError"

USER spring
ENTRYPOINT ["java", "org.springframework.boot.loader.launch.JarLauncher"]
