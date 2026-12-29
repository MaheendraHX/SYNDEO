package com.syndeo.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record MessageSendRequest(
        @NotNull(message = "Recipient user ID is required")
        @Positive(message = "Recipient user ID must be positive")
        Long recipientUserId,

        @NotBlank(message = "Message content is required")
        @Size(max = 2000, message = "Message content must not exceed 2000 characters")
        String content
) {}