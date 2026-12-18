package com.qst.smartbuildings.config;

import com.qst.smartbuildings.common.SystemCodeEnum;
import com.qst.smartbuildings.entity.Result;
import com.qst.smartbuildings.exception.AuthException;
import com.qst.smartbuildings.exception.CameraException;
import com.qst.smartbuildings.exception.EquipmentException;
import com.qst.smartbuildings.exception.NoLoginException;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.BindException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * 全局异常处理：统一返回 Result（HTTP 200，业务码在 code 中）
 */
@RestControllerAdvice
public class ConfigExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ConfigExceptionHandler.class);

    @ExceptionHandler(NoLoginException.class)
    public Result<Void> handleNoLogin(NoLoginException e) {
        return Result.error(SystemCodeEnum.SYSTEM_NOT_LOGIN, e.getMessage());
    }

    @ExceptionHandler(AuthException.class)
    public Result<Void> handleAuth(AuthException e) {
        if (e.getResultCode() != null) {
            return Result.error(e.getResultCode());
        }
        return Result.error(SystemCodeEnum.SYSTEM_NO_AUTH, e.getMessage());
    }

    @ExceptionHandler({EquipmentException.class, CameraException.class})
    public Result<Void> handleEquipment(RuntimeException e) {
        String msg = e.getMessage();
        if (e instanceof EquipmentException ee && ee.getMsg() != null) {
            msg = ee.getMsg();
        }
        if (e instanceof CameraException ce && ce.getMsg() != null) {
            msg = ce.getMsg();
        }
        return Result.error(SystemCodeEnum.SYSTEM_ERROR, "设备异常：" + msg);
    }

    @ExceptionHandler({MethodArgumentNotValidException.class, BindException.class})
    public Result<Void> handleValidation(Exception e) {
        String msg = "参数校验失败";
        if (e instanceof MethodArgumentNotValidException ex && ex.getBindingResult().getFieldError() != null) {
            msg = ex.getBindingResult().getFieldError().getDefaultMessage();
        } else if (e instanceof BindException ex && ex.getBindingResult().getFieldError() != null) {
            msg = ex.getBindingResult().getFieldError().getDefaultMessage();
        }
        return Result.error(400, msg);
    }

    @ExceptionHandler({MissingServletRequestParameterException.class, HttpMessageNotReadableException.class})
    public Result<Void> handleBadRequest(Exception e) {
        return Result.error(400, "请求参数不合法：" + e.getMessage());
    }

    @ExceptionHandler(Exception.class)
    public Result<Void> handleException(Exception e, HttpServletRequest request) {
        log.error("请求 {} 发生异常", request.getRequestURI(), e);
        String msg = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
        return Result.error(SystemCodeEnum.SYSTEM_ERROR, msg);
    }
}
