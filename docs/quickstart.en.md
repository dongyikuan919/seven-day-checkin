# Seven Day Check-in

[中文文档](../README.md)

Add daily check-ins to an existing **Java 8 / Spring Boot 2.7 MVC** app. The window runs from three days before today to three days after it. Users can check in today and make up a missed check-in from the previous three days. The app determines the date in a configurable time zone.

## Run the demo

Download the [demo JAR][demo] and run it with Java 8.

```sh
java -jar seven-day-checkin-demo-0.1.0.jar
```

Open [http://127.0.0.1:8080](http://127.0.0.1:8080). The demo runs locally with a sample account and an in-memory H2 database.

## Integrate into an application

1. Download the [Starter JAR][starter] and install it into your local Maven repository.

   ```sh
   mvn org.apache.maven.plugins:maven-install-plugin:3.1.4:install-file \
     -Dfile=seven-day-checkin-spring-boot-starter-0.1.0.jar
   ```

2. Add the dependency.

   ```xml
   <dependency>
       <groupId>io.github.dongyikuan919</groupId>
       <artifactId>seven-day-checkin-spring-boot-starter</artifactId>
       <version>0.1.0</version>
   </dependency>
   ```

3. Apply the [database migration](../starter/src/main/resources/db/seven-day-checkin.sql). The Starter uses your JDBC data source and identifies users through the authenticated servlet principal. Applications with custom authentication can supply a `CheckInUserResolver` bean. Send requests through your application's existing CSRF protection when using session or cookie authentication.

Use `GET /api/check-in` to load the window. Submit an ISO date as `{"date":"2026-12-08"}` to `POST /api/check-in/sign` to check in or `POST /api/check-in/make-up` to record a missed day. Use `seven-day-checkin.zone-id` to override the default `Asia/Shanghai` time zone.

The tests use H2. The [README](../README.md#http-api) lists the API response states and error codes. [Spring Boot 2.7.18 was the last open-source release of Spring Boot 2.x.](https://spring.io/blog/2023/11/23/spring-boot-2-7-18-available-now/)

[demo]: https://github.com/dongyikuan919/seven-day-checkin/releases/download/v0.1.0/seven-day-checkin-demo-0.1.0.jar
[starter]: https://github.com/dongyikuan919/seven-day-checkin/releases/download/v0.1.0/seven-day-checkin-spring-boot-starter-0.1.0.jar
