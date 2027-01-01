package cn.codelyy.store.agent;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

@Component
public class AgentAuthFilter extends OncePerRequestFilter {
    private final AgentService service;
    private final ObjectMapper json;
    public AgentAuthFilter(AgentService service,ObjectMapper json){this.service=service;this.json=json;}
    @Override protected boolean shouldNotFilter(HttpServletRequest request){
        String path=request.getRequestURI();
        return !(path.startsWith("/api/agent/") || path.equals("/carts") || path.startsWith("/carts/")
            || path.equals("/checkout_sessions") || path.startsWith("/checkout_sessions/") || path.equals("/.well-known/acp.json"));
    }
    @Override protected void doFilterInternal(HttpServletRequest request,HttpServletResponse response,FilterChain chain) throws IOException,ServletException {
        long start=System.nanoTime();
        try {
            String expected="Bearer "+service.settings().path("apiKey").asText();
            String provided=request.getHeader("Authorization");
            if(provided==null || !MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),provided.getBytes(StandardCharsets.UTF_8)))
                throw new AgentException(401,"UNAUTHORIZED","接入密钥无效","Authorization");
            if(!"2026-11-19".equals(request.getHeader("API-Version")))throw new AgentException(400,"INVALID_PARAMS","API-Version 须为 2026-11-19","API-Version");
            chain.doFilter(request,response);
        } catch(AgentException error) {
            response.setStatus(error.status);response.setContentType("application/json;charset=UTF-8");json.writeValue(response.getWriter(),AgentErrorHandler.body(error));
        } finally {
            service.recordCall(request.getMethod()+" "+request.getRequestURI(),response.getStatus(),(System.nanoTime()-start)/1_000_000);
        }
    }
}
