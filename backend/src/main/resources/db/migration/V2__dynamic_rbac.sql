-- =====================================================================
-- V2__dynamic_rbac.sql — Phân quyền động (Dynamic RBAC)
-- =====================================================================

CREATE TABLE roles (
    id           BIGINT       GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    code         VARCHAR(50)  NOT NULL UNIQUE CHECK (code ~ '^[A-Z0-9_]{2,50}$'),
    name         VARCHAR(100) NOT NULL UNIQUE,
    description  VARCHAR(255),
    is_system    BOOLEAN      NOT NULL DEFAULT FALSE,
    is_admin     BOOLEAN      NOT NULL DEFAULT FALSE,
    is_customer  BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CHECK (NOT (is_admin AND is_customer))
);

CREATE TABLE permissions (
    code              VARCHAR(50)  PRIMARY KEY,
    name              VARCHAR(100) NOT NULL,
    screen_name       VARCHAR(100) NOT NULL,
    module_group      VARCHAR(50)  NOT NULL CHECK (module_group IN ('OPERATIONS', 'CATALOG', 'BUSINESS', 'ADMINISTRATION')),
    display_order     INT          NOT NULL,
    locked_for_admin  BOOLEAN      NOT NULL DEFAULT FALSE
);

CREATE TABLE role_permissions (
    role_id          BIGINT      NOT NULL REFERENCES roles (id) ON DELETE CASCADE,
    permission_code  VARCHAR(50) NOT NULL REFERENCES permissions (code),
    PRIMARY KEY (role_id, permission_code)
);

-- 3 nhóm người dùng mặc định của hệ thống
INSERT INTO roles (code, name, description, is_system, is_admin, is_customer) VALUES
    ('CUSTOMER', 'Khách hàng',          'Tài khoản khách hàng tự đăng ký đặt vé',                                    TRUE, FALSE, TRUE),
    ('STAFF',    'Nhân viên vận hành',  'Nhân viên tra cứu đặt chỗ, xử lý hoàn tiền và theo dõi hành khách chuyến bay', TRUE, FALSE, FALSE),
    ('ADMIN',    'Quản trị viên',       'Quản trị toàn bộ hệ thống và phân quyền',                                   TRUE, TRUE,  FALSE);

-- 14 chức năng chuẩn trong ma trận phân quyền
INSERT INTO permissions (code, name, screen_name, module_group, display_order, locked_for_admin) VALUES
    ('USER_MANAGE',          'Quản lý người dùng',                    'Người dùng',            'ADMINISTRATION', 1,  TRUE),
    ('ROLE_MANAGE',          'Quản lý nhóm người dùng',               'Nhóm người dùng',       'ADMINISTRATION', 2,  TRUE),
    ('PERMISSION_MANAGE',    'Phân quyền',                            'Phân quyền',            'ADMINISTRATION', 3,  TRUE),
    ('SETTINGS_MANAGE',      'Thay đổi tham số hệ thống',             'Tham số',               'ADMINISTRATION', 4,  FALSE),
    ('AIRPORT_MANAGE',       'Quản lý sân bay',                       'Sân bay',               'CATALOG',        5,  FALSE),
    ('AIRLINE_MANAGE',       'Quản lý hãng bay & hành lý',            'Hãng bay',              'CATALOG',        6,  FALSE),
    ('CABIN_CLASS_MANAGE',   'Quản lý hạng ghế & hệ số giá',          'Hạng ghế',              'CATALOG',        7,  FALSE),
    ('FARE_FAMILY_MANAGE',   'Quản lý gói giá',                       'Gói giá',               'CATALOG',        8,  FALSE),
    ('FLIGHT_MANAGE',        'Quản lý chuyến bay',                    'Quản lý chuyến bay',    'CATALOG',        9,  FALSE),
    ('VOUCHER_MANAGE',       'Quản lý mã giảm giá',                   'Voucher',               'BUSINESS',       10, FALSE),
    ('REPORT_VIEW',          'Xem báo cáo doanh thu & đối soát',      'Báo cáo',               'BUSINESS',       11, FALSE),
    ('BOOKING_MANAGE',       'Tra cứu đặt chỗ & gửi lại vé',          'Đặt chỗ',               'OPERATIONS',     12, FALSE),
    ('REFUND_MANAGE',        'Xử lý yêu cầu hoàn tiền',               'Yêu cầu hoàn',          'OPERATIONS',     13, FALSE),
    ('FLIGHT_MANIFEST_VIEW', 'Xem chuyến bay & danh sách hành khách', 'Hành khách chuyến bay', 'OPERATIONS',     14, FALSE);

-- Quản trị viên mặc định có toàn bộ 14 quyền
INSERT INTO role_permissions (role_id, permission_code)
SELECT r.id, p.code
FROM roles r
CROSS JOIN permissions p
WHERE r.code = 'ADMIN';

-- Nhân viên vận hành mặc định có 3 quyền vận hành
INSERT INTO role_permissions (role_id, permission_code)
SELECT r.id, p.code
FROM roles r
JOIN permissions p ON p.code IN ('BOOKING_MANAGE', 'REFUND_MANAGE', 'FLIGHT_MANIFEST_VIEW')
WHERE r.code = 'STAFF';

-- Chuyển đổi users.role sang users.role_id
ALTER TABLE users ADD COLUMN role_id BIGINT;

UPDATE users u
SET role_id = r.id
FROM roles r
WHERE r.code = u.role;

ALTER TABLE users ALTER COLUMN role_id SET NOT NULL;
ALTER TABLE users ADD CONSTRAINT fk_users_role FOREIGN KEY (role_id) REFERENCES roles (id);
ALTER TABLE users DROP COLUMN role;

CREATE INDEX ix_users_role_id ON users (role_id);
