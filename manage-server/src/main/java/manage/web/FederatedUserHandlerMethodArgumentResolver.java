package manage.web;

import manage.security.FederatedUser;
import manage.security.FederatedUserFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.MethodParameter;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

import java.security.Principal;

public class FederatedUserHandlerMethodArgumentResolver implements
        HandlerMethodArgumentResolver {

    private static final Logger LOG = LoggerFactory.getLogger(FederatedUserHandlerMethodArgumentResolver.class);

    private final FederatedUserFactory federatedUserFactory;

    public FederatedUserHandlerMethodArgumentResolver(FederatedUserFactory federatedUserFactory) {
        this.federatedUserFactory = federatedUserFactory;
    }

    public boolean supportsParameter(MethodParameter methodParameter) {
        return methodParameter.getParameterType().equals(FederatedUser.class);
    }

    public FederatedUser resolveArgument(MethodParameter methodParameter,
                                         ModelAndViewContainer mavContainer,
                                         NativeWebRequest webRequest,
                                         WebDataBinderFactory binderFactory) {
        Principal userPrincipal = webRequest.getUserPrincipal();
        if (userPrincipal instanceof OAuth2AuthenticationToken token) {
            return federatedUserFactory.create(token);
        }
        //The backdoor user
        if (userPrincipal instanceof UsernamePasswordAuthenticationToken token
                && token.getPrincipal() instanceof FederatedUser federatedUser) {
            return federatedUser;
        }
        LOG.warn("Can not extract FederatedUser from userPrincipal {} webRequest {}",
                userPrincipal, webRequest.getDescription(true));
        return null;
    }
}
