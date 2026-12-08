package manage.security;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import io.restassured.filter.cookie.CookieFilter;
import io.restassured.response.Response;
import manage.AbstractIntegrationTest;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;
import org.springframework.util.MultiValueMap;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

//Without the dev profile, so the real OpenID Connect security is used
@TestPropertySource(properties = {
        "spring.profiles.active=integration-test",
        "spring.security.oauth2.client.registration.oidcng.redirect-uri={baseUrl}/login/oauth2/code/{registrationId}",
        "spring.security.oauth2.client.provider.oidcng.authorization-uri=http://localhost:8099/authorize",
        "spring.security.oauth2.client.provider.oidcng.token-uri=http://localhost:8099/token",
        "spring.security.oauth2.client.provider.oidcng.user-info-uri=http://localhost:8099/userinfo",
        "spring.security.oauth2.client.provider.oidcng.jwk-set-uri=http://localhost:8099/certs"
})
class OidcLoginTest extends AbstractIntegrationTest {

    private static final String SUB = "urn:collab:person:example.com:jdoe";
    private static final String SUPER_USER_GROUP =
            "urn:collab:group:test.surfteams.nl:nl:surfnet:diensten:manage_super_users";

    //Started once, as the server keeps connections and the signing keys of the OpenID Provider
    private static final WireMockServer openIDProvider = new WireMockServer(8099);
    private static RSAKey rsaKey;

    @BeforeAll
    static void startOpenIDProvider() throws JOSEException {
        rsaKey = new RSAKeyGenerator(2048).keyID("test").generate();
        openIDProvider.start();
    }

    @AfterAll
    static void stopOpenIDProvider() {
        openIDProvider.stop();
    }

    @Override
    protected boolean insertSeedData() {
        return false;
    }

    @Test
    void unauthorized() {
        given().redirects().follow(false)
                .get("/manage/api/client/users/me")
                .then()
                .statusCode(401)
                //No basic authentication popup in the browser
                .header("WWW-Authenticate", nullValue());
    }

    @Test
    void backdoorDisabledByDefault() {
        given().redirects().follow(false)
                .auth().preemptive().basic("backdoor", "secret")
                .get("/manage/api/backdoor")
                .then()
                .statusCode(404);
    }

    @Test
    void noBasicAuthenticationOnTheApi() {
        given().auth().preemptive().basic("backdoor", "secret")
                .get("/manage/api/client/users/me")
                .then()
                .statusCode(401);
    }

    @Test
    void shibbolethHeadersAreIgnored() {
        given().header("name-id", SUB)
                .header("displayname", "John Doe")
                .get("/manage/api/client/users/me")
                .then()
                .statusCode(401);
    }

    @Test
    void superUser() throws Exception {
        CookieFilter cookieFilter = login(Map.of(
                "name", "John Doe",
                "schac_home_organization", "example.com",
                "edumember_is_member_of", List.of("urn:collab:group:other", SUPER_USER_GROUP)));

        given().filter(cookieFilter)
                .get("/manage/api/client/users/me")
                .then()
                .statusCode(200)
                .body("uid", equalTo(SUB))
                .body("displayName", equalTo("John Doe"))
                .body("schacHomeOrganization", equalTo("example.com"))
                .body("scopes.sort()", contains("ADMIN", "SYSTEM"));
    }

    @Test
    void adminUser() throws Exception {
        CookieFilter cookieFilter = login(Map.of("given_name", "Mary", "family_name", "Poppins"));

        given().filter(cookieFilter)
                .get("/manage/api/client/users/me")
                .then()
                .statusCode(200)
                .body("displayName", equalTo("Mary Poppins"))
                .body("scopes", contains("ADMIN"));
    }

    @Test
    void missingName() throws Exception {
        CookieFilter cookieFilter = login(Map.of());

        given().filter(cookieFilter)
                .get("/manage/api/client/users/me")
                .then()
                .statusCode(403);
    }

    private CookieFilter login(Map<String, Object> userClaims) throws Exception {
        CookieFilter cookieFilter = new CookieFilter();
        String location = given().redirects().follow(false)
                .filter(cookieFilter)
                .get("/manage/api/oauth2/authorization/oidcng")
                .header("Location");
        assertTrue(location.startsWith("http://localhost:8099/authorize?"), location);

        MultiValueMap<String, String> params = UriComponentsBuilder.fromUriString(location).build().getQueryParams();
        String state = URLDecoder.decode(params.getFirst("state"), StandardCharsets.UTF_8);
        String nonce = URLDecoder.decode(params.getFirst("nonce"), StandardCharsets.UTF_8);
        stubOpenIDProvider(nonce, userClaims);

        Response response = given().redirects().follow(false)
                .filter(cookieFilter)
                .queryParam("code", "123456")
                .queryParam("state", state)
                .get("/manage/api/login/oauth2/code/oidcng");
        assertEquals("/", URLDecoder.decode(response.header("Location"), StandardCharsets.UTF_8)
                .replaceFirst("^http://localhost:\\d+", ""));
        return cookieFilter;
    }

    private void stubOpenIDProvider(String nonce, Map<String, Object> userClaims) throws Exception {
        SignedJWT idToken = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(rsaKey.getKeyID()).build(),
                new JWTClaimsSet.Builder()
                        .issuer("http://localhost:8099")
                        .audience("manage.test2.surfconext.nl")
                        .subject(SUB)
                        .claim("nonce", nonce)
                        .issueTime(Date.from(Instant.now()))
                        .expirationTime(Date.from(Instant.now().plusSeconds(60)))
                        .build());
        idToken.sign(new RSASSASigner(rsaKey));

        Map<String, Object> userInfo = new HashMap<>(userClaims);
        userInfo.put("sub", SUB);

        stubJson(get(urlPathEqualTo("/certs")), new JWKSet(rsaKey.toPublicJWK()).toString());
        stubJson(post(urlPathEqualTo("/token")), objectMapper.writeValueAsString(Map.of(
                "access_token", "access-token",
                "token_type", "Bearer",
                "expires_in", 60,
                "id_token", idToken.serialize())));
        stubJson(get(urlPathEqualTo("/userinfo")), objectMapper.writeValueAsString(userInfo));
    }

    private void stubJson(com.github.tomakehurst.wiremock.client.MappingBuilder mapping, String body) {
        openIDProvider.stubFor(mapping.willReturn(aResponse()
                .withHeader("Content-Type", "application/json")
                .withBody(body)));
    }
}
