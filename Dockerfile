FROM eclipse-temurin:21-jdk
WORKDIR /app
COPY . .
RUN javac Medicine.java MedicineService.java AlertService.java Main.java
CMD ["java", "-Djava.awt.headless=true", "Main"]
