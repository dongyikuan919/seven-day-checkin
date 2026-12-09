# 七天签到 · Seven Day Check-in

给现有 **JDK 8 / Spring Boot 2.7** 应用加上签到和补签。Starter 复用应用的登录态和 JDBC 数据源，附一个可直接运行的示例页面。

[下载 Demo JAR][demo-jar] · [下载 Starter JAR][starter-jar] · [接入应用](#接入应用) · [English quick start](docs/quickstart.en.md)

![七天签到示例。过去三天的卡片显示已补签或可补签，居中的今天显示已签到，未来三天显示未开始。](docs/images/seven-day-checkin.png)

- **七天窗口**以业务时区的今天为中心。当天可签到，过去三天缺签可补，未来三天展示「未开始」。
- **按用户去重**，同一天重复提交会返回现有签到结果。窗口滚动时历史记录继续保留。
- **示例无需另装数据库**，自带内存 H2。桌面展示七张日期卡片，手机可左右滑动。

## 体验示例

下载 [Demo JAR][demo-jar]，运行后访问 [本机示例页](http://127.0.0.1:8080/)。

```bash
java -jar seven-day-checkin-demo-0.1.0.jar
```

示例使用固定演示账号，默认仅监听本机，重启时清空演示数据。

从源码构建和运行：

```bash
mvn clean verify
java -jar demo/target/seven-day-checkin-demo-0.1.0.jar
```

## 接入应用

1. 下载 [Starter JAR][starter-jar]，并安装到本地 Maven 仓库。团队项目也可以将该 JAR 和内嵌的 POM 发布到已有的 Maven 仓库。

   ```bash
   mvn org.apache.maven.plugins:maven-install-plugin:3.1.4:install-file \
     -Dfile=seven-day-checkin-spring-boot-starter-0.1.0.jar
   ```

2. 在现有 Spring Boot 2.7 MVC 应用中添加依赖。

   ```xml
   <dependency>
       <groupId>io.github.dongyikuan919</groupId>
       <artifactId>seven-day-checkin-spring-boot-starter</artifactId>
       <version>0.1.0</version>
   </dependency>
   ```

3. 将 [建表 SQL](starter/src/main/resources/db/seven-day-checkin.sql) 纳入应用的数据库迁移。Starter 会复用应用的 JDBC 数据源，并从已认证请求的 `getUserPrincipal().getName()` 获取用户标识。如果应用通过其他方式解析登录身份，提供一个 `CheckInUserResolver` Bean，返回稳定的用户标识，匿名时返回 `null`。使用 Cookie 或会话鉴权时，写入请求遵循应用已有的 CSRF 配置。

   数据表用用户标识的 SHA-256 派生键和签到日期去重。示例和自动化数据库测试使用 H2。

默认时区是 `Asia/Shanghai`。可在应用配置中覆盖：

```yaml
seven-day-checkin:
  zone-id: Asia/Shanghai
```

## HTTP API

| 方法 | 路径 | 用途 |
|---|---|---|
| GET | `/api/check-in` | 读取当前用户的七天窗口 |
| POST | `/api/check-in/sign` | 签到今天 |
| POST | `/api/check-in/make-up` | 补签过去三天中的一天 |

两个 POST 都接受 `Content-Type: application/json` 和 `{"date":"2026-12-08"}`。普通签到提交窗口中的 `today`，补签提交选中的日期。成功时三个接口均返回 `today` 和按日期排序的 `days`。每个日期包含 `date` 和 `status`。

| 状态 | 含义 |
|---|---|
| `SIGNED` | 已签到 |
| `MADE_UP` | 已补签 |
| `CAN_MAKE_UP` | 可补签 |
| `CAN_SIGN` | 今日待签到 |
| `UPCOMING` | 未开始 |

无效日期返回 `400`，缺少登录身份返回 `401`，超出操作窗口返回 `409`。遇到 `409` 时重新读取窗口，例如页面停留到次日后再点击签到。

## 兼容性

首版以 JDK 8、Spring Boot 2.7.18 和 Spring MVC 为基线。Spring Boot 2.x 已结束上游开源维护。[Spring Boot 2.7.18 发布说明](https://spring.io/blog/2023/11/23/spring-boot-2-7-18-available-now/)

## 反馈

遇到接入问题，欢迎在 [GitHub Issues][issues] 提供 Spring Boot 版本、数据库类型和最小复现。

本项目采用 [MIT 许可证](LICENSE)。

[demo-jar]: https://github.com/dongyikuan919/seven-day-checkin/releases/download/v0.1.0/seven-day-checkin-demo-0.1.0.jar
[starter-jar]: https://github.com/dongyikuan919/seven-day-checkin/releases/download/v0.1.0/seven-day-checkin-spring-boot-starter-0.1.0.jar
[issues]: https://github.com/dongyikuan919/seven-day-checkin/issues
