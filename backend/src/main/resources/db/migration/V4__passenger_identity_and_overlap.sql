-- ============================================================
-- V4: Định danh hành khách (CCCD / Hộ chiếu / Giấy khai sinh)
--     và tham số khoảng đệm chống chồng lịch bay
-- ============================================================

ALTER TABLE passengers
    ADD COLUMN id_type VARCHAR(20),
    ADD COLUMN id_number VARCHAR(20);

-- Backfill dữ liệu cũ: có passport_number → PASSPORT; ngược lại → CCCD 12 chữ số định danh tạm theo id
UPDATE passengers
SET id_type = CASE
        WHEN passport_number IS NOT NULL AND btrim(passport_number) <> '' THEN 'PASSPORT'
        ELSE 'CCCD'
    END,
    id_number = CASE
        WHEN passport_number IS NOT NULL AND btrim(passport_number) <> ''
            THEN upper(regexp_replace(passport_number, '\s+', '', 'g'))
        ELSE lpad(id::text, 12, '0')
    END;

ALTER TABLE passengers
    ALTER COLUMN id_type SET NOT NULL,
    ALTER COLUMN id_number SET NOT NULL,
    ADD CONSTRAINT ck_passengers_id_type CHECK (id_type IN ('CCCD', 'PASSPORT', 'BIRTH_CERT')),
    ADD CONSTRAINT ck_passengers_id_number CHECK (id_number ~ '^[A-Z0-9]{6,20}$'),
    ADD CONSTRAINT ck_passengers_cccd_digits CHECK (id_type <> 'CCCD' OR id_number ~ '^[0-9]{12}$'),
    DROP COLUMN passport_number;

CREATE INDEX ix_passengers_identity ON passengers (id_type, id_number);

INSERT INTO system_settings (key, value, description)
VALUES ('booking.passenger_overlap_buffer_minutes', '60',
        'Khoảng đệm tối thiểu (phút) giữa hai chuyến bay thuộc các chiều/đặt chỗ khác nhau của cùng một hành khách');
