package org.example.aiknowledgebase.interceptor;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.example.aiknowledgebase.common.JwtUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.*;

class JwtInterceptorTest {
    private JwtUtil jwtUtil;
    private JwtInterceptor interceptor;

    @BeforeEach
    void setUp() {
        jwtUtil = new JwtUtil();
        ReflectionTestUtils.setField(jwtUtil, "secret",
                "dGVzdC1vbmx5LWtleS10aGF0LWlzLWF0LWxlYXN0LTMyLWJ5dGVz");
        ReflectionTestUtils.setField(jwtUtil, "expiration", 60_000L);
        interceptor = new JwtInterceptor(jwtUtil, new ObjectMapper());
    }

    @Test
    void missingBearerHeaderReturnsUtf8Json401() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();

        boolean allowed = interceptor.preHandle(new MockHttpServletRequest(), response, new Object());

        assertFalse(allowed);
        assertEquals(401, response.getStatus());
        assertTrue(response.getContentType().startsWith("application/json"));
        assertTrue(response.getContentAsString().contains("\"code\":401"));
    }

    @Test
    void validTokenAddsTrustedUserIdToRequest() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer " + jwtUtil.generateToken(42L, "alice"));

        boolean allowed = interceptor.preHandle(request, new MockHttpServletResponse(), new Object());

        assertTrue(allowed);
        assertEquals(42L, request.getAttribute("userId"));
    }
}
