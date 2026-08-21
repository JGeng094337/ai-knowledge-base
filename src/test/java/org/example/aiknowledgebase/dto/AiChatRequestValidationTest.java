package org.example.aiknowledgebase.dto;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AiChatRequestValidationTest {

    private final Validator validator =
            Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void rejectsNonPositiveKnowledgeBaseId() {
        var violations = validator.validate(new AiChatRequest("问题", 0));

        assertEquals(1, violations.size());
        assertEquals("kbId", violations.iterator().next().getPropertyPath().toString());
    }

    @Test
    void allowsMissingKnowledgeBaseIdForOrdinaryChat() {
        assertTrue(validator.validate(new AiChatRequest("问题", null)).isEmpty());
    }
}
