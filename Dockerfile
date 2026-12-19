FROM eclipse-temurin:25-jdk-noble AS build
WORKDIR /workspace

RUN apt-get update \
    && apt-get install -y --no-install-recommends curl unzip \
    && rm -rf /var/lib/apt/lists/*

COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
RUN sed -i 's/\r$//' mvnw && chmod +x mvnw
COPY src/ src/
RUN ./mvnw -B -ntp -DskipTests package && cp target/*.jar /workspace/app.jar

FROM eclipse-temurin:25-jre-noble
WORKDIR /app
RUN groupadd --system atelier \
    && useradd --system --gid atelier --no-create-home atelier \
    && install -d -o atelier -g atelier /app/uploads/catalogo
COPY --from=build /workspace/app.jar /app/app.jar
USER atelier

EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
