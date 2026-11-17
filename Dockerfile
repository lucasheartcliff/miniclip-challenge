# Generic image for any application module.
# JAVA_VERSION and MAVEN_VERSION come from .tool-versions (synced into .env by setup.sh).
ARG JAVA_VERSION
ARG MAVEN_VERSION

FROM maven:${MAVEN_VERSION}-eclipse-temurin-${JAVA_VERSION} AS build
ARG MODULE
WORKDIR /src
COPY . .
RUN mvn -B -q -pl ${MODULE} -am package -DskipTests

FROM eclipse-temurin:${JAVA_VERSION}-jre
ARG MODULE
ARG MAIN_CLASS
ENV MAIN_CLASS=${MAIN_CLASS}
WORKDIR /app
COPY --from=build /src/common/target/common-*-SNAPSHOT.jar /app/
COPY --from=build /src/${MODULE}/target/${MODULE}-*-SNAPSHOT.jar /app/
ENTRYPOINT ["sh", "-c", "exec java -cp '/app/*' \"$MAIN_CLASS\""]
