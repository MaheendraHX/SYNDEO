package com.syndeo.backend.service;

import com.syndeo.backend.dto.InvitationCreateRequest;
import com.syndeo.backend.dto.InvitationResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

class InvitationServiceTest {

    private JdbcTemplate jdbcTemplate;
    private InvitationService invitationService;

    @BeforeEach
    void setUp() {
        jdbcTemplate = mock(JdbcTemplate.class);
        invitationService = new InvitationService(jdbcTemplate);
    }

    @Test
    void invalidSenderIdIsRejectedWithoutDatabaseAccess() {
        assertThrows(
                IllegalArgumentException.class,
                () -> invitationService.createInvitation(
                        0,
                        new InvitationCreateRequest(2L, 5L, null)));

        verifyNoInteractions(jdbcTemplate);
    }

    @Test
    void missingRequestIsRejectedWithoutDatabaseAccess() {
        assertThrows(
                IllegalArgumentException.class,
                () -> invitationService.createInvitation(1, null));

        verifyNoInteractions(jdbcTemplate);
    }

    @Test
    void missingRecipientIsRejectedWithoutDatabaseAccess() {
        assertThrows(
                IllegalArgumentException.class,
                () -> invitationService.createInvitation(
                        1,
                        new InvitationCreateRequest(null, 5L, null)));

        verifyNoInteractions(jdbcTemplate);
    }

    @Test
    void invitationWithoutTargetIsRejectedWithoutDatabaseAccess() {
        assertThrows(
                IllegalArgumentException.class,
                () -> invitationService.createInvitation(
                        1,
                        new InvitationCreateRequest(2L, null, null)));

        verifyNoInteractions(jdbcTemplate);
    }

    @Test
    void invitationWithBothTargetsIsRejectedWithoutDatabaseAccess() {
        assertThrows(
                IllegalArgumentException.class,
                () -> invitationService.createInvitation(
                        1,
                        new InvitationCreateRequest(2L, 5L, 8L)));

        verifyNoInteractions(jdbcTemplate);
    }

    @Test
    void nonPositiveCircleIdIsRejectedWithoutDatabaseAccess() {
        assertThrows(
                IllegalArgumentException.class,
                () -> invitationService.createInvitation(
                        1,
                        new InvitationCreateRequest(2L, 0L, null)));

        verifyNoInteractions(jdbcTemplate);
    }

    @Test
    void nonPositiveProjectIdIsRejectedWithoutDatabaseAccess() {
        assertThrows(
                IllegalArgumentException.class,
                () -> invitationService.createInvitation(
                        1,
                        new InvitationCreateRequest(2L, null, -1L)));

        verifyNoInteractions(jdbcTemplate);
    }

    @Test
    void selfInvitationIsRejectedWithoutDatabaseAccess() {
        ResponseStatusException thrown = assertThrows(
                ResponseStatusException.class,
                () -> invitationService.createInvitation(
                        7,
                        new InvitationCreateRequest(7L, 5L, null)));

        assertEquals(HttpStatus.CONFLICT, thrown.getStatusCode());
        verifyNoInteractions(jdbcTemplate);
    }

    @Test
    void invalidIncomingListUserIdIsRejectedWithoutDatabaseAccess() {
        assertThrows(
                IllegalArgumentException.class,
                () -> invitationService.getIncomingInvitations(0));

        verifyNoInteractions(jdbcTemplate);
    }

    @Test
    void invalidOutgoingListUserIdIsRejectedWithoutDatabaseAccess() {
        assertThrows(
                IllegalArgumentException.class,
                () -> invitationService.getOutgoingInvitations(-1));

        verifyNoInteractions(jdbcTemplate);
    }

    @Test
    void incomingInvitationsAreScopedToTheRequestedRecipient() {
        doReturn(List.of())
                .when(jdbcTemplate)
                .query(anyString(), any(RowMapper.class), eq(2L));

        assertEquals(List.of(), invitationService.getIncomingInvitations(2));

        verify(jdbcTemplate).query(
                argThat(sql -> sql.contains("WHERE i.recipient_user_id = ?")),
                any(RowMapper.class),
                eq(2L));
    }

    @Test
    void outgoingInvitationsAreScopedToTheRequestedSender() {
        doReturn(List.of())
                .when(jdbcTemplate)
                .query(anyString(), any(RowMapper.class), eq(2L));

        assertEquals(List.of(), invitationService.getOutgoingInvitations(2));

        verify(jdbcTemplate).query(
                argThat(sql -> sql.contains("WHERE i.sender_user_id = ?")),
                any(RowMapper.class),
                eq(2L));
    }

    @Test
    void onlyIntendedRecipientCanAcceptInvitation() {
        InvitationResponse invitation = invitation(1, 2, "PENDING");
        doReturn(List.of(invitation))
                .when(jdbcTemplate)
                .query(anyString(), any(RowMapper.class), eq(42L));

        ResponseStatusException thrown = assertThrows(
                ResponseStatusException.class,
                () -> invitationService.acceptInvitation(3, 42));

        assertEquals(HttpStatus.FORBIDDEN, thrown.getStatusCode());
        verify(jdbcTemplate).query(
                anyString(), any(RowMapper.class), eq(42L));
    }

    @Test
    void onlyIntendedRecipientCanDeclineInvitation() {
        InvitationResponse invitation = invitation(1, 2, "PENDING");
        doReturn(List.of(invitation))
                .when(jdbcTemplate)
                .query(anyString(), any(RowMapper.class), eq(42L));

        ResponseStatusException thrown = assertThrows(
                ResponseStatusException.class,
                () -> invitationService.declineInvitation(3, 42));

        assertEquals(HttpStatus.FORBIDDEN, thrown.getStatusCode());
        verify(jdbcTemplate).query(
                anyString(), any(RowMapper.class), eq(42L));
    }

    private InvitationResponse invitation(
            long senderUserId,
            long recipientUserId,
            String status) {
        return new InvitationResponse(
                42,
                senderUserId,
                "Sender",
                recipientUserId,
                "Recipient",
                5L,
                "Circle",
                null,
                null,
                status,
                Instant.parse("2026-01-01T00:00:00Z"),
                null);
    }
}