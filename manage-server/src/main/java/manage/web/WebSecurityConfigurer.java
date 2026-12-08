package manage.web;

import manage.api.APIAuthenticationManager;
import manage.api.APIUserConfiguration;
import manage.security.FederatedUserFactory;
import manage.security.LocalDevelopmentSuperUserFilter;
import manage.security.OidcAuthoritiesMapper;
import oidc.security.CustomOidcUserService;
import oidc.security.LocalDevelopmentAuthenticationFilter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.core.io.ResourceLoader;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.www.BasicAuthenticationEntryPoint;
import org.springframework.security.web.authentication.www.BasicAuthenticationFilter;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.firewall.DefaultHttpFirewall;
import org.springframework.security.web.firewall.HttpFirewall;
import org.springframework.security.web.savedrequest.NullRequestCache;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.yaml.snakeyaml.Yaml;

import java.util.List;

/**
 * Protect endpoints for the internal JS API with OpenID Connect.
 * <p>
 * Offer a backdoor URL with basic authentication, for when the OpenID Connect login is broken.
 * <p>
 * Protect the internal endpoints for other Server applications with basic authentications.
 * <p>
 * Do not protect public endpoints like /health and /info
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class WebSecurityConfigurer {

    private static final Logger LOG = LoggerFactory.getLogger(WebSecurityConfigurer.class);

    @Autowired
    private FederatedUserFactory federatedUserFactory;

    @Order(0)
    @Configuration
    @ConditionalOnProperty(name = "feature_toggles.backdoor_login", havingValue = "true")
    public static class BackdoorSecurityConfigurationAdapter {

        @Value("${security.backdoor_user_name}")
        private String user;

        @Value("${security.backdoor_password}")
        private String password;

        @Bean
        protected SecurityFilterChain backdoorSecurityFilterChain(HttpSecurity http,
                                                                  FederatedUserFactory federatedUserFactory) throws Exception {
            BasicAuthenticationEntryPoint authenticationEntryPoint = new BasicAuthenticationEntryPoint();
            authenticationEntryPoint.setRealmName("manage");

            BasicAuthenticationFilter authenticationFilter = new BasicAuthenticationFilter(
                    new BasicAuthenticationManager(user, password,
                            federatedUserFactory.getFeatureToggles(),
                            federatedUserFactory.getProduct(),
                            federatedUserFactory.getPush(),
                            federatedUserFactory.getEnvironment()),
                    authenticationEntryPoint);
            //Store the user in the session, so the GUI can use it
            authenticationFilter.setSecurityContextRepository(new HttpSessionSecurityContextRepository());

            return http
                    .securityMatcher(BackdoorController.BACKDOOR_PATH)
                    .authorizeHttpRequests(auth -> auth.anyRequest().hasRole("SYSTEM"))
                    .requestCache(cache -> cache.requestCache(new NullRequestCache()))
                    .exceptionHandling(exceptions -> exceptions
                            .authenticationEntryPoint(authenticationEntryPoint))
                    .addFilterBefore(authenticationFilter, BasicAuthenticationFilter.class)
                    .build();
        }
    }

    @Order(1)
    @Configuration
    public static class InternalSecurityConfigurationAdapter {

        @Autowired
        private Environment environment;

        @Value("${security.super_user_attribute_name}")
        private String superUserAttributeName;

        @Value("${security.super_user_values}")
        private String superUserAttributeValuesJoined;

        @Value("${security.gui_url}")
        private String guiUrl;

        @Bean
        protected SecurityFilterChain internalSecurityWebFilterChain(HttpSecurity http) throws Exception {
            http
                    .securityMatcher("/client/**", "/oauth2/authorization/**", "/login/oauth2/code/*")
                    .authorizeHttpRequests(auth -> auth
                            .requestMatchers("/client/users/disclaimer").permitAll()
                            .requestMatchers("/client/**").hasRole("ADMIN")
                            .anyRequest().authenticated()
                    )
                    .sessionManagement(session -> session
                            .sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED))
                    .csrf(csrf -> csrf
                            .requireCsrfProtectionMatcher(new CsrfProtectionMatcher()))
                    //The GUI is a single page application and handles the redirect back after login itself
                    .requestCache(cache -> cache.requestCache(new NullRequestCache()))
                    .oauth2Login(oauth2Login -> oauth2Login
                            .userInfoEndpoint(userInfo -> userInfo
                                    .oidcUserService(new CustomOidcUserService(oidcUser -> {
                                        //Manage does not provision users
                                    }))
                                    .userAuthoritiesMapper(new OidcAuthoritiesMapper(
                                            superUserAttributeName, superUserAttributeValuesJoined)))
                            .successHandler((request, response, authentication) ->
                                    response.sendRedirect(guiUrl))
                            .failureHandler((request, response, exception) -> {
                                LOG.warn("OpenID Connect login failed", exception);
                                response.sendRedirect(guiUrl + "login-error.html");
                            }))
                    //No redirect for unauthenticated API calls, the GUI starts the login on a 401
                    .exceptionHandling(exceptions -> exceptions
                            .authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
                    .addFilterAfter(new CsrfTokenResponseHeaderBindingFilter(), CsrfFilter.class)
                    .addFilterBefore(new SessionAliveFilter(), CsrfFilter.class);

            if (environment.acceptsProfiles(Profiles.of("dev"))) {
                //Avoids an OpenID Connect login for tests and local development
                http.csrf(AbstractHttpConfigurer::disable);
                http.addFilterBefore(new LocalDevelopmentAuthenticationFilter(), CsrfFilter.class);
                http.addFilterAfter(new LocalDevelopmentSuperUserFilter(), LocalDevelopmentAuthenticationFilter.class);
            }

            return http.build();
        }
    }

    @Configuration
    @Order
    public static class SecurityConfigurationAdapter {

        @Value("${security.api_users_config_path}")
        private String configApiUsersFileLocation;

        @Autowired
        private ResourceLoader resourceLoader;

        @Value("${environment}")
        private String environmentType;

        @Bean
        public SecurityFilterChain apiSecurityConfigurationChain(HttpSecurity http) throws Exception {
            APIUserConfiguration apiUserConfiguration = new Yaml()
                    .loadAs(resourceLoader.getResource(configApiUsersFileLocation).getInputStream(), APIUserConfiguration
                            .class);
            apiUserConfiguration.getApiUsers().forEach(apiUser -> apiUser.setEnvironment(environmentType));
            return http
                    .securityMatcher("/internal/**")
                    .authorizeHttpRequests(auth -> auth
                            .requestMatchers("/internal/health", "/internal/info").permitAll()
                            .requestMatchers("/internal/**").hasRole("READ")
                            .requestMatchers("/internal/**").authenticated())
                    .sessionManagement(session -> session
                            .sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                    .csrf(AbstractHttpConfigurer::disable)
                    .addFilterBefore(
                            new BasicAuthenticationFilter(
                                    new APIAuthenticationManager(apiUserConfiguration)
                            ), BasicAuthenticationFilter.class
                    )
                    .build();
        }

    }

    @Configuration
    @EnableScheduling
    public class MvcConfig implements WebMvcConfigurer {

        @Override
        public void addArgumentResolvers(List<HandlerMethodArgumentResolver> argumentResolvers) {
            argumentResolvers.add(new FederatedUserHandlerMethodArgumentResolver(federatedUserFactory));
            argumentResolvers.add(new APIUserHandlerMethodArgumentResolver());
        }

    }

    @Bean
    public HttpFirewall httpFirewall() {
        return new DefaultHttpFirewall();
    }

}
