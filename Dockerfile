# Laufzeit-Image. Vorher bauen: ./bauen.sh (Werkzeug-Image + JAR + Tests)
FROM hausakte-werkzeuge:latest
RUN useradd --system --uid 10001 hausakte && mkdir -p /data && chown hausakte /data
USER hausakte
WORKDIR /app
COPY target/hausakte-*.jar /app/hausakte.jar
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=70", "-XX:+UseSerialGC", "-jar", "/app/hausakte.jar"]
