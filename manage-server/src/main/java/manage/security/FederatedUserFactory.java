package manage.security;

import lombok.Getter;
import manage.api.Scope;
import manage.conf.Features;
import manage.conf.Product;
import manage.conf.Push;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Creates the FederatedUser from the OpenID Connect authentication and the application configuration
 */
@Getter
@Component
public class FederatedUserFactory {

    private final List<Features> featureToggles;
    private final Product product;
    private final Push push;
    private final String environment;

    public FederatedUserFactory(@Value("${features}") String features,
                                @Value("${product.organization}") String productOrganization,
                                @Value("${product.name}") String productName,
                                @Value("${product.service_provider_feed_url}") String serviceProviderFeedUrl,
                                @Value("${product.jira_base_url}") String jiraBaseUrl,
                                @Value("${product.jira_ticket_prefixes:CXT,SD}") String jiraTicketPrefixes,
                                @Value("${product.show_oidc_rp}") boolean showOidcRp,
                                @Value("${sram.sram_rp_entity_id}") String sramRpEntityId,
                                @Value("${push.eb.url}") String pushUrl,
                                @Value("${push.eb.name}") String pushName,
                                @Value("${push.eb.exclude_oidc_rp}") boolean excludeOidcRP,
                                @Value("${push.oidc.url}") String pushOidcUrl,
                                @Value("${push.oidc.name}") String pushOidcName,
                                @Value("${push.pdp.url}") String pdpPushUri,
                                @Value("${push.pdp.enabled}") boolean pdpEnabled,
                                @Value("${push.pdp.name}") String pdpName,
                                @Value("${environment}") String environment) {
        List<String> allFeatures = Arrays.stream(Features.values())
                .map(Enum::name)
                .toList();
        this.featureToggles = Stream.of(features.split(","))
                .map(feature -> feature.trim().toUpperCase())
                .filter(allFeatures::contains)
                .map(Features::valueOf)
                .collect(Collectors.toList());
        this.product = new Product(productOrganization,
                productName, serviceProviderFeedUrl, jiraBaseUrl, jiraTicketPrefixes, showOidcRp, sramRpEntityId);
        this.push = new Push(pushUrl, pushName, pushOidcUrl, pushOidcName, pdpPushUri, pdpName, excludeOidcRP, pdpEnabled);
        this.environment = environment;
    }

    public FederatedUser create(OAuth2AuthenticationToken authentication) {
        Map<String, Object> claims = authentication.getPrincipal().getAttributes();
        //The authorities of the FederatedUser may only contain the manage scopes
        List<GrantedAuthority> authorities = authentication.getAuthorities().stream()
                .filter(OidcAuthoritiesMapper::isManageAuthority)
                .map(GrantedAuthority.class::cast)
                .collect(Collectors.toList());
        return new FederatedUser(
                authentication.getName(),
                displayName(claims),
                (String) claims.get("schac_home_organization"),
                authorities,
                featureToggles,
                product,
                push,
                environment);
    }

    static String displayName(Map<String, Object> claims) {
        String name = (String) claims.get("name");
        if (StringUtils.hasText(name)) {
            return name;
        }
        return Stream.of((String) claims.get("given_name"), (String) claims.get("family_name"))
                .filter(StringUtils::hasText)
                .collect(Collectors.joining(" "));
    }

    public static String authority(Scope scope) {
        return "ROLE_".concat(scope.name());
    }
}
