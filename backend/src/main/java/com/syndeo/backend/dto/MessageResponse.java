package com.syndeo.backend.dto;

import java.time.Instant;

public record MessageResponse(
        long id,
        long senderUserId,
        String senderName,
        long recipientUserId,
        String recipientName,
        String content,
        Instant createdAt,
        Instant readAt
) {}