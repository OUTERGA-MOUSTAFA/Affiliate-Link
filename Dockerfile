# Étape 1 : build avec Maven (image jetable)
FROM eclipse-temurin:17-jdk AS build
WORKDIR /src
COPY .mvn .mvn
COPY mvnw pom.xml ./
RUN ./mvnw -q dependency:go-offline          # couche cachée tant que pom.xml ne change pas
COPY src src
RUN ./mvnw -q package -DskipTests             # les tests tournent dans la CI, pas ici

# Étape 2 : image d'exécution (JRE seul, utilisateur non-root)
FROM eclipse-temurin:17-jre
RUN useradd --system --uid 10001 app
WORKDIR /app
COPY --from=build /src/target/affiliateLink-0.0.1-SNAPSHOT.war app.war
USER app
EXPOSE 8080 8081
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "app.war"]