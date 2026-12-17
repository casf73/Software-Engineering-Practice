package cn.codelyy.store.agent;

import org.springframework.web.bind.annotation.*;
import org.springframework.core.annotation.Order;
import org.springframework.http.ResponseEntity;
import java.util.Map;

@RestControllerAdvice(assignableTypes={AgentController.class,AgentWebController.class,BuyerAgentController.class})
@Order(-10)
public class AgentErrorHandler {
    public static Map<String,Object> body(AgentException error){
        java.util.Map<String,Object> result = new java.util.LinkedHashMap<>(Map.of("type",error.status>=500?"processing_error":error.code.equals("ORDER_ALREADY_EXISTS")?"request_not_idempotent":"invalid_request",
            "code",error.code,"message",error.getMessage(),"param",error.param));
        if (error.order != null && !error.order.isMissingNode()) result.put("order",error.order);
        return result;
    }
    @ExceptionHandler(AgentException.class)
    ResponseEntity<?> handle(AgentException error){return ResponseEntity.status(error.status).body(body(error));}
    @ExceptionHandler(Exception.class)
    ResponseEntity<?> invalid(Exception error){
        if(error instanceof cn.codelyy.store.api.ApiException failure) {
            return handle(new AgentException(failure.getStatus().value(),"INVALID_PARAMS",failure.getMessage(),""));
        }
        if(error instanceof org.springframework.dao.DataIntegrityViolationException) {
            return handle(new AgentException(409,"INVALID_PARAMS","用户名或邮箱已被使用，请检查资料后重试","username/email"));
        }
        boolean parameter=error instanceof org.springframework.web.bind.MethodArgumentNotValidException || error instanceof org.springframework.http.converter.HttpMessageNotReadableException
            || error instanceof org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
        return handle(new AgentException(parameter?400:500,parameter?"INVALID_PARAMS":"INTERNAL_ERROR",parameter?"请求参数格式不正确":"接入服务暂时无法处理请求",""));
    }
}
