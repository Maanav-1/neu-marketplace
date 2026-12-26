-- The tables as Hibernate created them before migrations were introduced. A database that already
-- has them is marked as being at version 1 (see spring.flyway in application-prod.yml), so this
-- file only runs on an empty one. The constraint names are the ones Hibernate generated.

CREATE TABLE users (
    id                         BIGINT       NOT NULL AUTO_INCREMENT,
    email                      VARCHAR(255) NOT NULL,
    password_hash              VARCHAR(255) NOT NULL,
    name                       VARCHAR(255) NOT NULL,
    phone                      VARCHAR(255),
    profile_pic_url            VARCHAR(255),
    role                       ENUM ('ADMIN', 'USER') NOT NULL,
    email_verified             BIT(1)       NOT NULL,
    blocked                    BIT(1)       NOT NULL,
    block_reason               VARCHAR(255),
    blocked_at                 DATETIME(6),
    verification_code          VARCHAR(255),
    verification_code_expiry   DATETIME(6),
    password_reset_code        VARCHAR(255),
    password_reset_code_expiry DATETIME(6),
    created_at                 DATETIME(6)  NOT NULL,
    updated_at                 DATETIME(6),
    PRIMARY KEY (id),
    UNIQUE KEY UK6dotkott2kjsp8vw4d0m25fb7 (email)
);

-- CONDITION is a reserved word in MySQL, so it is always quoted
CREATE TABLE listings (
    id          BIGINT         NOT NULL AUTO_INCREMENT,
    user_id     BIGINT         NOT NULL,
    title       VARCHAR(255)   NOT NULL,
    description VARCHAR(2000),
    price       DECIMAL(10, 2) NOT NULL,
    category    ENUM ('BIKES', 'CLOTHING', 'ELECTRONICS', 'FREE_STUFF', 'FURNITURE', 'KITCHEN', 'OTHER', 'TEXTBOOKS') NOT NULL,
    `condition` ENUM ('FAIR', 'GOOD', 'LIKE_NEW', 'NEW', 'POOR') NOT NULL,
    status      ENUM ('ACTIVE', 'DELETED', 'EXPIRED', 'SOLD') NOT NULL,
    slug        VARCHAR(255)   NOT NULL,
    created_at  DATETIME(6)    NOT NULL,
    updated_at  DATETIME(6),
    expires_at  DATETIME(6),
    PRIMARY KEY (id),
    UNIQUE KEY UKo6qq9dc9im5ejmlruev70k4ex (slug),
    CONSTRAINT FKb5kgkbggc40jyxeq28onih2x1 FOREIGN KEY (user_id) REFERENCES users (id)
);

CREATE TABLE listing_images (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    listing_id    BIGINT       NOT NULL,
    image_url     VARCHAR(255) NOT NULL,
    display_order INT          NOT NULL,
    created_at    DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT FKq8bkplrutxrfur5u7pppml04y FOREIGN KEY (listing_id) REFERENCES listings (id)
);

CREATE TABLE conversations (
    id         BIGINT      NOT NULL AUTO_INCREMENT,
    listing_id BIGINT      NOT NULL,
    buyer_id   BIGINT      NOT NULL,
    seller_id  BIGINT      NOT NULL,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6),
    PRIMARY KEY (id),
    UNIQUE KEY UK5qycpgo049rvswtcniqnodrwa (listing_id, buyer_id),
    CONSTRAINT FKnivv153gfiyajtd8us8wrj8fg FOREIGN KEY (listing_id) REFERENCES listings (id),
    CONSTRAINT FK11fycx5lvegp8mwplgsl8401h FOREIGN KEY (buyer_id) REFERENCES users (id),
    CONSTRAINT FKgcmb2bq98wunnce1y9pyj9sp6 FOREIGN KEY (seller_id) REFERENCES users (id)
);

CREATE TABLE messages (
    id              BIGINT        NOT NULL AUTO_INCREMENT,
    conversation_id BIGINT        NOT NULL,
    sender_id       BIGINT        NOT NULL,
    content         VARCHAR(2000) NOT NULL,
    is_read         BIT(1)        NOT NULL,
    created_at      DATETIME(6)   NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT FKt492th6wsovh1nush5yl5jj8e FOREIGN KEY (conversation_id) REFERENCES conversations (id),
    CONSTRAINT FK4ui4nnwntodh6wjvck53dbk9m FOREIGN KEY (sender_id) REFERENCES users (id)
);

CREATE TABLE saved_items (
    id         BIGINT      NOT NULL AUTO_INCREMENT,
    user_id    BIGINT      NOT NULL,
    listing_id BIGINT      NOT NULL,
    created_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY UKtq6qao4v9ahcn6nhc0sfcqi9u (user_id, listing_id),
    CONSTRAINT FKfckoeh5tbj64qvkvv5ijc3hwi FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT FKm1rxua1cw280h4sefu0v4htbc FOREIGN KEY (listing_id) REFERENCES listings (id)
);

CREATE TABLE reports (
    id             BIGINT      NOT NULL AUTO_INCREMENT,
    reporter_id    BIGINT      NOT NULL,
    report_type    ENUM ('LISTING', 'MESSAGE', 'USER') NOT NULL,
    target_id      BIGINT      NOT NULL,
    reason         ENUM ('FAKE_LISTING', 'HARASSMENT', 'INAPPROPRIATE', 'OTHER', 'PROHIBITED_ITEM', 'SCAM', 'SPAM', 'WRONG_CATEGORY') NOT NULL,
    description    VARCHAR(1000),
    status         ENUM ('ACTION_TAKEN', 'DISMISSED', 'PENDING', 'REVIEWED') NOT NULL,
    reviewed_by_id BIGINT,
    reviewed_at    DATETIME(6),
    admin_notes    VARCHAR(1000),
    created_at     DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT FKd3qiw2om5d2oh5xb7fbdcq225 FOREIGN KEY (reporter_id) REFERENCES users (id),
    CONSTRAINT FKn1iu2ses25aoxypgjeym3owpl FOREIGN KEY (reviewed_by_id) REFERENCES users (id)
);
