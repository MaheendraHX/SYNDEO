package com.syndeo.backend.dto;

import java.time.Instant;

public record InvitationResponse(
        long id,
        long senderUserId,
        String senderName,
        long recipientUserId,
        String recipientName,
        Long circleId,
        String circleName,
        Long projectId,
        String projectName,
        String status,
        Instant createdAt,
        Instant respondedAt
) {
}