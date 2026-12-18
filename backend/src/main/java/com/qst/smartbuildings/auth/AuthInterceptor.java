package com.qst.smartbuildings.auth;

import com.alibaba.fastjson.JSON;
import com.qst.smartbuildings.common.AuthConst;
import com.qst.smartbuildings.common.SystemCodeEnum;
import com.qst.smartbuildings.entity.Result;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.Arrays;
import java.util.Map;

/**
 * 登录鉴权拦截器：除放行接口外，均校验 Admin-Token
 */
@Component
public class AuthInterceptor implements HandlerInterceptor {

    private static final AntPathMatcher MATCHER = new AntPathMatcher();

    private static final String[] EXTRA_OPEN_URLS = {
            "/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**",
            "/favicon.ico", "/error", "/actuator/**"
    };

    private final TokenService tokenService;

    public AuthInterceptor(TokenService tokenService) {
        this.tokenService = tokenService;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        String path = request.getRequestURI().substring(request.getContextPath().length());
        if (isOpen(path)) {
            return true;
        }
        String token = request.getHeader(AuthConst.TOKEN_NAME);
        Map<String, Object> claims = tokenService.getClaims(token);
        if (claims == null) {
            response.setStatus(HttpServletResponse.SC_OK);
            response.setContentType(AuthConst.DEFAULT_CONTENT_TYPE);
            response.getWriter().write(JSON.toJSONString(Result.error(SystemCodeEnum.SYSTEM_NOT_LOGIN)));
            return false;
        }
        request.setAttribute(AuthConst.CURRENT_USER, claims);
        request.setAttribute(AuthConst.CURRENT_TOKEN, token);
        return true;
    }

    private boolean isOpen(String path) {
        return Arrays.stream(AuthConst.OPEN_URLS).anyMatch(p -> MATCHER.match(p, path))
                || Arrays.stream(EXTRA_OPEN_URLS).anyMatch(p -> MATCHER.match(p, path));
    }
}
