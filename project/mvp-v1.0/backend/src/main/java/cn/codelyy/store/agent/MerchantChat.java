package cn.codelyy.store.agent;

import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.*;

@Service
public class MerchantChat {
    private final AgentService service;
    private final ObjectMapper json;
    private final String apiKey;
    private final String endpoint;
    private final String model;
    private final HttpClient client=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
    public MerchantChat(AgentService service,ObjectMapper json,@Value("${app.agent.model-key:}")String apiKey,
                        @Value("${app.agent.model-url:https://open.bigmodel.cn/api/paas/v4/chat/completions}")String endpoint,
                        @Value("${app.agent.merchant-model:glm-z1-flash}")String model){
        this.service=service;this.json=json;this.apiKey=apiKey;this.endpoint=endpoint;this.model=model;
    }
    private ObjectNode recordedFactsFallback(String question, String productId, ObjectNode facts) {
        String text = "";
        JsonNode attributes = facts.path("智能体信息").path("attributes");
        if (question.matches("(?s).*(售后|退货|退款|换货|退换).*")) {
            text = facts.path("售后流程").asText();
            if (facts.hasNonNull("售后入口")) text += "\n\n[查看订单并申请售后](" + facts.path("售后入口").asText() + ")";
        } else if (question.matches("(?s).*(定制|自定义|订制|刻字|印字|图案|刻印).*")) {
            if (productId.isBlank()) text = "请提供商品名称或商品编号，以便查询具体商品是否支持定制。";
            else {
                String saved = attributes.path("定制说明").asText("");
                text = !saved.isBlank() ? saved : facts.path("可定制").asBoolean(false)
                    ? "该商品支持在线定制，具体可选项请以商品定制页面为准。" : "该商品目前不支持在线定制。";
                if (facts.path("可定制").asBoolean(false) && facts.hasNonNull("定制链接")) text += "\n\n[进入商品定制](" + facts.path("定制链接").asText() + ")";
            }
        } else if (!productId.isBlank()) {
            List<String> found = new ArrayList<>();
            if (attributes.isObject()) attributes.fields().forEachRemaining(entry -> {
                String label = entry.getKey();
                boolean matches = label.length() >= 2 && question.contains(label);
                matches |= question.matches("(?s).*(材质|材料|用料).*") && label.matches("(?s).*(材质|材料|用料).*");
                matches |= question.matches("(?s).*(尺寸|大小|规格).*") && label.matches("(?s).*(尺寸|规格).*");
                matches |= question.matches("(?s).*(容量|容积).*") && label.matches("(?s).*(容量|容积).*");
                matches |= question.matches("(?s).*(用途|场景|用来做什么).*") && label.matches("(?s).*(用途|场景).*");
                matches |= question.matches("(?s).*(连接|有线|无线).*") && label.contains("连接");
                JsonNode value = entry.getValue();
                if (matches && value.isTextual() && !value.asText().isBlank()) found.add(label + "：" + value.asText());
                else if (matches && value.isArray()) { List<String> values = new ArrayList<>(); value.forEach(v -> { if (v.isTextual()) values.add(v.asText()); }); if (!values.isEmpty()) found.add(label + "：" + String.join("、", values)); }
            });
            if (!found.isEmpty()) text = facts.path("商品").asText() + "：" + String.join("；", found);
            else if (question.matches("(?s).*(介绍|详情|怎么样|什么商品).*") && !facts.path("商品描述").asText().isBlank()) text = facts.path("商品描述").asText();
            else text = "该问题涉及的详细信息目前没有找到，请联系商家确认。";
        }
        if (text.isBlank()) throw new AgentException(503,"INTERNAL_ERROR","商家智能体模型服务繁忙，请稍后重试","model");
        ObjectNode result = json.createObjectNode().put("answer", "模型服务暂时繁忙，以下依据商家已登记资料答复：\n" + text);
        ArrayNode products = result.putArray("products"); if (!productId.isBlank()) products.add(productId);
        return result;
    }
    public ObjectNode ask(ObjectNode body){
        String question=body.path("question").asText();String session=body.path("session_id").asText();
        if(question.isBlank() || question.length()>2000 || session.isBlank() || session.length()>100)
            throw new AgentException(400,"INVALID_PARAMS","请提供 session_id 及 1 至 2000 字的问题","question/session_id");
        if(apiKey.isBlank())throw new AgentException(503,"INTERNAL_ERROR","商家智能体尚未配置 智谱 API 密钥，请联系卖家","model");
        String productId=body.path("context").path("product_id").asText();
        ObjectNode facts=service.chatFacts(productId);
        ObjectNode request=json.createObjectNode().put("model",model).put("temperature",0.1).put("max_tokens",512).put("stream",false);
        if (model.startsWith("deepseek-")) request.putObject("thinking").put("type", "disabled");
        ArrayNode messages=request.putArray("messages");
        messages.addObject().put("role","system").put("content","你是本商城商家答疑助手。仅依据提供的真实数据回答定制、售后和规格问题，不得编造价格、库存、工期、加价、尺寸或退换条件。缺少数据时明确无法确认并建议联系卖家。定制须回商城定制专区下单。引用事实如下："+facts);
        JsonNode history=body.path("context").path("history");
        if(history.isArray()) {
            if(history.size()>20)throw new AgentException(400,"INVALID_PARAMS","历史对话最多 20 条","context.history");
            for(JsonNode entry:history) {
                String role=entry.path("role").asText(),text=entry.path("content").asText();
                if(!Set.of("user","assistant").contains(role) || text.length()>2000)throw new AgentException(400,"INVALID_PARAMS","历史对话格式错误","context.history");
                messages.addObject().put("role",role).put("content",text);
            }
        }
        messages.addObject().put("role","user").put("content",question);
        try {
            var response=client.send(HttpRequest.newBuilder(URI.create(endpoint)).timeout(Duration.ofSeconds(6))
                .header("Authorization","Bearer "+apiKey).header("Content-Type","application/json")
                .POST(HttpRequest.BodyPublishers.ofString(request.toString())).build(),HttpResponse.BodyHandlers.ofString());
            if(response.statusCode()==429 || response.statusCode()==503) return recordedFactsFallback(question,productId,facts);
            if(response.statusCode()!=200)throw new IllegalStateException("模型调用失败");
            String answer=json.readTree(response.body()).path("choices").path(0).path("message").path("content").asText();
            // 部分推理模型将思考标签放在正文内，只返回最终答复。
            answer=answer.replaceAll("(?is)<think>.*?</think>", "").trim();
            if(answer.toLowerCase(Locale.ROOT).contains("<think>")) throw new IllegalStateException("模型答复未完成");
            if(answer.isBlank())throw new IllegalStateException("模型返回空答案");
            if(question.matches("(?s).*(定制|刻字|印字|图案|刻印).*") && facts.path("可定制").asBoolean() && facts.hasNonNull("定制链接"))
                answer += "\n\n[进入商品定制]("+facts.path("定制链接").asText()+")";
            if(question.matches("(?s).*(售后|退货|退款|换货).*") && facts.hasNonNull("售后入口"))
                answer += "\n\n[查看订单并申请售后]("+facts.path("售后入口").asText()+")";
            ObjectNode result=json.createObjectNode().put("answer",answer);ArrayNode references=result.putArray("products");
            if(!productId.isBlank())references.add(productId);
            service.saveConversation(session,body,result);return result;
        } catch(AgentException error) {
            throw error;
        } catch(InterruptedException error) {
            Thread.currentThread().interrupt();throw new AgentException(503,"INTERNAL_ERROR","答疑请求已中断，请重试","model");
        } catch(java.io.IOException | IllegalStateException error) {return recordedFactsFallback(question,productId,facts);}
    }
}
