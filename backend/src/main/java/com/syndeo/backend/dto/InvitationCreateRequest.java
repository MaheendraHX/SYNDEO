package com.syndeo.backend.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record InvitationCreateRequest(
        @NotNull
        @Positive
        Long recipientUserId,

        @Positive
        Long circleId,

        @Positive
        Long projectId
) {
}