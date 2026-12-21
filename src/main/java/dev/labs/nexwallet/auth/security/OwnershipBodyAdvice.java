package dev.labs.nexwallet.auth.security;

import dev.labs.nexwallet.common.exception.AccessForbiddenException;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpInputMessage;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.servlet.mvc.method.annotation.RequestBodyAdviceAdapter;

import java.lang.reflect.RecordComponent;
import java.lang.reflect.Type;

/**
 * The JSON body of requests sent with a user token (see {@link OwnershipGuard}): its
 * top-level account and user ids must be the user's. Nested ids, such as the recipients of
 * a split, are destinations and are not checked.
 */
@ControllerAdvice
public class OwnershipBodyAdvice extends RequestBodyAdviceAdapter {

    private final OwnershipGuard guard;

    @org.springframework.beans.factory.annotation.Autowired
    public OwnershipBodyAdvice(org.springframework.beans.factory.ObjectProvider<dev.labs.nexwallet.account.repository.AccountRepository> accounts) {
        this(new OwnershipGuard(accounts));
    }

    OwnershipBodyAdvice(OwnershipGuard guard) {
        this.guard = guard;
    }

    @Override
    public boolean supports(MethodParameter parameter, Type targetType, Class<? extends HttpMessageConverter<?>> converterType) {
        return true;
    }

    @Override
    public Object afterBodyRead(Object body, HttpInputMessage inputMessage, MethodParameter parameter, Type targetType,
                                Class<? extends HttpMessageConverter<?>> converterType) {
        var user = guard.currentUser();
        if (user.isEmpty()) return body;

        int verified = verifiedSoFar();
        if (body != null && body.getClass().isRecord()) {
            for (RecordComponent component : body.getClass().getRecordComponents()) {
                if (!OwnershipGuard.isChecked(component.getName())) continue;
                Object value;
                try {
                    value = component.getAccessor().invoke(body);
                } catch (ReflectiveOperationException e) {
                    throw new IllegalStateException(e);
                }
                guard.check(user.get(), component.getName(), value);
                if (value != null) verified++;
            }
        }
        if (verified == 0) throw new AccessForbiddenException("Not available with a user token");
        return body;
    }

    private static int verifiedSoFar() {
        RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        Object count = attributes == null ? null
                : attributes.getAttribute(OwnershipInterceptor.VERIFIED, RequestAttributes.SCOPE_REQUEST);
        return count instanceof Integer n ? n : 0;
    }
}
