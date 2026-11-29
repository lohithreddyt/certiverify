package com.certiverify.application.dto;

public class StatusHistoryResponse {

    private final String oldStatus;
    private final String newStatus;
    private final String changedAt;

    public StatusHistoryResponse(
            String oldStatus,
            String newStatus,
            String changedAt) {

        this.oldStatus = oldStatus;
        this.newStatus = newStatus;
        this.changedAt = changedAt;
    }

    public String getOldStatus() {
        return oldStatus;
    }

    public String getNewStatus() {
        return newStatus;
    }

    public String getChangedAt() {
        return changedAt;
    }
}
