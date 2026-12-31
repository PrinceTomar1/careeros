FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn -q -B dependency:go-offline
COPY src ./src
RUN mvn -q -B package -DskipTests \
    # Unpack into the plain-jar layout (app jar + lib/) that class data sharing needs: a CDS
    # archive can't map classes out of the nested jars inside a Spring Boot fat jar.
    && java -Djarmode=tools -jar target/careeros-backend-*.jar extract --destination /app/extracted \
    && mv /app/extracted/careeros-backend-*.jar /app/extracted/app.jar

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
RUN addgroup -S app && adduser -S -G app app
COPY --from=build /app/extracted /app

# Class data sharing (CDS) training run: start the application context once and record every
# class it loads into /app/app.jsa, so real startups map those classes from the archive instead
# of loading and verifying them again -- on a throttled free-tier CPU that is most of startup.
# It runs in this stage so the archive matches the exact JVM that uses it, with the same flags as
# the ENTRYPOINT. Lazy initialization is off for the training run only, so classes the app would
# otherwise first load on a visitor's first request are archived too. No database exists at
# build time, so the run skips what needs one (Flyway, schema validation, JDBC metadata lookups,
# the pool's first connection).
# The dump occasionally crashes the JVM (an intermittent HotSpot SIGSEGV seen in Render's builder),
# so it is retried, and if it never succeeds the image ships without the archive: startup is then
# slower, but a deploy never fails because of it.
RUN for attempt in 1 2 3; do \
        java -XX:ArchiveClassesAtExit=/app/app.jsa -Xlog:cds=off -Xlog:cds+dynamic=off \
            -XX:TieredStopAtLevel=1 -XX:CICompilerCount=1 -XX:+UseSerialGC -Xmx384m -XX:MaxMetaspaceSize=160m \
            -Dspring.context.exit=onRefresh \
            -Dspring.main.lazy-initialization=false \
            -Dspring.flyway.enabled=false \
            -Dspring.jpa.hibernate.ddl-auto=none \
            -Dspring.datasource.url=jdbc:postgresql://127.0.0.1:1/none \
            -Dspring.datasource.hikari.initialization-fail-timeout=-1 \
            -Dspring.jpa.properties.hibernate.boot.allow_jdbc_metadata_access=false \
            -Dspring.jpa.database-platform=org.hibernate.dialect.PostgreSQLDialect \
            -jar /app/app.jar > /tmp/cds-training.log 2>&1 \
        && test -s /app/app.jsa && echo "CDS archive created (attempt $attempt)" && break; \
        echo "CDS training run failed (attempt $attempt):"; tail -n 20 /tmp/cds-training.log; \
        rm -f /app/app.jsa /app/hs_err_pid*.log /app/core*; \
    done; \
    rm -f /tmp/cds-training.log; \
    (test -s /app/app.jsa || echo "WARNING: building without a CDS archive; the app will start more slowly"); \
    chown -R app:app /app
USER app

EXPOSE 8080
# Tuned for fast cold starts on CPU-throttled/low-memory hosts (e.g. Render's free tier):
# -TieredStopAtLevel=1 skips C2 JIT compilation (startup code never gets hot enough to benefit from it),
# SerialGC avoids G1's background threads contending for a fractional vCPU, and the heap/metaspace
# caps keep the JVM inside a 512MB container instead of relying on container-memory auto-detection.
# -XX:SharedArchiveFile maps the classes archived above; if the archive can't be used, the JVM
# logs a warning and starts normally without it.
ENTRYPOINT ["java", \
  "-XX:SharedArchiveFile=/app/app.jsa", \
  "-XX:TieredStopAtLevel=1", \
  "-XX:CICompilerCount=1", \
  "-XX:+UseSerialGC", \
  "-Xmx384m", \
  "-XX:MaxMetaspaceSize=160m", \
  "-jar", "/app/app.jar"]
