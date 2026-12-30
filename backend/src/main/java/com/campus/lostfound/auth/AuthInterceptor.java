package com.campus.lostfound.auth;

import com.campus.lostfound.common.BusinessException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.Arrays;

/**
 * 登录与权限拦截器
 * <p>
 * 1. 公开接口（@PublicAccess）放行，但仍尝试解析令牌以便识别当前用户；
 * 2. 其它接口必须携带合法令牌，否则返回 401；
 * 3. 若接口声明了 @RequireRole，则校验当前用户角色，否则返回 403。
 * <p>
 * 权限校验统一在后端执行，前端隐藏按钮仅作为交互提示，不构成安全边界。
 */
@RequiredArgsConstructor
public class AuthInterceptor implements HandlerInterceptor {

    private final JwtUtils jwtUtils;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        // 非控制器方法（如静态资源）直接放行
        if (!(handler instanceof HandlerMethod handlerMethod)) {
            return true;
        }

        // 解析令牌
        String token = resolveToken(request);
        LoginUser loginUser = jwtUtils.parse(token);
        if (loginUser != null) {
            UserContext.set(loginUser);
        }

        boolean publicAccess = hasAnnotation(handlerMethod, PublicAccess.class);
        RequireRole requireRole = findAnnotation(handlerMethod, RequireRole.class);

        // 公开接口：仅在携带令牌时注入用户，不做强制登录
        if (publicAccess && requireRole == null) {
            return true;
        }

        if (loginUser == null) {
            throw BusinessException.unauthorized("登录状态已失效，请重新登录");
        }

        if (requireRole != null && requireRole.value().length > 0) {
            boolean allowed = Arrays.asList(requireRole.value()).contains(loginUser.getRole());
            if (!allowed) {
                throw BusinessException.forbidden("当前账号无权执行该操作");
            }
        }
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response,
                               Object handler, Exception ex) {
        // 避免线程复用导致的用户信息串号
        UserContext.clear();
    }

    private String resolveToken(HttpServletRequest request) {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            return header.substring(7).trim();
        }
        return request.getHeader("token");
    }

    private boolean hasAnnotation(HandlerMethod method, Class<? extends java.lang.annotation.Annotation> type) {
        return findAnnotation(method, type) != null;
    }

    private <A extends java.lang.annotation.Annotation> A findAnnotation(HandlerMethod method, Class<A> type) {
        A annotation = method.getMethodAnnotation(type);
        if (annotation != null) {
            return annotation;
        }
        return method.getBeanType().getAnnotation(type);
    }
}
