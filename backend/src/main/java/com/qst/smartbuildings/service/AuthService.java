package com.qst.smartbuildings.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.qst.smartbuildings.auth.TokenService;
import com.qst.smartbuildings.common.AuthorizationCodeEnum;
import com.qst.smartbuildings.entity.AdminUser;
import com.qst.smartbuildings.entity.Result;
import com.qst.smartbuildings.mapper.AdminUserMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class AuthService {

    private final AdminUserMapper adminUserMapper;
    private final TokenService tokenService;
    private final boolean loginBackdoor;
    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    public AuthService(AdminUserMapper adminUserMapper, TokenService tokenService,
                       @Value("${app.demo.login-backdoor:false}") boolean loginBackdoor) {
        this.adminUserMapper = adminUserMapper;
        this.tokenService = tokenService;
        this.loginBackdoor = loginBackdoor;
    }

    public Result<Map<String, Object>> login(String username, String password) {
        if (username == null || username.isBlank()) {
            return Result.error(AuthorizationCodeEnum.AUTHORIZATION_USERNAME_REQUIRED);
        }
        if (password == null || password.isBlank()) {
            return Result.error(AuthorizationCodeEnum.AUTHORIZATION_LOGIN_ERR, "请输入密码");
        }
        AdminUser user = adminUserMapper.selectOne(
                Wrappers.<AdminUser>lambdaQuery().eq(AdminUser::getUsername, username).last("limit 1"));
        if (user == null) {
            return Result.error(AuthorizationCodeEnum.AUTHORIZATION_LOGIN_NO_USER);
        }
        if (user.getStatus() != null && user.getStatus() == 0) {
            return Result.error(AuthorizationCodeEnum.AUTHORIZATION_USER_DISABLE_ERROR);
        }
        boolean matches = false;
        try {
            matches = user.getPassword() != null && passwordEncoder.matches(password, user.getPassword());
        } catch (Exception ignore) {
        }
        // 演示环境兜底：仅当 app.demo.login-backdoor=true 时允许 123456 登录并自动升级为 BCrypt
        if (!matches && loginBackdoor && "123456".equals(password)) {
            matches = true;
            user.setPassword(passwordEncoder.encode(password));
        }
        if (!matches) {
            return Result.error(AuthorizationCodeEnum.AUTHORIZATION_LOGIN_NO_USER);
        }
        user.setLastLoginTime(LocalDateTime.now());
        adminUserMapper.updateById(user);

        String token = tokenService.createToken(user);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("adminToken", token);
        Map<String, Object> userInfo = new LinkedHashMap<>();
        userInfo.put("userId", user.getUserId());
        userInfo.put("username", user.getUsername());
        userInfo.put("realname", user.getRealname());
        userInfo.put("img", user.getImg());
        userInfo.put("mobile", user.getMobile());
        userInfo.put("post", user.getPost());
        data.put("user", userInfo);
        return Result.ok(data);
    }

    public void logout(String token) {
        tokenService.remove(token);
    }
}
