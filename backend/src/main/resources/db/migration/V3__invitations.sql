
CREATE TABLE invitations (
    id BIGINT NOT NULL AUTO_INCREMENT,
    sender_user_id BIGINT NOT NULL,
    recipient_user_id BIGINT NOT NULL,
    circle_id BIGINT NULL,
    project_id BIGINT NULL,
    invitation_status VARCHAR(24) NOT NULL DEFAULT 'PENDING',
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    responded_at TIMESTAMP(6) NULL,

    PRIMARY KEY (id),

    KEY ix_invitations_recipient_status_created
        (recipient_user_id, invitation_status, created_at),

    KEY ix_invitations_sender_created
        (sender_user_id, created_at),

    KEY ix_invitations_circle_recipient_status
        (circle_id, recipient_user_id, invitation_status),

    KEY ix_invitations_project_recipient_status
        (project_id, recipient_user_id, invitation_status),

    CONSTRAINT chk_invitations_one_target
        CHECK (
            (circle_id IS NOT NULL AND project_id IS NULL)
            OR
            (circle_id IS NULL AND project_id IS NOT NULL)
        ),

    CONSTRAINT chk_invitations_status
        CHECK (
            invitation_status IN (
                'PENDING',
                'ACCEPTED',
                'DECLINED'
            )
        ),

    CONSTRAINT chk_invitations_different_users
        CHECK (sender_user_id <> recipient_user_id),

    CONSTRAINT fk_invitations_sender
        FOREIGN KEY (sender_user_id)
        REFERENCES users (id)
        ON DELETE CASCADE ON UPDATE RESTRICT,

    CONSTRAINT fk_invitations_recipient
        FOREIGN KEY (recipient_user_id)
        REFERENCES users (id)
        ON DELETE CASCADE ON UPDATE RESTRICT,

    CONSTRAINT fk_invitations_circle
        FOREIGN KEY (circle_id)
        REFERENCES circles (id)
        ON DELETE CASCADE ON UPDATE RESTRICT,

    CONSTRAINT fk_invitations_project
        FOREIGN KEY (project_id)
        REFERENCES projects (id)
        ON DELETE CASCADE ON UPDATE RESTRICT
) ENGINE=InnoDB;
