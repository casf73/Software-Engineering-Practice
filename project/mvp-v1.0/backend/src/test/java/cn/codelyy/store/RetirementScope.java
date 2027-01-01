package cn.codelyy.store;
import java.nio.file.*;
import java.util.*;
import com.fasterxml.jackson.databind.ObjectMapper;
/** Explicit retirement registry. Fixtures and their historical results remain unchanged. */
final class RetirementScope {
    private static final Set<String> RETIRED = load();
    static boolean isActive(Path fixture) {
        String path = fixture.toAbsolutePath().normalize().toString().replace('\\', '/');
        return RETIRED.stream().noneMatch(path::endsWith);
    }
    private static Set<String> load() {
        for (Path root = Path.of("").toAbsolutePath(); root != null; root = root.getParent()) {
            Path registry = root.resolve("tests/第六轮功能退役/retired-fixtures.json");
            if (!Files.isRegularFile(registry)) continue;
            try {
                Set<String> values = new HashSet<>();
                for (var item : new ObjectMapper().readTree(Files.readString(registry))) values.add(item.path("path").asText());
                return values;
            } catch (Exception error) { throw new IllegalStateException("无法读取功能退役登记表", error); }
        }
        throw new IllegalStateException("缺少功能退役登记表");
    }
}
