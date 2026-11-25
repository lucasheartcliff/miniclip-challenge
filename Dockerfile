# Runtime image for one Java module. The JDK version is never written here: it comes from
# .tool-versions through JAVA_VERSION (setup.sh puts it in .env, docker-compose passes it).
#
#   docker build --build-arg JAVA_VERSION=21 --build-arg MODULE=generator .
#
# The module jar must already be built (mvn package).
ARG JAVA_VERSION
FROM eclipse-temurin:${JAVA_VERSION}-jre

ARG MODULE
WORKDIR /app
# Run as a non-root user.
RUN useradd --system --no-create-home app \
    # A new named volume copies the owner of this directory, so the app can write Parquet to it.
    && mkdir -p /data/output /data/checkpoints && chown app /data/output /data/checkpoints
COPY ${MODULE}/target/${MODULE}-*.jar /app/app.jar
USER app
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
