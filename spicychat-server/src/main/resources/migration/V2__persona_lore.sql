-- what a persona made up about herself or her world and wrote down
CREATE TABLE persona_lore
(
    id              bigint      not null primary key,
    creation        timestamp,
    is_deleted      boolean     not null,
    modification    timestamp,
    uuid            varchar(36) not null unique,
    extendedContent blob,
    _fulltext       clob,
    userId          bigint,
    joi_id          bigint      not null REFERENCES jois (id),
    message_id      bigint               REFERENCES chat_messages (id),
    since           timestamp   not null
);
CREATE TABLE persona_lore_SEQ
(
    next_val bigint
);
INSERT INTO persona_lore_SEQ (next_val) VALUES (1);
CREATE INDEX ix_persona_lore_user ON persona_lore (userId, is_deleted);
CREATE INDEX ix_persona_lore_joi ON persona_lore (joi_id, is_deleted, id);
CREATE INDEX ix_persona_lore_message ON persona_lore (message_id);
