package org.example.aiknowledgebase.entity;

public enum DocumentStatus {
    PENDING("pending"),
    PROCESSING("processing"),
    COMPLETED("completed"),
    FAILED("failed"),
    DELETING("deleting"),
    DELETE_FAILED("delete_failed");

    private final String value;

    DocumentStatus(String value) {
        this.value = value;
    }

    public String value() {
        return value;
    }
}
