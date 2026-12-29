package com.syndeo.backend.service;

import com.syndeo.backend.dto.MessageResponse;
import com.syndeo.backend.dto.MessageSendRequest;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;

@Service
public class MessageService {

    private static final String MESSAGE_SELECT = """
            SELECT m.id,
                   m.sender_user_id,
                   sender_profile.display_name AS sender_name,
                   m.recipient_user_id,
                   recipient_profile.display_name AS recipient_name,
                   m.content,
                   m.created_at,
                   m.read_at
            FROM messages m
            LEFT JOIN profiles sender_profile
                   ON sender_profile.user_id = m.sender_user_id
            LEFT JOIN profiles recipient_profile
                   ON recipient_profile.user_id = m.recipient_user_id
            """;

    private final JdbcTemplate jdbcTemplate;

    public MessageService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional
    public MessageResponse sendMessage(long senderUserId, MessageSendRequest request) {
        if (request == null
                || request.recipientUserId() == null
                || request.recipientUserId() <= 0) {
            throw new IllegalArgumentException("Recipient user ID must be positive.");
        }

        long recipientUserId = request.recipientUserId();

        if (senderUserId == recipientUserId) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "You cannot message yourself.");
        }

        requireActiveUser(senderUserId);
        requireActiveUser(recipientUserId);

        jdbcTemplate.update("""
                INSERT INTO messages
                    (sender_user_id, recipient_user_id, content)
                VALUES (?, ?, ?)
                """,
                senderUserId, recipientUserId, request.content().trim());

        List<MessageResponse> messages = jdbcTemplate.query(
                MESSAGE_SELECT + """
                        WHERE m.sender_user_id = ?
                          AND m.recipient_user_id = ?
                        ORDER BY m.id DESC
                        LIMIT 1
                        """,
                this::mapMessage,
                senderUserId,
                recipientUserId);

        if (messages.isEmpty()) {
            throw new IllegalStateException(
                    "Message was created but could not be retrieved.");
        }

        return messages.get(0);
    }

    public List<MessageResponse> getConversation(long userId, long otherUserId) {
        if (userId <= 0 || otherUserId <= 0) {
            throw new IllegalArgumentException("User ID must be a positive number.");
        }

        return jdbcTemplate.query(
                MESSAGE_SELECT + """
                        WHERE (m.sender_user_id = ? AND m.recipient_user_id = ?)
                           OR (m.sender_user_id = ? AND m.recipient_user_id = ?)
                        ORDER BY m.created_at ASC, m.id ASC
                        """,
                this::mapMessage,
                userId, otherUserId, otherUserId, userId);
    }

    public List<MessageResponse> getInbox(long userId) {
        if (userId <= 0) {
            throw new IllegalArgumentException("User ID must be a positive number.");
        }

        return jdbcTemplate.query(
                MESSAGE_SELECT + """
                        WHERE m.recipient_user_id = ?
                        ORDER BY m.created_at DESC, m.id DESC
                        """,
                this::mapMessage,
                userId);
    }

    @Transactional
    public void markConversationRead(long userId, long otherUserId) {
        jdbcTemplate.update("""
                UPDATE messages
                SET read_at = CURRENT_TIMESTAMP(6)
                WHERE recipient_user_id = ?
                  AND sender_user_id = ?
                  AND read_at IS NULL
                """,
                userId, otherUserId);
    }

    private void requireActiveUser(long userId) {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM users
                WHERE id = ? AND is_active = TRUE
                """,
                Integer.class,
                userId);

        if (count == null || count == 0) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Active user not found.");
        }
    }

    private MessageResponse mapMessage(ResultSet rs, int rowNum) throws SQLException {
        return new MessageResponse(
                rs.getLong("id"),
                rs.getLong("sender_user_id"),
                rs.getString("sender_name"),
                rs.getLong("recipient_user_id"),
                rs.getString("recipient_name"),
                rs.getString("content"),
                toInstant(rs.getTimestamp("created_at")),
                toInstant(rs.getTimestamp("read_at")));
    }

    private Instant toInstant(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant();
    }
}