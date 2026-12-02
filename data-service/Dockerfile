# Lightweight runtime image for a single microservice.
# Prerequisite (run once from the project root):
#     mvn -DskipTests package
# The jar is then built in each module's target/ directory and copied here.
FROM eclipse-temurin:17-jre-alpine

WORKDIR /app

# spring-boot-maven-plugin:repackage leaves exactly one executable *.jar
# (the original is renamed to *.jar.original, which this glob ignores).
COPY target/*.jar app.jar

# Keep memory usage modest on limited hardware.
ENV JAVA_OPTS="-XX:MaxRAMPercentage=75 -XX:+UseG1GC -Xss512k"

ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar app.jar"]
