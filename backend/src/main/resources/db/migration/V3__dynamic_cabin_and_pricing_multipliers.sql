-- =====================================================================
-- V3__dynamic_cabin_and_pricing_multipliers.sql — Hạng ghế động, hệ số gói giá & giá cơ sở chuyến bay
-- =====================================================================

-- 1. Bảng danh mục Hạng ghế động (catalog)
CREATE TABLE cabin_classes (
    code              VARCHAR(30)   PRIMARY KEY CHECK (code ~ '^[A-Z0-9_]{2,30}$'),
    name              VARCHAR(100)  NOT NULL UNIQUE,
    description       VARCHAR(255),
    price_multiplier  NUMERIC(5,2)  NOT NULL DEFAULT 1.00 CHECK (price_multiplier > 0 AND price_multiplier <= 20.00),
    display_order     INT           NOT NULL DEFAULT 0 CHECK (display_order >= 0),
    active            BOOLEAN       NOT NULL DEFAULT TRUE
);

INSERT INTO cabin_classes (code, name, description, price_multiplier, display_order, active) VALUES
    ('ECONOMY',         'Phổ thông',          'Hạng ghế tiêu chuẩn',                                  1.00, 1, TRUE),
    ('PREMIUM_ECONOMY', 'Phổ thông đặc biệt', 'Ghế rộng hơn và dịch vụ ưu tiên',                      1.40, 2, TRUE),
    ('BUSINESS',        'Thương gia',         'Khoang thương gia với phòng chờ và hành lý ưu tiên',   2.50, 3, TRUE),
    ('FIRST',           'Hạng nhất',          'Khoang hạng nhất cao cấp nhất',                        4.00, 4, TRUE);

-- 2. Bỏ CHECK cố định 4 hạng ghế trên fare_families, flight_cabins, booking_journeys; mở rộng VARCHAR(30) & thêm FK
ALTER TABLE fare_families DROP CONSTRAINT IF EXISTS fare_families_cabin_class_check;
ALTER TABLE fare_families ALTER COLUMN cabin_class TYPE VARCHAR(30);
ALTER TABLE fare_families ADD CONSTRAINT fk_fare_families_cabin_class
    FOREIGN KEY (cabin_class) REFERENCES cabin_classes (code);

ALTER TABLE flight_cabins DROP CONSTRAINT IF EXISTS flight_cabins_cabin_class_check;
ALTER TABLE flight_cabins ALTER COLUMN cabin_class TYPE VARCHAR(30);
ALTER TABLE flight_cabins ADD CONSTRAINT fk_flight_cabins_cabin_class
    FOREIGN KEY (cabin_class) REFERENCES cabin_classes (code);

ALTER TABLE booking_journeys DROP CONSTRAINT IF EXISTS booking_journeys_cabin_class_check;
ALTER TABLE booking_journeys ALTER COLUMN cabin_class TYPE VARCHAR(30);
ALTER TABLE booking_journeys ADD CONSTRAINT fk_booking_journeys_cabin_class
    FOREIGN KEY (cabin_class) REFERENCES cabin_classes (code);

-- 3. Bổ sung hệ số giá & quyền lợi cho gói giá (fare_families)
ALTER TABLE fare_families
    ADD COLUMN price_multiplier NUMERIC(5,2) NOT NULL DEFAULT 1.00 CHECK (price_multiplier > 0 AND price_multiplier <= 10.00),
    ADD COLUMN benefits         VARCHAR(500);

-- 4. Bổ sung giá cơ sở cho chuyến bay (flights) và điền cho dữ liệu cũ
ALTER TABLE flights
    ADD COLUMN base_price BIGINT CHECK (base_price > 0);

UPDATE flights f
SET base_price = COALESCE(
    (SELECT MIN(ff.price) FROM flight_fares ff WHERE ff.flight_id = f.id),
    1000000
);

-- 5. Snapshot tên hạng ghế và quyền lợi gói giá trên booking_journeys (BR-24)
ALTER TABLE booking_journeys
    ADD COLUMN cabin_class_name VARCHAR(100) NOT NULL DEFAULT '',
    ADD COLUMN benefits         VARCHAR(500);

UPDATE booking_journeys j
SET cabin_class_name = c.name
FROM cabin_classes c
WHERE c.code = j.cabin_class;
