-- GameLive H2 demo schema (auto generated, MySQL compatible mode)
-- =====================================================================
-- GameLive 游戏直播网站数据库初始化脚本
-- DB: MySQL 8.0    Charset: utf8mb4
-- 用法: mysql -u root -p < gamelive.sql
-- =====================================================================

-- ---------------------------------------------------------------------
-- 用户表
-- ---------------------------------------------------------------------
DROP TABLE IF EXISTS user;
CREATE TABLE user (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    username      VARCHAR(20)  NOT NULL,
    password      VARCHAR(255) NOT NULL,
    nickname      VARCHAR(30)  DEFAULT NULL,
    avatar        VARCHAR(255) DEFAULT NULL,
    signature     VARCHAR(255) DEFAULT NULL,
    role          VARCHAR(10)  NOT NULL DEFAULT 'USER',
    status        VARCHAR(10)  NOT NULL DEFAULT 'NORMAL',
    fans_count    INT          NOT NULL DEFAULT 0,
    follow_count  INT          NOT NULL DEFAULT 0,
    create_time   DATETIME     DEFAULT NULL,
    update_time   DATETIME     DEFAULT NULL,
    deleted       TINYINT      NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
);

-- ---------------------------------------------------------------------
-- 游戏分类表
-- ---------------------------------------------------------------------
DROP TABLE IF EXISTS category;
CREATE TABLE category (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    name        VARCHAR(30)  NOT NULL,
    icon        VARCHAR(255) DEFAULT NULL,
    sort        INT          NOT NULL DEFAULT 0,
    status      VARCHAR(10)  NOT NULL DEFAULT 'ENABLE',
    create_time DATETIME     DEFAULT NULL,
    update_time DATETIME     DEFAULT NULL,
    deleted     TINYINT      NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
);

-- ---------------------------------------------------------------------
-- 直播间表
-- ---------------------------------------------------------------------
DROP TABLE IF EXISTS live_room;
CREATE TABLE live_room (
    id           BIGINT       NOT NULL AUTO_INCREMENT,
    anchor_id    BIGINT       NOT NULL,
    title        VARCHAR(60)  NOT NULL,
    category_id  BIGINT       DEFAULT NULL,
    cover        VARCHAR(255) DEFAULT NULL,
    stream_key   VARCHAR(64)  NOT NULL,
    status       VARCHAR(10)  NOT NULL DEFAULT 'NOT_LIVING',
    notice       VARCHAR(255) DEFAULT NULL,
    viewer_count INT          NOT NULL DEFAULT 0,
    like_count   INT          NOT NULL DEFAULT 0,
    replay_url   VARCHAR(255) DEFAULT NULL,
    audit_status VARCHAR(10)  NOT NULL DEFAULT 'PENDING',
    create_time  DATETIME     DEFAULT NULL,
    update_time  DATETIME     DEFAULT NULL,
    deleted      TINYINT      NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
);

-- ---------------------------------------------------------------------
-- 关注关系表
-- ---------------------------------------------------------------------
DROP TABLE IF EXISTS follow;
CREATE TABLE follow (
    id         BIGINT   NOT NULL AUTO_INCREMENT,
    user_id    BIGINT   NOT NULL,
    anchor_id  BIGINT   NOT NULL,
    create_time DATETIME DEFAULT NULL,
    PRIMARY KEY (id)
);

-- ---------------------------------------------------------------------
-- 弹幕表
-- ---------------------------------------------------------------------
DROP TABLE IF EXISTS danmu;
CREATE TABLE danmu (
    id         BIGINT      NOT NULL AUTO_INCREMENT,
    room_id    BIGINT      NOT NULL,
    user_id    BIGINT      NOT NULL,
    content    VARCHAR(200) NOT NULL,
    create_time DATETIME   DEFAULT NULL,
    PRIMARY KEY (id)
);

-- ---------------------------------------------------------------------
-- 礼物字典表
-- ---------------------------------------------------------------------
DROP TABLE IF EXISTS gift;
CREATE TABLE gift (
    id    BIGINT       NOT NULL AUTO_INCREMENT,
    name  VARCHAR(30)  NOT NULL,
    icon  VARCHAR(255) DEFAULT NULL,
    price DECIMAL(10,2) NOT NULL DEFAULT 0.00,
    sort  INT          NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
);

-- ---------------------------------------------------------------------
-- 礼物打赏记录表
-- ---------------------------------------------------------------------
DROP TABLE IF EXISTS gift_record;
CREATE TABLE gift_record (
    id          BIGINT   NOT NULL AUTO_INCREMENT,
    room_id     BIGINT   NOT NULL,
    from_user_id BIGINT  NOT NULL,
    anchor_id   BIGINT   NOT NULL,
    gift_id     BIGINT   NOT NULL,
    gift_count  INT      NOT NULL DEFAULT 1,
    create_time DATETIME DEFAULT NULL,
    PRIMARY KEY (id)
);

-- ---------------------------------------------------------------------
-- 禁言 / 封禁记录表
-- ---------------------------------------------------------------------
DROP TABLE IF EXISTS ban_record;
CREATE TABLE ban_record (
    id           BIGINT      NOT NULL AUTO_INCREMENT,
    room_id      BIGINT      DEFAULT NULL,
    operator_id  BIGINT      NOT NULL,
    target_user_id BIGINT    NOT NULL,
    type         VARCHAR(10) NOT NULL,
    reason       VARCHAR(255) DEFAULT NULL,
    expire_time  DATETIME    DEFAULT NULL,
    create_time  DATETIME    DEFAULT NULL,
    PRIMARY KEY (id)
);

-- =====================================================================
-- 初始化演示数据（骨架阶段密码为明文，正式环境务必改为加密存储）
-- =====================================================================
INSERT INTO user (username, password, nickname, role, status, create_time, update_time)
VALUES
    ('admin',  '123456', '平台管理员', 'ADMIN',  'NORMAL', NOW(), NOW()),
    ('anchor1','123456', '技术流主播', 'ANCHOR', 'NORMAL', NOW(), NOW()),
    ('viewer1','123456', '普通观众',   'USER',   'NORMAL', NOW(), NOW());

-- 演示账号密码升级为 BCrypt 摘要（明文仍为 123456），以兼容真实登录校验
UPDATE user
SET password = '$2b$10$W1aYm4yDm3MVSGha7CfEG.xALvu97tmya2iMq2cCxrSBqAhw6kh2i'
WHERE username IN ('admin', 'anchor1', 'viewer1');

INSERT INTO category (name, icon, sort, status, create_time, update_time)
VALUES
    ('英雄联盟', NULL, 1, 'ENABLE', NOW(), NOW()),
    ('原神',     NULL, 2, 'ENABLE', NOW(), NOW()),
    ('CS2',      NULL, 3, 'ENABLE', NOW(), NOW()),
    ('王者荣耀', NULL, 4, 'ENABLE', NOW(), NOW());

INSERT INTO gift (name, icon, price, sort)
VALUES
    ('小心心', NULL, 0.10, 1),
    ('啤酒',   NULL, 1.00, 2),
    ('火箭',   NULL, 99.00, 3),
    ('嘉年华', NULL, 520.00, 4);

-- =====================================================================
-- 互动扩展表（可重复执行：CREATE TABLE IF NOT EXISTS）
-- 说明：以上原有种子数据保持不动；新表不预置种子数据，避免产生脏演示记录。
-- =====================================================================

-- ---------------------------------------------------------------------
-- 直播间点赞记录（每个用户对每个直播间仅一条）
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS room_like (
    id          BIGINT    NOT NULL AUTO_INCREMENT,
    room_id     BIGINT    NOT NULL,
    user_id     BIGINT    NOT NULL,
    create_time DATETIME  DEFAULT NULL,
    PRIMARY KEY (id)
);

-- ---------------------------------------------------------------------
-- 观看历史（同一用户与直播间只保留最新一条）
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS watch_history (
    id          BIGINT   NOT NULL AUTO_INCREMENT,
    user_id     BIGINT   NOT NULL,
    room_id     BIGINT   NOT NULL,
    create_time DATETIME DEFAULT NULL,
    PRIMARY KEY (id)
);

-- ---------------------------------------------------------------------
-- 举报记录
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS report (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    user_id     BIGINT       NOT NULL,
    target_type VARCHAR(10)  NOT NULL,
    target_id   BIGINT       NOT NULL,
    reason      VARCHAR(255) NOT NULL,
    status      VARCHAR(10)  NOT NULL DEFAULT 'PENDING',
    create_time DATETIME     DEFAULT NULL,
    PRIMARY KEY (id)
);

-- ---------------------------------------------------------------------
-- 站内通知
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS notification (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    user_id     BIGINT       NOT NULL,
    title       VARCHAR(100) NOT NULL,
    content     VARCHAR(500) DEFAULT NULL,
    is_read     TINYINT      NOT NULL DEFAULT 0,
    create_time DATETIME     DEFAULT NULL,
    PRIMARY KEY (id)
);


-- ---------------------------------------------------------------------
-- AI 兴趣标签与视频收藏夹
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS favorite_tag (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    tag_name    VARCHAR(50)  NOT NULL,
    category    VARCHAR(30)  DEFAULT NULL,
    keywords    VARCHAR(255) DEFAULT NULL,
    create_time DATETIME     DEFAULT NULL,
    PRIMARY KEY (id)
);

CREATE TABLE IF NOT EXISTS favorite_video (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    bvid        VARCHAR(30)  NOT NULL,
    title       VARCHAR(255) NOT NULL,
    author      VARCHAR(100) DEFAULT NULL,
    pic         VARCHAR(500) DEFAULT NULL,
    play_count  VARCHAR(50)  DEFAULT NULL,
    duration    VARCHAR(30)  DEFAULT NULL,
    tags        VARCHAR(255) DEFAULT NULL,
    keyword     VARCHAR(255) DEFAULT NULL,
    video_url   VARCHAR(500) DEFAULT NULL,
    source      VARCHAR(30)  DEFAULT 'BILIBILI',
    create_time DATETIME     DEFAULT NULL,
    PRIMARY KEY (id)
);

-- 演示直播间数据：stream_key 以 bili: 开头时，前端自动接入 B 站官方直播嵌入播放器
INSERT INTO live_room (anchor_id, title, category_id, cover, stream_key, status, notice, viewer_count, like_count, audit_status, create_time, update_time)
SELECT 2, '德云色 14点柱神决赛', 1,
       '/covers/lol.jpg',
       'bili:545068', 'LIVING', '真实直播源 · B站 @老实憨厚的笑笑', 514916, 66, 'APPROVED', NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM live_room WHERE id = 1);
INSERT INTO live_room (anchor_id, title, category_id, cover, stream_key, status, notice, viewer_count, like_count, audit_status, create_time, update_time)
SELECT 2, '从0开始的原神生活之水仙十字【冲265】', 2,
       '/covers/genshin.jpg',
       'bili:21263282', 'LIVING', '真实直播源 · B站 @Yommyko', 156496, 23, 'APPROVED', NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM live_room WHERE id = 2);
INSERT INTO live_room (anchor_id, title, category_id, cover, stream_key, status, notice, viewer_count, like_count, audit_status, create_time, update_time)
SELECT 2, '国服露娜高胜率带粉上车', 4,
       '/covers/hok.jpg',
       'bili:27245513', 'LIVING', '真实直播源 · B站 @是鹿Lu吖', 70896, 18, 'APPROVED', NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM live_room WHERE id = 3);
