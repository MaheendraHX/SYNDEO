CREATE TABLE messages (
    id BIGINT NOT NULL AUTO_INCREMENT,
    sender_user_id BIGINT NOT NULL,
    recipient_user_id BIGINT NOT NULL,
    content TEXT NOT NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    read_at TIMESTAMP(6) NULL,
    PRIMARY KEY (id),
    KEY ix_messages_recipient_created (recipient_user_id, created_at),
    KEY ix_messages_sender_created (sender_user_id, created_at),
    CONSTRAINT fk_messages_sender
        FOREIGN KEY (sender_user_id) REFERENCES users (id)
        ON DELETE CASCADE ON UPDATE CASCADE,
    CONSTRAINT fk_messages_recipient
        FOREIGN KEY (recipient_user_id) REFERENCES users (id)
        ON DELETE CASCADE ON UPDATE CASCADE
) ENGINE=InnoDB;