# Getting Started

### Local login

Run `docker compose -f src/docker-compose.yml up -d --wait redis` from the project root. In IntelliJ's `DemoApplication` run configuration, set **Active profiles** to `dev` and retain the configured `DB_PASSWORD`. From a terminal with `DB_PASSWORD` set, use `.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=dev"`.

The `dev` profile uses Redis on `127.0.0.1:16380` and allows the session cookie over local HTTP. The base configuration expects the Redis connection settings from the environment, with TLS and secure cookies enabled by default.

The `dev` profile uses the PostgreSQL datasource in `src/main/resources/application.yaml`. A run configuration with `SPRING_DATASOURCE_URL` or a `--spring.datasource.url` argument can select a different database. Use the same database for registration and login. If you switch databases, restart the backend and get a new CSRF token before logging in again.

Use `http://localhost:8080` consistently for requests. First call `GET /api/v1/auth/csrf`. Send the returned token under `data.headerName` and preserve the `DUKAN_SESSION` cookie when you call `POST /api/v1/auth/login` with the email and password JSON. In browser requests include `credentials: "include"` on both calls. Set `CORS_ALLOWED_ORIGINS` to the frontend's exact origin when using a port outside the dev defaults (5173 and 5174). See PHASE-1.md. After login, fetch a fresh CSRF token before your next write request.

### Reference Documentation
For further reference, please consider the following sections:

* [Official Apache Maven documentation](https://maven.apache.org/guides/index.html)
* [Spring Boot Maven Plugin Reference Guide](https://docs.spring.io/spring-boot/4.2.0/maven-plugin)
* [Create an OCI image](https://docs.spring.io/spring-boot/4.2.0/maven-plugin/build-image.html)
* [Spring Web](https://docs.spring.io/spring-boot/4.2.0/reference/web/servlet.html)
* [Spring Boot DevTools](https://docs.spring.io/spring-boot/4.2.0/reference/using/devtools.html)
* [Spring Data JPA](https://docs.spring.io/spring-boot/4.2.0/reference/data/sql.html#data.sql.jpa-and-spring-data)
* [Spring Security](https://docs.spring.io/spring-boot/4.2.0/reference/web/spring-security.html)
* [Thymeleaf](https://docs.spring.io/spring-boot/4.2.0/reference/web/servlet.html#web.servlet.spring-mvc.template-engines)

### Guides
The following guides illustrate how to use some features concretely:

* [Building a RESTful Web Service](https://spring.io/guides/gs/rest-service/)
* [Serving Web Content with Spring MVC](https://spring.io/guides/gs/serving-web-content/)
* [Building REST services with Spring](https://spring.io/guides/tutorials/rest/)
* [Accessing Data with JPA](https://spring.io/guides/gs/accessing-data-jpa/)
* [Securing a Web Application](https://spring.io/guides/gs/securing-web/)
* [Spring Boot and OAuth2](https://spring.io/guides/tutorials/spring-boot-oauth2/)
* [Authenticating a User with LDAP](https://spring.io/guides/gs/authenticating-ldap/)
* [Handling Form Submission](https://spring.io/guides/gs/handling-form-submission/)

### Maven Parent overrides

Due to Maven's design, elements are inherited from the parent POM to the project POM.
While most of the inheritance is fine, it also inherits unwanted elements like `<license>` and `<developers>` from the parent.
To prevent this, the project POM contains empty overrides for these elements.
If you manually switch to a different parent and actually want the inheritance, you need to remove those overrides.

