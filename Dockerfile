FROM eclipse-temurin:18-jre

WORKDIR /app

COPY target/ChatServer-0.0.1-SNAPSHOT-jar-with-dependencies.jar app.jar
COPY chatserver.properties .
COPY odysseu.txt .

CMD ["java", "-jar", "app.jar", "chatserver.properties"]