package com.jule.practical.advice;

import com.jule.practical.domain.R;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * 全局业务参数异常处理器。
 *
 * <p>AgentCommandService 在设备标识无法解析（例如预设设备未绑定 MAC）时抛出
 * {@link IllegalArgumentException}。这里统一转换为项目约定的 {@code R.error(400, message)}，
 * HTTP 状态仍为 200，前端 api/http.ts 会读取 code 与 message 并直接展示给用户，
 * 避免把雪花 ID 误下发到 Python Agent 产生难以理解的「设备没有连接」错误。
 */
@Slf4j
@RestControllerAdvice
public class ApiExceptionHandler {

    /**
     * 处理参数不合法异常。
     *
     * @param ex 参数异常（message 为可直接展示的中文提示）
     * @return 统一错误响应
     */
    @ExceptionHandler(IllegalArgumentException.class)
    @ResponseStatus(HttpStatus.OK)
    public R<Void> handleIllegalArgument(IllegalArgumentException ex) {
        log.warn("请求参数不合法：{}", ex.getMessage());
        return R.error(400, ex.getMessage());
    }
}
