package com.syndeo.backend.controller;

import com.syndeo.backend.dto.InvitationCreateRequest;
import com.syndeo.backend.dto.InvitationResponse;
import com.syndeo.backend.service.InvitationService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/invitations")
public class InvitationController {

    private final InvitationService invitationService;

    public InvitationController(InvitationService invitationService) {
        this.invitationService = invitationService;
    }

    @PostMapping
    public InvitationResponse createInvitation(
            @org.springframework.security.core.annotation.AuthenticationPrincipal
            Long userId,
            @Valid @RequestBody InvitationCreateRequest request) {
        return invitationService.createInvitation(userId, request);
    }

    @GetMapping("/incoming")
    public List<InvitationResponse> getIncomingInvitations(
            @org.springframework.security.core.annotation.AuthenticationPrincipal
            Long userId) {
        return invitationService.getIncomingInvitations(userId);
    }

    @GetMapping("/outgoing")
    public List<InvitationResponse> getOutgoingInvitations(
            @org.springframework.security.core.annotation.AuthenticationPrincipal
            Long userId) {
        return invitationService.getOutgoingInvitations(userId);
    }

    @PostMapping("/{invitationId}/accept")
    public InvitationResponse acceptInvitation(
            @org.springframework.security.core.annotation.AuthenticationPrincipal
            Long userId,
            @PathVariable long invitationId) {
        return invitationService.acceptInvitation(userId, invitationId);
    }

    @PostMapping("/{invitationId}/decline")
    public InvitationResponse declineInvitation(
            @org.springframework.security.core.annotation.AuthenticationPrincipal
            Long userId,
            @PathVariable long invitationId) {
        return invitationService.declineInvitation(userId, invitationId);
    }
}