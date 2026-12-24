-- Document approval and printing: schema (MySQL 8; also loads in H2's MySQL mode for tests).
-- Run against an empty database.

CREATE TABLE department (
    id    BIGINT AUTO_INCREMENT PRIMARY KEY,
    code  VARCHAR(20)  NOT NULL UNIQUE,
    name  VARCHAR(100) NOT NULL
);

CREATE TABLE app_user (
    id             BIGINT AUTO_INCREMENT PRIMARY KEY,
    username       VARCHAR(50)  NOT NULL UNIQUE,
    full_name      VARCHAR(100) NOT NULL,
    role           VARCHAR(20)  NOT NULL,
    department_id  BIGINT       NOT NULL,
    password_hash  VARCHAR(100),
    CONSTRAINT fk_user_department FOREIGN KEY (department_id) REFERENCES department (id),
    CONSTRAINT ck_user_role CHECK (role IN ('EMPLOYEE','MANAGER','FINANCE','DIRECTOR','ADMIN'))
);

-- Which roles must approve, in which order, and from what total amount upward.
CREATE TABLE approval_rule (
    step_order  INT           NOT NULL PRIMARY KEY,
    role        VARCHAR(20)   NOT NULL,
    min_amount  DECIMAL(14,2) NOT NULL
);

CREATE TABLE purchase_request (
    id             BIGINT AUTO_INCREMENT PRIMARY KEY,
    request_no     VARCHAR(20) UNIQUE,
    title          VARCHAR(150)  NOT NULL,
    justification  VARCHAR(2000) NOT NULL,
    requester_id   BIGINT        NOT NULL,
    department_id  BIGINT        NOT NULL,
    status         VARCHAR(20)   NOT NULL,
    total_amount   DECIMAL(14,2) NOT NULL,
    round_no       INT           NOT NULL DEFAULT 0,
    print_count    INT           NOT NULL DEFAULT 0,
    version        INT           NOT NULL DEFAULT 0,
    created_at     DATETIME(3)   NOT NULL,
    updated_at     DATETIME(3)   NOT NULL,
    CONSTRAINT fk_request_requester FOREIGN KEY (requester_id) REFERENCES app_user (id),
    CONSTRAINT fk_request_department FOREIGN KEY (department_id) REFERENCES department (id),
    CONSTRAINT ck_request_status CHECK (status IN ('DRAFT','SUBMITTED','RETURNED','APPROVED','PRINTED'))
);
CREATE INDEX ix_request_status ON purchase_request (status);
CREATE INDEX ix_request_requester ON purchase_request (requester_id);

CREATE TABLE request_item (
    id           BIGINT AUTO_INCREMENT PRIMARY KEY,
    request_id   BIGINT        NOT NULL,
    line_no      INT           NOT NULL,
    description  VARCHAR(500)  NOT NULL,
    quantity     DECIMAL(10,2) NOT NULL,
    unit         VARCHAR(20)   NOT NULL,
    unit_price   DECIMAL(12,2) NOT NULL,
    CONSTRAINT fk_item_request FOREIGN KEY (request_id) REFERENCES purchase_request (id),
    CONSTRAINT uq_item_line UNIQUE (request_id, line_no)
);

-- The approval chain of one submission, copied from approval_rule when the request is submitted.
CREATE TABLE request_step (
    id           BIGINT AUTO_INCREMENT PRIMARY KEY,
    request_id   BIGINT      NOT NULL,
    round_no     INT         NOT NULL,
    step_order   INT         NOT NULL,
    role         VARCHAR(20) NOT NULL,
    status       VARCHAR(20) NOT NULL,
    decided_by   BIGINT,
    decided_at   DATETIME(3),
    remarks      VARCHAR(500),
    CONSTRAINT fk_step_request FOREIGN KEY (request_id) REFERENCES purchase_request (id),
    CONSTRAINT fk_step_user FOREIGN KEY (decided_by) REFERENCES app_user (id),
    CONSTRAINT uq_step UNIQUE (request_id, round_no, step_order),
    CONSTRAINT ck_step_status CHECK (status IN ('PENDING','APPROVED','RETURNED','CANCELLED'))
);

-- One row per official copy issued. Copy 1 is the original; higher numbers are reprints.
CREATE TABLE print_job (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    request_id    BIGINT       NOT NULL,
    copy_no       INT          NOT NULL,
    printed_by    BIGINT       NOT NULL,
    printed_at    DATETIME(3)  NOT NULL,
    method        VARCHAR(10)  NOT NULL,
    printer_name  VARCHAR(200),
    reason        VARCHAR(300),
    CONSTRAINT fk_print_request FOREIGN KEY (request_id) REFERENCES purchase_request (id),
    CONSTRAINT fk_print_user FOREIGN KEY (printed_by) REFERENCES app_user (id),
    CONSTRAINT uq_print_copy UNIQUE (request_id, copy_no),
    CONSTRAINT ck_print_method CHECK (method IN ('QZ','DOWNLOAD'))
);

-- Append only. scripts/setup.sh grants the application user SELECT and INSERT here, nothing else.
CREATE TABLE audit_event (
    id           BIGINT AUTO_INCREMENT PRIMARY KEY,
    request_id   BIGINT      NOT NULL,
    actor_id     BIGINT      NOT NULL,
    action       VARCHAR(20) NOT NULL,
    from_status  VARCHAR(20),
    to_status    VARCHAR(20) NOT NULL,
    detail       VARCHAR(600),
    occurred_at  DATETIME(3) NOT NULL,
    CONSTRAINT fk_audit_request FOREIGN KEY (request_id) REFERENCES purchase_request (id),
    CONSTRAINT fk_audit_actor FOREIGN KEY (actor_id) REFERENCES app_user (id)
);
CREATE INDEX ix_audit_request ON audit_event (request_id);
