package dev.labs.nexwallet.auth.security;

import dev.labs.nexwallet.common.exception.AccessForbiddenException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.HandlerMapping;

import java.util.Arrays;
import java.util.Map;

/**
 * Path variables and query parameters of requests sent with a user token (see
 * {@link OwnershipGuard}). An endpoint with a JSON body is finished by
 * {@link OwnershipBodyAdvice}, which sees the body.
 */
public class OwnershipInterceptor implements HandlerInterceptor {

    /** Request attribute: how many ids of the request were verified so far. */
    static final String VERIFIED = OwnershipInterceptor.class.getName() + ".verified";

    private final OwnershipGuard guard;

    public OwnershipInterceptor(OwnershipGuard guard) {
        this.guard = guard;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!(handler instanceof HandlerMethod method)) return true;
        var user = guard.currentUser();
        if (user.isEmpty()) return true;

        int verified = 0;
        @SuppressWarnings("unchecked")
        Map<String, String> pathVariables = (Map<String, String>) request.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE);
        if (pathVariables != null) {
            for (var variable : pathVariables.entrySet()) {
                if (OwnershipGuard.isChecked(variable.getKey())) {
                    guard.check(user.get(), variable.getKey(), variable.getValue());
                    verified++;
                } else if (!OwnershipGuard.FREE_PATH_VARIABLES.contains(variable.getKey())) {
                    throw new AccessForbiddenException("Not available with a user token");
                }
            }
        }
        for (var parameter : request.getParameterMap().entrySet()) {
            if (!OwnershipGuard.isChecked(parameter.getKey())) continue;
            for (String value : parameter.getValue()) {
                guard.check(user.get(), parameter.getKey(), value);
                verified++;
            }
        }
        request.setAttribute(VERIFIED, verified);

        boolean hasBody = Arrays.stream(method.getMethodParameters()).anyMatch(p -> p.hasParameterAnnotation(RequestBody.class));
        boolean freeLookup = pathVariables != null && !pathVariables.isEmpty() && verified == 0;
        // Nothing of the user's to check (and no body that might have it): data of everyone.
        if (!hasBody && verified == 0 && !freeLookup) {
            throw new AccessForbiddenException("Not available with a user token");
        }
        return true;
    }
}
