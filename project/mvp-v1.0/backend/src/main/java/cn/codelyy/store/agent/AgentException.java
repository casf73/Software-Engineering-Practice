package cn.codelyy.store.agent;

public class AgentException extends RuntimeException {
    public final int status;
    public final String code;
    public final String param;
    public com.fasterxml.jackson.databind.JsonNode order;
    public AgentException(int status, String code, String message, String param) {
        super(message);
        this.status = status;
        this.code = code;
        this.param = param;
    }
}
