package manage.security;

import manage.api.Scope;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.authority.mapping.GrantedAuthoritiesMapper;
import org.springframework.security.oauth2.core.oidc.user.OidcUserAuthority;
import org.springframework.util.StringUtils;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import static manage.security.FederatedUserFactory.authority;

/**
 * Grants the manage roles based on the claims of the OpenID Connect user. Every user the OpenID Provider allows to
 * log in is an ADMIN, members of one of the super-user groups are also granted SYSTEM.
 */
public class OidcAuthoritiesMapper implements GrantedAuthoritiesMapper {

    private static final Logger LOG = LoggerFactory.getLogger(OidcAuthoritiesMapper.class);

    private final String superUserClaimName;
    private final List<String> superUserClaimValues;

    public OidcAuthoritiesMapper(String superUserClaimName, String superUserClaimValuesJoined) {
        this.superUserClaimName = superUserClaimName;
        this.superUserClaimValues = Stream.of(superUserClaimValuesJoined.split(","))
                .map(value -> value.trim().toLowerCase())
                .toList();
    }

    static boolean isManageAuthority(GrantedAuthority grantedAuthority) {
        return Stream.of(Scope.ADMIN, Scope.SYSTEM)
                .anyMatch(scope -> authority(scope).equals(grantedAuthority.getAuthority()));
    }

    @Override
    public Collection<? extends GrantedAuthority> mapAuthorities(Collection<? extends GrantedAuthority> authorities) {
        Set<GrantedAuthority> mappedAuthorities = new HashSet<>(authorities);
        authorities.stream()
                .filter(OidcUserAuthority.class::isInstance)
                .map(grantedAuthority -> ((OidcUserAuthority) grantedAuthority).getAttributes())
                .forEach(claims -> addManageAuthorities(claims, mappedAuthorities));
        return mappedAuthorities;
    }

    private void addManageAuthorities(Map<String, Object> claims, Set<GrantedAuthority> authorities) {
        String sub = (String) claims.get("sub");
        String displayName = FederatedUserFactory.displayName(claims);
        if (!StringUtils.hasText(sub) || !StringUtils.hasText(displayName)) {
            LOG.error("Missing required claim(s): sub {} name {}", sub, displayName);
            return;
        }
        authorities.add(new SimpleGrantedAuthority(authority(Scope.ADMIN)));

        Object claim = claims.get(superUserClaimName);
        Stream<?> values = claim instanceof Collection<?> collection ? collection.stream() : Stream.ofNullable(claim);
        if (values.anyMatch(value -> superUserClaimValues.contains(value.toString().trim().toLowerCase()))) {
            authorities.add(new SimpleGrantedAuthority(authority(Scope.SYSTEM)));
        }
    }
}
