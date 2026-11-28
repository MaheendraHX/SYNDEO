package com.syndeo.backend.service;

import com.syndeo.backend.dto.InvitationCreateRequest;
import com.syndeo.backend.dto.InvitationResponse;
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
public class InvitationService {

    private static final String INVITATION_SELECT = """
            SELECT i.id,
                   i.sender_user_id,
                   sender_profile.display_name AS sender_name,
                   i.recipient_user_id,
                   recipient_profile.display_name AS recipient_name,
                   i.circle_id,
                   c.name AS circle_name,
                   i.project_id,
                   p.name AS project_name,
                   i.invitation_status,
                   i.created_at,
                   i.responded_at
            FROM invitations i
            LEFT JOIN profiles sender_profile
                   ON sender_profile.user_id = i.sender_user_id
            LEFT JOIN profiles recipient_profile
                   ON recipient_profile.user_id = i.recipient_user_id
            LEFT JOIN circles c ON c.id = i.circle_id
            LEFT JOIN projects p ON p.id = i.project_id
            """;

    private final JdbcTemplate jdbcTemplate;

    public InvitationService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional
    public InvitationResponse createInvitation(
            long senderUserId,
            InvitationCreateRequest request) {

        requirePositiveId(senderUserId, "Sender ID");

        if (request == null
                || request.recipientUserId() == null
                || request.recipientUserId() <= 0) {
            throw new IllegalArgumentException(
                    "Recipient user ID must be positive.");
        }

        long recipientUserId = request.recipientUserId();
        Long circleId = request.circleId();
        Long projectId = request.projectId();

        if ((circleId == null) == (projectId == null)) {
            throw new IllegalArgumentException(
                    "Provide exactly one of circleId or projectId.");
        }

        if (circleId != null) {
            requirePositiveId(circleId, "Circle ID");
        }

        if (projectId != null) {
            requirePositiveId(projectId, "Project ID");
        }

        if (senderUserId == recipientUserId) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "You cannot invite yourself.");
        }

        requireActiveUser(recipientUserId);

        if (circleId != null) {
            lockCircle(circleId);

            if (!isActiveCircleMember(senderUserId, circleId)) {
                throw new ResponseStatusException(
                        HttpStatus.FORBIDDEN,
                        "Active circle membership is required to invite someone.");
            }

            if (isActiveCircleMember(recipientUserId, circleId)) {
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "The recipient is already an active circle member.");
            }
        } else {
            ProjectTarget project = lockProject(projectId);

            if (!isProjectMember(senderUserId, projectId)) {
                throw new ResponseStatusException(
                        HttpStatus.FORBIDDEN,
                        "Project membership is required to invite someone.");
            }

            if (isProjectMember(recipientUserId, projectId)) {
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "The recipient is already a project member.");
            }

            if (project.circleId() != null
                    && !isActiveCircleMember(
                            recipientUserId, project.circleId())) {
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "The recipient must be an active member of the linked circle first.");
            }
        }

        if (hasPendingInvitation(
                recipientUserId, circleId, projectId)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "A pending invitation already exists for this recipient and target.");
        }

        jdbcTemplate.update("""
                INSERT INTO invitations
                    (sender_user_id, recipient_user_id, circle_id, project_id)
                VALUES (?, ?, ?, ?)
                """,
                senderUserId, recipientUserId, circleId, projectId);

        return findLatestCreatedInvitation(
                senderUserId, recipientUserId, circleId, projectId);
    }

    public List<InvitationResponse> getIncomingInvitations(long userId) {
        requirePositiveId(userId, "User ID");

        return jdbcTemplate.query(
                INVITATION_SELECT + """
                        WHERE i.recipient_user_id = ?
                        ORDER BY i.created_at DESC, i.id DESC
                        """,
                this::mapInvitation,
                userId);
    }

    public List<InvitationResponse> getOutgoingInvitations(long userId) {
        requirePositiveId(userId, "User ID");

        return jdbcTemplate.query(
                INVITATION_SELECT + """
                        WHERE i.sender_user_id = ?
                        ORDER BY i.created_at DESC, i.id DESC
                        """,
                this::mapInvitation,
                userId);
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
                    "Active recipient user not found.");
        }
    }

    private void lockCircle(long circleId) {
        List<Long> ids = jdbcTemplate.query("""
                SELECT id
                FROM circles
                WHERE id = ?
                FOR UPDATE
                """,
                (rs, rowNum) -> rs.getLong("id"),
                circleId);

        if (ids.isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Circle not found.");
        }
    }

    private ProjectTarget lockProject(long projectId) {
        List<ProjectTarget> projects = jdbcTemplate.query("""
                SELECT name, circle_id
                FROM projects
                WHERE id = ?
                FOR UPDATE
                """,
                (rs, rowNum) -> new ProjectTarget(
                        rs.getString("name"),
                        nullableLong(rs, "circle_id")),
                projectId);

        if (projects.isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Project not found.");
        }

        return projects.get(0);
    }

    private boolean isActiveCircleMember(long userId, long circleId) {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM circle_memberships
                WHERE user_id = ?
                  AND circle_id = ?
                  AND membership_status = 'ACTIVE'
                """,
                Integer.class,
                userId,
                circleId);

        return count != null && count > 0;
    }

    private boolean isProjectMember(long userId, long projectId) {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM project_memberships
                WHERE user_id = ? AND project_id = ?
                """,
                Integer.class,
                userId,
                projectId);

        return count != null && count > 0;
    }

    private boolean hasPendingInvitation(
            long recipientUserId,
            Long circleId,
            Long projectId) {

        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM invitations
                WHERE recipient_user_id = ?
                  AND invitation_status = 'PENDING'
                  AND circle_id <=> ?
                  AND project_id <=> ?
                """,
                Integer.class,
                recipientUserId,
                circleId,
                projectId);

        return count != null && count > 0;
    }

    private InvitationResponse findLatestCreatedInvitation(
            long senderUserId,
            long recipientUserId,
            Long circleId,
            Long projectId) {

        List<InvitationResponse> invitations = jdbcTemplate.query(
                INVITATION_SELECT + """
                        WHERE i.sender_user_id = ?
                          AND i.recipient_user_id = ?
                          AND i.circle_id <=> ?
                          AND i.project_id <=> ?
                          AND i.invitation_status = 'PENDING'
                        ORDER BY i.id DESC
                        LIMIT 1
                        """,
                this::mapInvitation,
                senderUserId,
                recipientUserId,
                circleId,
                projectId);

        if (invitations.isEmpty()) {
            throw new IllegalStateException(
                    "Invitation was created but could not be retrieved.");
        }

        return invitations.get(0);
    }

    @Transactional
    public InvitationResponse acceptInvitation(
            long userId,
            long invitationId) {

        requirePositiveId(userId, "User ID");
        requirePositiveId(invitationId, "Invitation ID");

        List<InvitationResponse> results = jdbcTemplate.query(
                INVITATION_SELECT + """
                        WHERE i.id = ?
                        FOR UPDATE
                        """,
                this::mapInvitation,
                invitationId);

        if (results.isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Invitation not found.");
        }

        InvitationResponse invitation = results.get(0);

        if (invitation.recipientUserId() != userId) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Only the intended recipient can accept this invitation.");
        }

        if (!"PENDING".equals(invitation.status())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "This invitation has already been responded to.");
        }

        if (invitation.circleId() != null) {
            lockCircle(invitation.circleId());

            jdbcTemplate.update("""
                    INSERT INTO circle_memberships
                        (circle_id, user_id, membership_role, membership_status)
                    VALUES (?, ?, 'MEMBER', 'ACTIVE')
                    ON DUPLICATE KEY UPDATE
                        membership_status = 'ACTIVE',
                        membership_role =
                            IF(membership_role = 'OWNER', 'OWNER', 'MEMBER')
                    """,
                    invitation.circleId(),
                    userId);

        } else if (invitation.projectId() != null) {
            ProjectTarget project = lockProject(invitation.projectId());

            if (project.circleId() != null
                    && !isActiveCircleMember(
                            userId, project.circleId())) {
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "You must be an active member of the linked circle before joining this project.");
            }

            if (isProjectMember(userId, invitation.projectId())) {
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "You are already a member of this project.");
            }

            jdbcTemplate.update("""
                    INSERT INTO project_memberships
                        (project_id, user_id, membership_role)
                    VALUES (?, ?, 'MEMBER')
                    """,
                    invitation.projectId(),
                    userId);

        } else {
            throw new IllegalStateException(
                    "Invitation does not have a valid target.");
        }

        int updated = jdbcTemplate.update("""
                UPDATE invitations
                SET invitation_status = 'ACCEPTED',
                    responded_at = CURRENT_TIMESTAMP(6)
                WHERE id = ?
                  AND recipient_user_id = ?
                  AND invitation_status = 'PENDING'
                """,
                invitationId,
                userId);

        if (updated != 1) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "The invitation could not be accepted.");
        }

        return getInvitationById(invitationId);
    }

    @Transactional
    public InvitationResponse declineInvitation(
            long userId,
            long invitationId) {

        requirePositiveId(userId, "User ID");
        requirePositiveId(invitationId, "Invitation ID");

        List<InvitationResponse> results = jdbcTemplate.query(
                INVITATION_SELECT + """
                        WHERE i.id = ?
                        FOR UPDATE
                        """,
                this::mapInvitation,
                invitationId);

        if (results.isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Invitation not found.");
        }

        InvitationResponse invitation = results.get(0);

        if (invitation.recipientUserId() != userId) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Only the intended recipient can decline this invitation.");
        }

        if (!"PENDING".equals(invitation.status())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "This invitation has already been responded to.");
        }

        int updated = jdbcTemplate.update("""
                UPDATE invitations
                SET invitation_status = 'DECLINED',
                    responded_at = CURRENT_TIMESTAMP(6)
                WHERE id = ?
                  AND recipient_user_id = ?
                  AND invitation_status = 'PENDING'
                """,
                invitationId,
                userId);

        if (updated != 1) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "The invitation could not be declined.");
        }

        return getInvitationById(invitationId);
    }

    private InvitationResponse getInvitationById(long invitationId) {
        List<InvitationResponse> results = jdbcTemplate.query(
                INVITATION_SELECT + " WHERE i.id = ?",
                this::mapInvitation,
                invitationId);

        if (results.isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Invitation not found.");
        }

        return results.get(0);
    }

    private InvitationResponse mapInvitation(
            ResultSet rs,
            int rowNum) throws SQLException {

        return new InvitationResponse(
                rs.getLong("id"),
                rs.getLong("sender_user_id"),
                rs.getString("sender_name"),
                rs.getLong("recipient_user_id"),
                rs.getString("recipient_name"),
                nullableLong(rs, "circle_id"),
                rs.getString("circle_name"),
                nullableLong(rs, "project_id"),
                rs.getString("project_name"),
                rs.getString("invitation_status"),
                toInstant(rs.getTimestamp("created_at")),
                toInstant(rs.getTimestamp("responded_at")));
    }

    private Long nullableLong(
            ResultSet rs,
            String column) throws SQLException {

        long value = rs.getLong(column);
        return rs.wasNull() ? null : value;
    }

    private Instant toInstant(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant();
    }

    private void requirePositiveId(long id, String label) {
        if (id <= 0) {
            throw new IllegalArgumentException(
                    label + " must be a positive number.");
        }
    }

    private record ProjectTarget(String name, Long circleId) {
    }
}