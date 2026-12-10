# ─── Development stage with hot reload ───────────────────────────────────────
FROM eclipse-temurin:21-jdk-jammy AS dev

WORKDIR /app

# Copy Maven wrapper and pom.xml first to cache dependency resolution layer
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
RUN chmod +x mvnw && ./mvnw dependency:resolve -q

# Source code is mounted at runtime via volume — no COPY src here
EXPOSE 8000

# spring-boot:run keeps two JVMs alive: Maven itself and the forked application.
# Maven only compiles and waits, so it gets a small heap and the C1 compiler only.
# The application JVM gets its own cap through JAVA_DEV_OPTS (override in compose).
ENV MAVEN_OPTS="-Xms32m -Xmx256m -XX:+UseSerialGC -XX:TieredStopAtLevel=1 -Xss512k"
ENV JAVA_DEV_OPTS="-Xms128m -Xmx512m -XX:+UseSerialGC -XX:TieredStopAtLevel=1 -Xss512k"

# Hot reload: docker/dev-run.sh recompiles src/ when it changes and then triggers a
# DevTools restart. The source volume must be mounted at /app/src when running.
COPY docker/dev-run.sh /usr/local/bin/dev-run.sh
RUN chmod +x /usr/local/bin/dev-run.sh
CMD ["/usr/local/bin/dev-run.sh"]


# ─── Production build stage ───────────────────────────────────────────────────
FROM eclipse-temurin:21-jdk-jammy AS builder

WORKDIR /app

COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
RUN chmod +x mvnw && ./mvnw dependency:resolve -q

COPY src ./src
RUN ./mvnw package -DskipTests -q


# ─── Production runtime stage ─────────────────────────────────────────────────
FROM eclipse-temurin:21-jre-jammy AS prod

WORKDIR /app

# Numeric uid/gid: Kubernetes runAsNonRoot can only verify a numeric user.
RUN addgroup --system --gid 10001 appgroup && adduser --system --uid 10001 --ingroup appgroup appuser
USER 10001:10001

COPY --from=builder /app/target/*.jar app.jar

EXPOSE 8000

ENTRYPOINT ["java", "-jar", "app.jar"]
