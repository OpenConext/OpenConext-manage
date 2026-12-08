package manage.security;

import io.restassured.filter.cookie.CookieFilter;
import manage.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;

//Without the dev profile, so the real security is used
@TestPropertySource(properties = {
        "spring.profiles.active=integration-test",
        "feature_toggles.backdoor_login=true"
})
class BackdoorTest extends AbstractIntegrationTest {

    @Override
    protected boolean insertSeedData() {
        return false;
    }

    @Test
    void basicAuthenticationChallenge() {
        given().redirects().follow(false)
                .get("/manage/api/backdoor")
                .then()
                .statusCode(401)
                .header("WWW-Authenticate", containsString("manage"));
    }

    @Test
    void wrongPassword() {
        given().redirects().follow(false)
                .auth().preemptive().basic("backdoor", "wrong")
                .get("/manage/api/backdoor")
                .then()
                .statusCode(401);
    }

    @Test
    void backdoorSession() {
        CookieFilter cookieFilter = new CookieFilter();
        given().redirects().follow(false)
                .filter(cookieFilter)
                .auth().preemptive().basic("backdoor", "secret")
                .get("/manage/api/backdoor")
                .then()
                .statusCode(302);

        //Only the session cookie, no basic authentication
        String csrfToken = given()
                .filter(cookieFilter)
                .get("/manage/api/client/users/me")
                .then()
                .statusCode(200)
                .body("uid", equalTo("backdoor"))
                .body("scopes", containsInAnyOrder("ADMIN", "SYSTEM"))
                .extract()
                .header("X-CSRF-TOKEN");

        given().filter(cookieFilter)
                .header("X-CSRF-TOKEN", csrfToken)
                .delete("/manage/api/client/users/logout")
                .then()
                .statusCode(200);

        given().filter(cookieFilter)
                .get("/manage/api/client/users/me")
                .then()
                .statusCode(401);
    }
}
