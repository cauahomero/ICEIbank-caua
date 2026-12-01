# Etapa 1: compila o jar com Maven. O pom vem antes do código para as dependências
# ficarem numa camada própria, reaproveitada enquanto o pom.xml não mudar.
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /src
COPY pom.xml .
RUN mvn -q -B dependency:go-offline
COPY src ./src
RUN mvn -q -B -DskipTests package

# Etapa 2: só o JRE e o jar (sem Maven nem código-fonte), bem menor.
FROM eclipse-temurin:17-jre-alpine
WORKDIR /app
COPY --from=build /src/target/agencia-1.0.0.jar app.jar
# Estado e logs ficam em /dados, que o docker-compose.yml liga a um volume
ENV DATA_DIR=/dados
VOLUME /dados
ENTRYPOINT ["java", "-Dsun.stdout.encoding=UTF-8", "-jar", "app.jar"]
