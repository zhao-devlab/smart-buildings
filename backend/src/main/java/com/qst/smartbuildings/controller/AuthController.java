package com.qst.smartbuildings.controller;

import com.qst.smartbuildings.auth.TokenService;
import com.qst.smartbuildings.common.AuthConst;
import com.qst.smartbuildings.entity.Result;
import com.qst.smartbuildings.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
public class AuthController {

    private final AuthService authService;
    private final TokenService tokenService;

    public AuthController(AuthService authService, TokenService tokenService) {
        this.authService = authService;
        this.tokenService = tokenService;
    }

    /**
     * 登录：兼容表单与 JSON 两种提交方式
     */
    @PostMapping(value = "/login", consumes = "application/json")
    public Result<Map<String, Object>> loginJson(@RequestBody(required = false) Map<String, Object> body) {
        String username = body == null || body.get("username") == null ? null : body.get("username").toString();
        String password = body == null || body.get("password") == null ? null : body.get("password").toString();
        return authService.login(username, password);
    }

    @PostMapping(value = "/login", consumes = {"application/x-www-form-urlencoded", "multipart/form-data"})
    public Result<Map<String, Object>> loginForm(
            @RequestParam(value = "username", required = false) String username,
            @RequestParam(value = "password", required = false) String password) {
        return authService.login(username, password);
    }

    @PostMapping({"/logout", "/relogin"})
    public Result<Void> logout(HttpServletRequest request) {
        Object token = request.getAttribute(AuthConst.CURRENT_TOKEN);
        authService.logout(token == null ? request.getHeader(AuthConst.TOKEN_NAME) : token.toString());
        return Result.ok();
    }

    /**
     * 获取当前登录用户
     */
    @PostMapping("/user/info")
    public Result<Map<String, Object>> userInfo(HttpServletRequest request) {
        @SuppressWarnings("unchecked")
        Map<String, Object> claims = (Map<String, Object>) request.getAttribute(AuthConst.CURRENT_USER);
        return Result.ok(claims);
    }
}
