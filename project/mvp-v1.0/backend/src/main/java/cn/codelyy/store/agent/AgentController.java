package cn.codelyy.store.agent;

import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.servlet.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.ResponseEntity;
import java.util.Map;

@RestController
public class AgentController {
    private final AgentService service;
    private final MerchantChat chat;
    public AgentController(AgentService service,MerchantChat chat){this.service=service;this.chat=chat;}
    @GetMapping("/api/agent/feed")
    public ObjectNode feed(@RequestParam(defaultValue="1") int page,@RequestParam(defaultValue="50") int size){return service.feed(page,size);}
    @GetMapping("/.well-known/acp.json")
    public Map<String,Object> discovery(){
        String base=service.base();
        return Map.of("name",service.settings().path("name").asText("在线购物系统"),
            "protocol",Map.of("name","acp","supported_versions",java.util.List.of("2026-11-19")),
            "versions",java.util.List.of("2026-11-19"),"transports",java.util.List.of("rest"),
            "capabilities",Map.of("services",java.util.List.of("product_feed","carts","checkout")),
            "endpoints",Map.of("product_feed",base+"/api/agent/feed","carts",base+"/carts",
                "checkout_sessions",base+"/checkout_sessions","checkout",base+"/checkout_sessions","agent_chat",base+"/api/agent/chat"));
    }
    @GetMapping("/api/public/agent-carts/{id}")
    public ObjectNode publicCart(@PathVariable String id){
        ObjectNode result=service.read(id,true);
        result.remove("buyer");
        return result;
    }
    @GetMapping("/carts/{id}") public ObjectNode cart(@PathVariable String id){return service.read(id,true);}
    @GetMapping("/checkout_sessions/{id}") public ObjectNode session(@PathVariable String id){return service.read(id,false);}
    @PutMapping("/carts/{id}") public ObjectNode updateCart(@PathVariable String id,@RequestBody ObjectNode body){return service.mutate("cart",id,"update",body);}
    @PostMapping({"/carts","/carts/{id}/cancel","/checkout_sessions","/checkout_sessions/{id}","/checkout_sessions/{id}/complete","/checkout_sessions/{id}/cancel"})
    public ResponseEntity<ObjectNode> mutate(@PathVariable(required=false) String id,@RequestBody(required=false) ObjectNode body,
            @RequestHeader(value="Idempotency-Key",required=false) String key,HttpServletRequest request){
        ObjectNode payload=body==null?com.fasterxml.jackson.databind.node.JsonNodeFactory.instance.objectNode():body;
        String path=request.getRequestURI();String kind=path.startsWith("/carts")?"cart":"session";
        String action=path.endsWith("/cancel")?"cancel":path.endsWith("/complete")?"complete":id==null?"create":"update";
        var response=service.execute(path,key,payload,()->service.mutate(kind,id,action,payload));
        return ResponseEntity.status(id==null?201:200).header("Idempotent-Replayed",Boolean.toString(response.replayed())).body(response.value());
    }
    @PostMapping("/api/agent/chat") public ResponseEntity<ObjectNode> chat(@RequestBody ObjectNode body,
            @RequestHeader(value="Idempotency-Key",required=false)String key){
        // 商家答疑协议只要求鉴权，未携带幂等键的请求也必须正常处理。
        if(key==null || key.isBlank())return ResponseEntity.ok(chat.ask(body));
        var response=service.execute("/api/agent/chat",key,body,()->chat.ask(body));
        return ResponseEntity.ok().header("Idempotent-Replayed",Boolean.toString(response.replayed())).body(response.value());
    }
}
