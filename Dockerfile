# 两阶段构建：第一阶段编译，第二阶段只保留运行时，镜像更小
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /build
COPY pom.xml .
RUN mvn -B dependency:go-offline
COPY src ./src
RUN mvn -B clean package -DskipTests

FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /build/target/ai_date-1.0-SNAPSHOT.jar app.jar
EXPOSE 8080
# API Key 通过环境变量传入，不写进镜像
ENV LLM_API_KEY=""
ENTRYPOINT ["java", "-jar", "app.jar"]
