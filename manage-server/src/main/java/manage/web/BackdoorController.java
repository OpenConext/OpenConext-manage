package manage.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;

/**
 * Entry point for the backdoor user. The basic authentication is handled by the security filter chain, after which
 * the user continues in the GUI with a session.
 */
@RestController
@ConditionalOnProperty(name = "feature_toggles.backdoor_login", havingValue = "true")
public class BackdoorController {

    public static final String BACKDOOR_PATH = "/backdoor";

    private final String guiUrl;

    public BackdoorController(@Value("${security.gui_url}") String guiUrl) {
        this.guiUrl = guiUrl;
    }

    @GetMapping(BACKDOOR_PATH)
    public void backdoor(HttpServletRequest request, HttpServletResponse response) throws IOException {
        //Prevent session fixation
        request.changeSessionId();
        response.sendRedirect(guiUrl);
    }
}
