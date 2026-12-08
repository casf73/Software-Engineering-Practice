package cn.codelyy.store;

import cn.codelyy.store.repository.ProductRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:store-test;DB_CLOSE_DELAY=-1",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "app.upload-directory=target/test-uploads"
})
@AutoConfigureMockMvc
class StoreFlowIntegrationTest {
    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper mapper;
    @Autowired private ProductRepository products;

    @BeforeEach
    void clearTestData() {
        products.deleteAll();
    }

    @ParameterizedTest(name = "T01 {index} {0}")
    @MethodSource("casesT01")
    @DisplayName("T01 卖家登录、鉴权和退出")
    void sellerLoginAndAuthorization(Path instanceFile) throws Exception {
        String wrongPassword = fixture(instanceFile).path("input").path("wrongPassword").asText();
        mvc.perform(get("/api/seller/products")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/seller/login").contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of("username", "admin", "password", wrongPassword))))
                .andExpect(status().isUnauthorized());

        MockHttpSession session = login();
        JsonNode state = body(mvc.perform(get("/api/seller/session").session(session))
                .andExpect(status().isOk()).andReturn());
        assertTrue(state.path("authenticated").asBoolean());
        mvc.perform(get("/api/seller/products").session(session)).andExpect(status().isOk());
        mvc.perform(post("/api/seller/logout").session(session)).andExpect(status().isNoContent());
        mvc.perform(get("/api/seller/products").session(session)).andExpect(status().isUnauthorized());
    }

    @ParameterizedTest(name = "T02 {index} {0}")
    @MethodSource("casesT02")
    @DisplayName("T02 商品必填校验、发布和编辑")
    void productCreationAndValidation(Path instanceFile) throws Exception {
        JsonNode input = fixture(instanceFile).path("input");
        String productName = input.path("productName").asText();
        String updatedName = input.path("updatedName").asText();
        int price = input.path("price").asInt();
        MockHttpSession session = login();
        mvc.perform(get("/api/public/products/current")).andExpect(status().isNotFound());
        mvc.perform(post("/api/seller/products").session(session).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\",\"price\":88}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/seller/products").session(session).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"测试商品\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/seller/products").session(session).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"测试商品\",\"price\":0}"))
                .andExpect(status().isBadRequest());

        JsonNode created = createProduct(session, productName, price);
        assertEquals("ON_SALE", created.path("status").asText());
        assertEquals(productName, created.path("name").asText());
        assertEquals(0, created.path("images").size());
        JsonNode changed = body(mvc.perform(put("/api/seller/products/current").session(session)
                        .contentType(MediaType.APPLICATION_JSON).content(productJson(updatedName, price + 11)))
                .andExpect(status().isOk()).andReturn());
        assertEquals(updatedName, changed.path("name").asText());
        assertEquals(updatedName, body(mvc.perform(get("/api/public/products/current"))
                .andExpect(status().isOk()).andReturn()).path("name").asText());
    }

    @Disabled("随 V6.0 功能退役停用（对应删除清单 #2-#10）")
    @Test
    @DisplayName("T03 买家提交、唯一口令码、FIFO、撤销、重排和作废（已停用）")
    void queueAndIntentActions() {}

    @Disabled("随 V6.0 功能退役停用（对应删除清单 #6-#7、#11）")
    @Test
    @DisplayName("T04 开始交易只选队首，冻结期间等待者可撤销，交易者不可撤销（已停用）")
    void tradeFreezeAndCancellation() {}

    @Disabled("随 V6.0 功能退役停用（对应删除清单 #7、#10-#11）")
    @Test
    @DisplayName("T05 交易失败并作废（已停用）")
    void failedTradeVoidsCurrentIntent() {}

    @Disabled("随 V6.0 功能退役停用（对应删除清单 #6-#7、#10-#11）")
    @Test
    @DisplayName("T06 交易失败并重排（已停用）")
    void failedTradeRequeuesWithSameCode() {}

    @Disabled("随 V6.0 功能退役停用（对应删除清单 #7、#10-#11）")
    @Test
    @DisplayName("T07 交易成功（已停用）")
    void successfulTradeDelistsProduct() {}

    @ParameterizedTest(name = "T08 {index} {0}")
    @MethodSource("casesT08")
    @DisplayName("T08 卖家主动下架并允许发布下一件")
    void sellerDelistsProduct(Path instanceFile) throws Exception {
        MockHttpSession session = login();
        createProduct(session);
        mvc.perform(post("/api/seller/products/current/delist").session(session))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/public/products/current")).andExpect(status().isNotFound());
        assertEquals("ON_SALE", createProduct(session).path("status").asText());
    }

    @ParameterizedTest(name = "T09 {index} {0}")
    @MethodSource("casesT09")
    @DisplayName("T09 图片上传：格式、大小和多图支持")
    void imageUploadValidation(Path instanceFile) throws Exception {
        JsonNode input = fixture(instanceFile).path("input");
        Path folder = instanceFile.getParent();
        MockHttpSession session = login();
        createProduct(session);
        MockMultipartFile png = new MockMultipartFile("file", input.path("png").asText(), "image/png",
                Files.readAllBytes(folder.resolve(input.path("png").asText())));
        JsonNode uploaded = body(mvc.perform(multipart("/api/seller/products/image").file(png).session(session))
                .andExpect(status().isOk()).andReturn());
        String imageUrl = uploaded.path("url").asText();
        assertTrue(imageUrl.startsWith("/uploads/"));
        MockMultipartFile jpg = new MockMultipartFile("file", input.path("jpg").asText(), "image/jpeg",
                Files.readAllBytes(folder.resolve(input.path("jpg").asText())));
        mvc.perform(multipart("/api/seller/products/image").file(jpg).session(session))
                .andExpect(status().isOk());

        String oneImage = "{\"name\":\"测试商品\",\"price\":88,\"images\":[\"" + imageUrl + "\"]}";
        JsonNode updated = body(mvc.perform(put("/api/seller/products/current").session(session)
                        .contentType(MediaType.APPLICATION_JSON).content(oneImage))
                .andExpect(status().isOk()).andReturn());
        assertEquals(1, updated.path("images").size());
        MockMultipartFile other = new MockMultipartFile("file", input.path("invalid").asText(), "text/plain",
                Files.readAllBytes(folder.resolve(input.path("invalid").asText())));
        mvc.perform(multipart("/api/seller/products/image").file(other).session(session))
                .andExpect(status().isBadRequest());
        MockMultipartFile oversized = new MockMultipartFile("file", input.path("oversized").asText(), "image/png",
                Files.readAllBytes(folder.resolve(input.path("oversized").asText())));
        mvc.perform(multipart("/api/seller/products/image").file(oversized).session(session))
                .andExpect(status().isBadRequest());
    }

    @ParameterizedTest(name = "T10 {index} {0}")
    @MethodSource("casesT10")
    @DisplayName("T10 既有图片记录的首图顺序兼容")
    void oldMultiImageProductReturnsAllImages(Path instanceFile) throws Exception {
        JsonNode input = fixture(instanceFile).path("input");
        String firstImage = input.path("firstImage").asText();
        String secondImage = input.path("secondImage").asText();
        MockHttpSession session = login();
        createProduct(session);
        var stored = products.findAll().get(0);
        stored.setImageUrls(firstImage + "|" + secondImage);
        products.saveAndFlush(stored);

        JsonNode current = body(mvc.perform(get("/api/public/products/current"))
                .andExpect(status().isOk()).andReturn());
        assertFalse(current.path("images").isEmpty());
        assertEquals(firstImage, current.path("images").get(0).asText());
    }

    @Test
    @DisplayName("全部 17 个总用例各有 8 个可读取的测试实例")
    void fixtureCatalogIsComplete() throws Exception {
        for (int i = 1; i <= 10; i++) verifyThreeFixtures("T%02d".formatted(i), "automated");
        for (int i = 1; i <= 7; i++) verifyThreeFixtures("U%02d".formatted(i), "manual");
    }

    private void verifyThreeFixtures(String caseId, String mode) throws Exception {
        var paths = fixturePaths(caseId).toList();
        assertEquals(8, paths.size(), caseId + " 必须有 8 个实例");
        for (int i = 0; i < paths.size(); i++) {
            JsonNode data = fixture(paths.get(i));
            assertEquals(caseId + "-%02d".formatted(i + 1), data.path("id").asText());
            assertEquals(caseId, data.path("caseId").asText());
            assertEquals(mode, data.path("mode").asText());
            assertFalse(data.path("expected").asText().isBlank());
        }
    }

    private static Stream<Path> casesT01() { return fixturePaths("T01").limit(3); }
    private static Stream<Path> casesT02() { return fixturePaths("T02").limit(3); }
    private static Stream<Path> casesT08() { return fixturePaths("T08").limit(3); }
    private static Stream<Path> casesT09() { return fixturePaths("T09").limit(3); }
    private static Stream<Path> casesT10() { return fixturePaths("T10").limit(3); }

    private static Stream<Path> fixturePaths(String caseId) {
        Path directory = Path.of(System.getProperty("user.dir")).toAbsolutePath();
        while (directory != null) {
            Path candidate = directory.resolve("tests").resolve("验收测试数据").resolve(caseId.startsWith("T") ? "接口测试" : "功能测试").resolve(caseId);
            if (Files.isDirectory(candidate)) {
                try (Stream<Path> paths = Files.list(candidate)) {
                    return paths.filter(Files::isDirectory).sorted().map(path -> path.resolve("instance.json"))
                            .toList().stream();
                } catch (IOException error) {
                    throw new IllegalStateException("无法读取测试实例目录：" + candidate, error);
                }
            }
            directory = directory.getParent();
        }
        throw new IllegalStateException("找不到 tests/验收测试数据/" + caseId);
    }

    private JsonNode fixture(Path path) throws IOException {
        return mapper.readTree(Files.readString(path, StandardCharsets.UTF_8));
    }

    private MockHttpSession login() throws Exception {
        MvcResult result = mvc.perform(post("/api/seller/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"admin\",\"password\":\"123456\"}"))
                .andExpect(status().isOk()).andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }

    private JsonNode createProduct(MockHttpSession session) throws Exception {
        return createProduct(session, "测试商品", 88);
    }

    private JsonNode createProduct(MockHttpSession session, String name, int price) throws Exception {
        return body(mvc.perform(post("/api/seller/products").session(session)
                        .contentType(MediaType.APPLICATION_JSON).content(productJson(name, price)))
                .andExpect(status().isCreated()).andReturn());
    }

    private String productJson(String name, int price) {
        return "{\"name\":\"" + name + "\",\"price\":" + price + ",\"description\":\"测试描述\",\"images\":[]}";
    }

    private JsonNode body(MvcResult result) throws Exception {
        return mapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }
}
