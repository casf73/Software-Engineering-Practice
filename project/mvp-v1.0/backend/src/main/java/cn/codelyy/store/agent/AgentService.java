package cn.codelyy.store.agent;

import cn.codelyy.store.domain.*;
import cn.codelyy.store.repository.*;
import cn.codelyy.store.commerce.CommerceService;
import cn.codelyy.store.service.PasswordHasher;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.*;
import jakarta.persistence.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.*;
import java.util.*;

@Service
@Transactional
public class AgentService {
    private final EntityManager db;
    private final ObjectMapper json;
    private final ProductRepository products;
    private final SellerAccountRepository sellers;
    private final CommerceService commerce;
    public AgentService(EntityManager db, ObjectMapper json, ProductRepository products,
                        SellerAccountRepository sellers, CommerceService commerce) {
        this.db=db; this.json=json; this.products=products; this.sellers=sellers; this.commerce=commerce;
    }
    private void lock() { sellers.findLockedById(1L).orElseThrow(); }
    private ObjectNode object() { return json.createObjectNode(); }
    private ObjectNode parse(String text) {
        try { return (ObjectNode)json.readTree(text); }
        catch(Exception error) { throw new IllegalStateException("智能体记录读取失败", error); }
    }
    private void store(String id, String kind, ObjectNode value, Instant expires) {
        AgentRecord record=db.find(AgentRecord.class,id);
        if(record==null) db.persist(new AgentRecord(id,kind,value.toString(),expires));
        else record.payload=value.toString();
    }
    public ObjectNode settings() {
        lock();
        AgentRecord record=db.find(AgentRecord.class,"settings");
        if(record!=null) return parse(record.payload);
        ObjectNode config=object().put("group","").put("name","在线购物系统").put("baseUrl","")
            .put("apiKey", "sk_"+UUID.randomUUID().toString().replace("-", "")).put("submitted",false);
        config.putArray("capabilities").add("商品咨询").add("定制").add("售后").add("规格细节");
        store("settings","settings",config,null); return config;
    }
    public ObjectNode saveSettings(ObjectNode body) {
        ObjectNode config=settings();
        String base=body.path("baseUrl").asText().replaceAll("/+$", "");
        if(!base.isEmpty()) publicUrl(base);
        config.put("baseUrl",base).put("group",body.path("group").asText()).put("name",body.path("name").asText());
        if(body.path("capabilities").isArray()) config.set("capabilities",body.get("capabilities"));
        config.put("submitted",false); config.remove("lastTest");
        store("settings","settings",config,null); return config;
    }
    public ObjectNode rotateKey() {
        ObjectNode config=settings(); config.put("apiKey","sk_"+UUID.randomUUID().toString().replace("-", ""));
        config.put("submitted",false); config.remove("lastTest"); store("settings","settings",config,null);return config;
    }
    public String base() { String value=settings().path("baseUrl").asText(); return value.isBlank()?"http://localhost:8080":value; }
    public static void publicUrl(String value) {
        try {
            var uri=java.net.URI.create(value); String host=uri.getHost();
            if(!"https".equals(uri.getScheme()) || host==null || uri.getUserInfo()!=null || uri.getPort()!=-1 && uri.getPort()!=443)
                throw new IllegalArgumentException();
            String lower=host.toLowerCase(Locale.ROOT);
            if(lower.equals("localhost") || lower.endsWith(".localhost") || lower.endsWith(".local") || lower.contains(":"))throw new IllegalArgumentException();
            if(lower.matches("[0-9.]+")) {
                var address=java.net.InetAddress.getByName(lower);
                if(address.isAnyLocalAddress() || address.isLoopbackAddress() || address.isSiteLocalAddress() || address.isLinkLocalAddress() || address.isMulticastAddress())throw new IllegalArgumentException();
            }
        } catch(Exception error) { throw new AgentException(400,"INVALID_PARAMS","请填写公网 HTTPS 地址","images"); }
    }
    private Product product(String id) {
        try { return products.findById(Long.parseLong(id)).orElseThrow(()->new AgentException(404,"PRODUCT_NOT_FOUND","商品不存在","line_items.id")); }
        catch(NumberFormatException error){throw new AgentException(400,"INVALID_PARAMS","商品编号必须为数字字符串","line_items.id");}
    }
    public ObjectNode information(Long id) {
        Product p=product(id.toString());return p.getAgentInformation()==null?object().put("sku","").put("description","").set("attributes",object()):parse(p.getAgentInformation());
    }
    public ObjectNode preview(Long id) { return feedProduct(product(id.toString())); }
    public ObjectNode saveInformation(Long id,ObjectNode value) {
        lock(); Product p=product(id.toString());
        if(!value.path("attributes").isObject())throw new AgentException(400,"INVALID_PARAMS","属性必须为键值对象","attributes");
        value.path("attributes").fields().forEachRemaining(entry->{
            JsonNode v=entry.getValue();
            if(!v.isTextual() && !(v.isArray() && java.util.stream.StreamSupport.stream(v.spliterator(),false).allMatch(JsonNode::isTextual)))
                throw new AgentException(400,"INVALID_PARAMS","属性值须为文字或文字数组","attributes");
        });
        if(value.path("images").isArray()) value.path("images").forEach(image->{ if(!image.asText().startsWith("/uploads/")) publicUrl(image.asText()); });
        if(value.toString().length()>30000)throw new AgentException(400,"INVALID_PARAMS","商品智能体信息过长","attributes");
        p.setAgentInformation(value.toString());return feedProduct(p);
    }
    private String plain(String text) {return org.springframework.web.util.HtmlUtils.htmlUnescape(text==null?"":text).replaceAll("<[^>]*>"," ").trim();}
    public ObjectNode feedProduct(Product p) {
        ObjectNode info=p.getAgentInformation()==null?object():parse(p.getAgentInformation());
        ObjectNode out=object().put("id",p.getId().toString()).put("sku",info.path("sku").asText(""))
            .put("name",p.getName()).put("price",p.getPrice().movePointRight(2).longValueExact()).put("stock",p.getStock())
            .put("category",p.getCategory()==null?"":p.getCategory().getName())
            .put("description",plain(info.path("description").asText().isBlank()?p.getDescription():info.path("description").asText()));
        out.set("attributes",info.path("attributes").isObject()?info.get("attributes"):object());
        ArrayNode images=out.putArray("images");
        if(info.path("images").isArray() && !info.path("images").isEmpty())info.path("images").forEach(image -> images.add(image.asText().startsWith("/uploads/") ? base()+image.asText() : image.asText()));
        else if(p.getImageUrls()!=null)for(String image:p.getImageUrls().split("\\|"))if(!image.isBlank())images.add(image.startsWith("/")?base()+image:image);
        images.forEach(image->{ if(!image.asText().startsWith("http://localhost:8080/uploads/")) publicUrl(image.asText()); });
        if(p.getCreatedAt()!=null)out.put("created_at",p.getCreatedAt().atZone(ZoneId.of("Asia/Shanghai")).toInstant().toString());
        if(p.getUpdatedAt()!=null)out.put("updated_at",p.getUpdatedAt().atZone(ZoneId.of("Asia/Shanghai")).toInstant().toString());
        return out;
    }
    public ObjectNode feed(int page,int size) {
        if(page<1 || size<1 || size>100)throw new AgentException(400,"INVALID_PARAMS","page 至少为 1，size 为 1 至 100","page/size");
        var rows=products.findAll().stream().filter(p->p.getStatus()==ProductStatus.ON_SALE && p.getStock()>0).sorted(Comparator.comparing(Product::getId)).toList();
        ObjectNode out=object().put("page",page).put("size",size).put("total",rows.size());
        ArrayNode list=out.putArray("products");rows.stream().skip((long)(page-1)*size).limit(size).forEach(p->list.add(feedProduct(p)));return out;
    }
    private ObjectNode resource(String id,String kind) {
        AgentRecord row=db.find(AgentRecord.class,id);
        if(row==null || !kind.equals(row.kind) || row.expiresAt!=null && !row.expiresAt.isAfter(Instant.now()))
            throw new AgentException(404,kind.equals("cart")?"CART_NOT_FOUND":"SESSION_NOT_FOUND","记录不存在或已过期","id");
        return parse(row.payload);
    }
    private LinkedHashMap<Long,Integer> quantities(JsonNode lines) {
        if(!lines.isArray() || lines.size()>100)throw new AgentException(400,"INVALID_PARAMS","商品行项须为数组，最多 100 项","line_items");
        LinkedHashMap<Long,Integer> result=new LinkedHashMap<>();
        for(JsonNode line:lines) {
            if(line.has("design") || line.has("customization"))throw new AgentException(400,"INVALID_PARAMS","定制方案请在商城在线定制专区下单","line_items.design");
            Product p=product(line.path("id").asText()); JsonNode quantity=line.path("quantity");
            if(!quantity.isIntegralNumber() || !quantity.canConvertToInt() || quantity.intValue()<1 || result.containsKey(p.getId()))
                throw new AgentException(400,"INVALID_PARAMS","数量必须为正整数，商品不能重复","line_items.quantity");
            result.put(p.getId(),quantity.intValue());
        }
        return result;
    }
    private ObjectNode priced(ObjectNode value,boolean cart) {
        var amounts=quantities(value.path("requested_lines")); java.math.BigInteger total=java.math.BigInteger.ZERO;ArrayNode lines=object().putArray("items");
        int index=0;
        for(var entry:amounts.entrySet()) {
            Product p=product(entry.getKey().toString());long price=p.getPrice().movePointRight(2).longValueExact();
            java.math.BigInteger subtotal=java.math.BigInteger.valueOf(price).multiply(java.math.BigInteger.valueOf(entry.getValue())); total=total.add(subtotal);
            ObjectNode line=object().put("id",cart?"li_"+(++index):p.getId().toString()).put("quantity",entry.getValue());
            if(cart) {
                line.set("item",object().put("id",p.getId().toString()).put("name",p.getName()).put("unit_amount",price));
                line.putArray("totals").add(object().put("type","subtotal").put("amount",subtotal));
            } else line.put("name",p.getName()).put("unit_price",price).put("line_total",subtotal);
            lines.add(line);
        }
        ObjectNode out=value.deepCopy();out.remove("requested_lines");out.set("line_items",lines);out.put("currency","CNY");
        out.putArray("totals").add(object().put(cart?"type":"label","subtotal").put("amount",total));
        if(cart)((ArrayNode)out.get("totals")).add(object().put("type","total").put("amount",total));return out;
    }
    public ObjectNode read(String id,boolean cart) {
        lock();ObjectNode value=resource(id,cart?"cart":"session");
        return !cart && !value.path("status").asText().equals("in_progress")?value:priced(value,cart);
    }
    private Customer buyer(JsonNode body) {
        String email=body.path("email").asText().trim().toLowerCase(Locale.ROOT);
        if(!email.isEmpty()) {
            if(email.length()>254 || !email.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+"))throw new AgentException(400,"INVALID_PARAMS","下单邮箱格式不正确","buyer.email");
            var found=db.createQuery("select c from Customer c where c.email = :email",Customer.class).setParameter("email",email).getResultList();
            if(!found.isEmpty())return found.get(0);
        }
        Customer c=new Customer();String username="agent_"+UUID.randomUUID().toString().replace("-", "").substring(0,24);
        c.setUsername(username);c.setUsernameKey(username);c.setEmail(email.isEmpty()?null:email);c.setPhone(email.isEmpty()?"未提供":email.substring(0,Math.min(30,email.length())));
        c.setPasswordHash(PasswordHasher.hash(UUID.randomUUID().toString()));c.setAgentUnclaimed(true);db.persist(c);db.flush();return c;
    }
    public ObjectNode mutate(String kind,String id,String action,ObjectNode body) {
        lock();boolean cart=kind.equals("cart");
        ObjectNode value=id==null?object().put("id",(cart?"cart_":"cs_")+UUID.randomUUID()):resource(id,kind);
        if(!cart && id!=null && !value.path("status").asText().equals("in_progress")) {
            AgentException error=new AgentException(action.equals("complete") && value.has("order")?409:405,
                action.equals("complete") && value.has("order")?"ORDER_ALREADY_EXISTS":"INVALID_PARAMS","会话已结束，不能重复操作","status");
            error.order=value.path("order");throw error;
        }
        if(action.equals("cancel")) {
            if(cart) { ObjectNode snapshot=priced(value,true);db.remove(db.find(AgentRecord.class,id));return snapshot; }
            ObjectNode out=priced(value,false);out.put("status","canceled");store(id,kind,out,null);return out;
        }
        if(body.has("currency") && !body.path("currency").asText().equals("CNY"))throw new AgentException(400,"INVALID_PARAMS","币种必须为 CNY","currency");
        if(body.has("line_items"))value.set("requested_lines",body.get("line_items"));
        else if(id==null)value.putArray("requested_lines");
        else if(cart && action.equals("update"))throw new AgentException(400,"INVALID_PARAMS","全量替换必须提供 line_items","line_items");
        if(body.has("buyer")) {
            if(!body.path("buyer").isObject())throw new AgentException(400,"INVALID_PARAMS","买家资料必须为对象","buyer");
            ObjectNode buyer=value.path("buyer").isObject()?((ObjectNode)value.path("buyer")).deepCopy():object();
            buyer.setAll((ObjectNode)body.get("buyer"));value.set("buyer",buyer);
        }
        if(!value.has("buyer"))value.set("buyer",object());
        quantities(value.path("requested_lines"));
        if(cart) {
            if(id==null)value.put("expires_at",Instant.now().plusSeconds(86400).toString());
            value.put("continue_url",base()+"/agent/cart/"+value.path("id").asText());store(value.path("id").asText(),kind,value,Instant.parse(value.path("expires_at").asText()));return priced(value,true);
        }
        value.put("status","in_progress");
        value.putArray("messages");
        String self=base()+"/checkout_sessions/"+value.path("id").asText();
        value.putArray("links").add(object().put("rel","self").put("href",self))
            .add(object().put("rel","complete").put("href",self+"/complete"))
            .add(object().put("rel","cancel").put("href",self+"/cancel"));
        if(action.equals("complete")) {
            var quantities=quantities(value.path("requested_lines"));
            if(quantities.isEmpty())throw new AgentException(400,"INVALID_PARAMS","结算至少需要一件商品","line_items");
            int index=0;
            for(var entry:quantities.entrySet()) {
                Product p=products.findLockedById(entry.getKey()).orElseThrow();
                db.refresh(p, LockModeType.PESSIMISTIC_WRITE);
                if(p.getStatus()!=ProductStatus.ON_SALE || p.getStock()<entry.getValue())throw new AgentException(409,"STOCK_NOT_ENOUGH","商品 "+p.getId()+" 库存不足","$.line_items["+index+"].quantity");
                index++;
            }
            Customer customer=buyer(value.path("buyer"));
            var order=commerce.createAgentOrder(customer.getId(),value.path("id").asText(),quantities);
            ObjectNode out=priced(value,false);out.put("status","completed");
            out.putArray("links").add(object().put("rel","self").put("href",self));
            out.set("order",object().put("id",order.id().toString()).put("checkout_session_id",value.path("id").asText()).put("permalink_url",base()+"/customer/shop-orders/"+order.id()));
            store(value.path("id").asText(),kind,out,null);return out;
        }
        store(value.path("id").asText(),kind,value,null);return priced(value,false);
    }
    public record Replay(ObjectNode value,boolean replayed) {}
    public Replay execute(String scope,String key,ObjectNode body,java.util.function.Supplier<ObjectNode> operation) {
        lock();
        try {
            if(key==null || !key.matches("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}"))throw new IllegalArgumentException();
            UUID.fromString(key);
        }catch(Exception error){throw new AgentException(400,"INVALID_PARAMS","POST 需要 UUID 格式的 Idempotency-Key","Idempotency-Key");}
        String id="idem_"+key;
        AgentRecord record=db.find(AgentRecord.class,id);
        ObjectNode request=object().put("scope",scope);request.set("body",body);
        if(record!=null) {
            ObjectNode previous=parse(record.payload);
            if(!previous.path("request").equals(request)) {
                AgentException error=new AgentException(409,"ORDER_ALREADY_EXISTS","幂等键已用于不同请求","Idempotency-Key");
                error.order=previous.path("response").path("order");throw error;
            }
            return new Replay((ObjectNode)previous.get("response"),true);
        }
        ObjectNode result=operation.get();ObjectNode saved=object();saved.set("request",request);saved.set("response",result);
        store(id,"idempotency",saved,null);return new Replay(result,false);
    }
    public void recordCall(String endpoint,int status,long elapsed) {
        lock();ObjectNode log=object().put("endpoint",endpoint).put("status",status).put("elapsed",elapsed).put("time",Instant.now().toString());
        store("log_"+UUID.randomUUID(),"call",log,null);
        var old=db.createQuery("select r from AgentRecord r where r.kind = 'call' order by r.id",AgentRecord.class).getResultList();
        if(old.size()>200)old.stream().sorted(Comparator.comparing(row->parse(row.payload).path("time").asText()))
            .limit(old.size()-200).forEach(db::remove);
    }
    public java.util.List<ObjectNode> calls() {
        return db.createQuery("select r from AgentRecord r where r.kind = 'call'",AgentRecord.class).getResultList().stream()
            .map(row->parse(row.payload)).sorted(Comparator.comparing((ObjectNode row)->row.path("time").asText()).reversed()).limit(50).toList();
    }
    public ObjectNode chatFacts(String productId) {
        ObjectNode facts=object().put("售后流程","在已购买订单里按件发起售后，提交标题、描述与凭证图片，由商家协商处理退款、退货退款或换货。具体条件和时效如未记录，须联系卖家确认。").put("售后入口",base()+"/customer/shop-orders");
        if(!productId.isBlank()) {
            Product p=product(productId);ObjectNode info=p.getAgentInformation()==null?object():parse(p.getAgentInformation());
            facts.put("商品",p.getName()).put("价格",p.getPrice()).put("库存",p.getStock()).put("可定制",p.isCustomizable()).put("商品描述",plain(p.getDescription()));
            facts.set("智能体信息",info);
            facts.set("定制配置",json.valueToTree(commerce.sellerCustomization(p.getId())));
            if(p.isCustomizable())facts.put("定制链接",base()+"/customization?product="+p.getId());
        }
        return facts;
    }
    public void saveConversation(String session,ObjectNode request,ObjectNode response) {
        ObjectNode record=object();record.set("request",request);record.set("response",response);
        store("chat_"+UUID.randomUUID(),"chat",record,Instant.now().plusSeconds(86400));
    }
    public void saveSelfTest(ObjectNode result) {
        ObjectNode config=settings();config.set("lastTest",result);store("settings","settings",config,null);
    }
    public ObjectNode submit() {
        ObjectNode config=settings();
        if(config.path("group").asText().isBlank() || config.path("name").asText().isBlank())
            throw new AgentException(400,"INVALID_PARAMS","请先保存小组编号和商城名称","settings");
        JsonNode checks=config.path("lastTest").path("checks");
        if(!checks.isArray() || checks.size()!=5 || java.util.stream.StreamSupport.stream(checks.spliterator(),false).anyMatch(check->!check.path("passed").asBoolean()))
            throw new AgentException(409,"INVALID_PARAMS","请先完成并通过连接自测","lastTest");
        config.put("submitted",true);store("settings","settings",config,null);return config;
    }
}
