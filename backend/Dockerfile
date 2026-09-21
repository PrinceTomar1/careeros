FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn -q -B dependency:go-offline
COPY src ./src
RUN mvn -q -B package -DskipTests

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
COPY --from=build /app/target/*.jar app.jar
EXPOSE 8080
# Tuned for fast cold starts on CPU-throttled/low-memory hosts (e.g. Render's free tier):
# -TieredStopAtLevel=1 skips C2 JIT compilation (startup code never gets hot enough to benefit from it),
# SerialGC avoids G1's background threads contending for a fractional vCPU, and the heap/metaspace
# caps keep the JVM inside a 512MB container instead of relying on container-memory auto-detection.
ENTRYPOINT ["java", \
  "-XX:TieredStopAtLevel=1", \
  "-XX:CICompilerCount=1", \
  "-XX:+UseSerialGC", \
  "-Xshare:auto", \
  "-Xmx384m", \
  "-XX:MaxMetaspaceSize=160m", \
  "-jar", "/app/app.jar"]
