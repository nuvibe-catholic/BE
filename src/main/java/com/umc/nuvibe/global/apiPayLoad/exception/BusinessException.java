package com.umc.nuvibe.global.apiPayLoad.exception;

import com.umc.nuvibe.global.apiPayLoad.error.ErrorCode;
import org.springframework.http.HttpStatus;

// 비즈니스상 예외 발생기
public class BusinessException extends RuntimeException {

    private final ErrorCode errorCode;
    // 실패 응답 data 에 함께 내려줄 값 (예: 다음 변경 가능일)
    private final Object data;


    public BusinessException(ErrorCode errorCode) {
        this(errorCode, null);
    }

    public BusinessException(ErrorCode errorCode, Object data) {
        super(errorCode.getMessage());
        this.errorCode = errorCode;
        this.data = data;
    }

    public Object getData() {
        return data;
    }

    public ErrorCode getErrorCode() {
        return errorCode;
    }

    public HttpStatus getHttpStatus() {
        return errorCode.getHttpStatus();
    }

    public String getCode() {
        return errorCode.getCode();
    }

    public String getMessage() {
        return errorCode.getMessage();
    }

}
