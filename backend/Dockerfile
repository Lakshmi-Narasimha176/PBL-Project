FROM maven:3.10.2-eclipse-temurin-25-noble AS build
WORKDIR /workspace/backend
COPY backend/pom.xml ./pom.xml
COPY backend/src ./src
RUN mvn -B -Dmaven.test.skip=true package

FROM eclipse-temurin:25-jre-noble
RUN apt-get update \
    && apt-get install -y --no-install-recommends gosu \
    && rm -rf /var/lib/apt/lists/* \
    && groupadd --gid 10001 smartstock \
    && useradd --uid 10001 --gid 10001 --home-dir /nonexistent --shell /usr/sbin/nologin smartstock
WORKDIR /app
COPY --from=build /workspace/backend/target/smartstock-backend-0.1.0-SNAPSHOT.jar /app/smartstock-backend.jar
COPY deploy/render/backend-entrypoint.sh /usr/local/bin/smartstock-entrypoint
RUN chmod 0555 /usr/local/bin/smartstock-entrypoint
ENV SERVER_ADDRESS=0.0.0.0
ENV INVOICE_STORAGE_DIRECTORY=/var/data/smartstock/invoices
EXPOSE 10000
ENTRYPOINT ["/usr/local/bin/smartstock-entrypoint"]
