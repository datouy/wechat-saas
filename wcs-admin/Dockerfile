FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml ./
COPY wcs-common/pom.xml wcs-common/pom.xml
COPY wcs-framework/pom.xml wcs-framework/pom.xml
COPY wcs-system/pom.xml wcs-system/pom.xml
COPY wcs-commerce/pom.xml wcs-commerce/pom.xml
COPY wcs-engagement/pom.xml wcs-engagement/pom.xml
COPY wcs-wechat/pom.xml wcs-wechat/pom.xml
COPY wcs-admin/pom.xml wcs-admin/pom.xml
RUN mvn -B -ntp -DskipTests dependency:go-offline
COPY . .
RUN mvn -B -ntp -DskipTests package

FROM eclipse-temurin:21-jre
WORKDIR /app
RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && groupadd --system app \
    && useradd --system --gid app --home-dir /app app
COPY --from=build /app/wcs-admin/target/wcs-admin.jar app.jar
ENV TZ=Asia/Shanghai \
    JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75.0 -Dfile.encoding=UTF-8"
RUN chown app:app /app/app.jar
USER app
EXPOSE 8080
HEALTHCHECK --interval=15s --timeout=5s --start-period=45s --retries=10 \
  CMD curl -fsS http://127.0.0.1:8080/actuator/health/readiness || exit 1
ENTRYPOINT ["java", "-jar", "app.jar"]

