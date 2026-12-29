package com.syndeo.backend.controller;

import com.syndeo.backend.dto.MessageResponse;
import com.syndeo.backend.dto.MessageSendRequest;
import com.syndeo.backend.service.MessageService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/messages")
public class MessageController {

    private final MessageService messageService;

    public MessageController(MessageService messageService) {
        this.messageService = messageService;
    }

    @PostMapping
    public MessageResponse sendMessage(
            @org.springframework.security.core.annotation.AuthenticationPrincipal
            Long userId,
            @Valid @RequestBody MessageSendRequest request) {
        return messageService.sendMessage(userId, request);
    }

    @GetMapping("/inbox")
    public List<MessageResponse> getInbox(
            @org.springframework.security.core.annotation.AuthenticationPrincipal
            Long userId) {
        return messageService.getInbox(userId);
    }

    @GetMapping("/conversation/{otherUserId}")
    public List<MessageResponse> getConversation(
            @org.springframework.security.core.annotation.AuthenticationPrincipal
            Long userId,
            @PathVariable long otherUserId) {
        List<MessageResponse> messages =
                messageService.getConversation(userId, otherUserId);
        messageService.markConversationRead(userId, otherUserId);
        return messages;
    }
}