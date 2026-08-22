package org.example.aiknowledgebase.dto;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ConversationChatRequestValidationTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void rejectsBlankMessage() {
        var violations = validator.validate(new ConversationChatRequest("   "));

        assertEquals(1, violations.size());
    }

    @Test
    void rejectsMessageLongerThanFourThousandCharacters() {
        var violations = validator.validate(new ConversationChatRequest("x".repeat(4001)));

        assertEquals(1, violations.size());
    }
}
