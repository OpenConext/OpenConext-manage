package manage.security;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import manage.api.Scope;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;

import java.io.IOException;

import static manage.security.FederatedUserFactory.authority;
import static org.springframework.security.core.authority.AuthorityUtils.createAuthorityList;

/**
 * Only for local development and tests. Makes the mock user of the
 * oidc.security.LocalDevelopmentAuthenticationFilter a super-user.
 */
public class LocalDevelopmentSuperUserFilter implements Filter {

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain filterChain)
            throws IOException, ServletException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication instanceof OAuth2AuthenticationToken token) {
            SecurityContextHolder.getContext().setAuthentication(new OAuth2AuthenticationToken(
                    token.getPrincipal(),
                    createAuthorityList(authority(Scope.ADMIN), authority(Scope.SYSTEM)),
                    token.getAuthorizedClientRegistrationId()));
        }
        filterChain.doFilter(request, response);
    }
}
