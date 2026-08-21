package org.example.aiknowledgebase;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = {
        "DB_PASSWORD=test-only",
        "JWT_SECRET=dGVzdC1vbmx5LWtleS10aGF0LWlzLWF0LWxlYXN0LTMyLWJ5dGVz"
})
class AiKnowledgeBaseApplicationTests {

    @Test
    void contextLoads() {
    }

}
