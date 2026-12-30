-- Nhóm mẫu Kế toán cho ma trận phân quyền động (spec §3.6)
INSERT INTO roles (code, name, description, is_system, is_admin, is_customer)
VALUES ('ACCOUNTANT', 'Kế toán', 'Xem báo cáo doanh thu, đối soát và tra cứu đặt chỗ', FALSE, FALSE, FALSE);

INSERT INTO role_permissions (role_id, permission_code)
SELECT r.id, p.code
FROM roles r
JOIN permissions p ON p.code IN ('REPORT_VIEW', 'BOOKING_MANAGE')
WHERE r.code = 'ACCOUNTANT';

-- Tài khoản mẫu (BACKEND_SCHEMA §8.5). Mật khẩu của tất cả tài khoản: Demo@1234 (chỉ lưu hash BCrypt).
INSERT INTO users (email, password_hash, full_name, phone, role_id) VALUES
    ('admin@demo.local',      '$2a$10$mreYm.pOnhP/p1QIEh5GHe0Lc18Mf6EUrQMCZB4c064MflGwIiVMy', 'Quản trị viên Demo', '0900000001', (SELECT id FROM roles WHERE code = 'ADMIN')),
    ('staff@demo.local',      '$2a$10$d4cEhHAMVgXhX9qAVmatWu1dKvRslYDt95UIw7uQfCZ8jXC44fLTe', 'Nhân viên Demo',     '0900000002', (SELECT id FROM roles WHERE code = 'STAFF')),
    ('customer@demo.local',   '$2a$10$rSNzjIMI5DsXYU0zbPKUq.zuWUTIQ0HP7U2hMoIhVTtHx31n2CRxu', 'Khách hàng Demo',    '0900000003', (SELECT id FROM roles WHERE code = 'CUSTOMER')),
    ('accountant@demo.local', '$2a$10$d4cEhHAMVgXhX9qAVmatWu1dKvRslYDt95UIw7uQfCZ8jXC44fLTe', 'Kế toán Demo',       '0900000004', (SELECT id FROM roles WHERE code = 'ACCOUNTANT'));
