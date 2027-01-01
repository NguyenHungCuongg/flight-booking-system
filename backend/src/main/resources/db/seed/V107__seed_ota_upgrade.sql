-- Bổ sung dữ liệu mẫu cho mô hình OTA, gói giá theo hệ số và voucher hãng tài trợ (spec §4.2).
-- Viết theo dạng additive (V107) để không phá checksum Flyway của V101–V106 trên môi trường dev có sẵn.

-- 1. Tỷ lệ hoa hồng đại lý theo hãng bay (%)
UPDATE airlines SET commission_rate = 5.00 WHERE code = 'VN';
UPDATE airlines SET commission_rate = 4.00 WHERE code = 'VJ';
UPDATE airlines SET commission_rate = 6.00 WHERE code = 'QH';
UPDATE airlines SET commission_rate = 7.00 WHERE code = 'SQ';
UPDATE airlines SET commission_rate = 6.50 WHERE code = 'TG';

-- 2. Hệ số phân cấp gói giá (so với hệ số hạng ghế ECONOMY=1.00, BUSINESS=2.50) và quyền lợi hiển thị
UPDATE fare_families SET price_multiplier = 1.00, benefits = 'Hành lý xách tay 10kg, giá tiết kiệm, hỗ trợ đổi có phí'
WHERE airline_code = 'VN' AND name = 'Economy Lite';
UPDATE fare_families SET price_multiplier = 1.45, benefits = 'Gồm 23kg ký gửi, chọn chỗ tiêu chuẩn, hỗ trợ hoàn/đổi có phí'
WHERE airline_code = 'VN' AND name = 'Economy Classic';
UPDATE fare_families SET price_multiplier = 1.90, benefits = 'Gồm 23kg ký gửi, ưu tiên làm thủ tục, đổi chuyến miễn phí'
WHERE airline_code = 'VN' AND name = 'Economy Flex';
UPDATE fare_families SET price_multiplier = 1.44, benefits = 'Phòng chờ thương gia, 32kg ký gửi, ưu tiên lên máy bay, đổi miễn phí'
WHERE airline_code = 'VN' AND name = 'Business Classic';

UPDATE fare_families SET price_multiplier = 1.00, benefits = 'Hành lý xách tay 7kg, giá tiết kiệm'
WHERE airline_code = 'VJ' AND name = 'Eco';
UPDATE fare_families SET price_multiplier = 1.40, benefits = 'Gồm 20kg ký gửi, ưu tiên làm thủ tục, đổi chuyến miễn phí'
WHERE airline_code = 'VJ' AND name = 'Deluxe';
UPDATE fare_families SET price_multiplier = 1.12, benefits = 'Phòng chờ VIP, 30kg ký gửi, suất ăn nóng, đổi chuyến miễn phí'
WHERE airline_code = 'VJ' AND name = 'SkyBoss';

UPDATE fare_families SET price_multiplier = 1.00, benefits = 'Hành lý xách tay 7kg, hỗ trợ đổi chuyến có phí'
WHERE airline_code = 'QH' AND name = 'Economy Saver';
UPDATE fare_families SET price_multiplier = 1.45, benefits = 'Gồm 20kg ký gửi, hỗ trợ hoàn/đổi có phí'
WHERE airline_code = 'QH' AND name = 'Economy Smart';
UPDATE fare_families SET price_multiplier = 1.36, benefits = 'Phòng chờ thương gia, 40kg ký gửi, đổi chuyến miễn phí'
WHERE airline_code = 'QH' AND name = 'Business Flex';

UPDATE fare_families SET price_multiplier = 1.00, benefits = 'Gồm 20kg ký gửi quốc tế, suất ăn tiêu chuẩn'
WHERE airline_code IN ('SQ', 'TG') AND name = 'Economy Lite';
UPDATE fare_families SET price_multiplier = 1.40, benefits = 'Gồm 30kg ký gửi quốc tế, chọn chỗ tiêu chuẩn, hỗ trợ hoàn/đổi có phí'
WHERE airline_code IN ('SQ', 'TG') AND name = 'Economy Standard';
UPDATE fare_families SET price_multiplier = 1.40, benefits = 'Ghế ngả phẳng hạng thương gia, phòng chờ VIP, 40kg ký gửi, đổi miễn phí'
WHERE airline_code IN ('SQ', 'TG') AND name = 'Business';

-- 3. Điền giá cơ sở cho các chuyến bay mẫu được seed từ V106
UPDATE flights f
SET base_price = COALESCE(
    (SELECT MIN(ff.price) FROM flight_fares ff WHERE ff.flight_id = f.id),
    1000000
)
WHERE f.base_price IS NULL;

-- 4. Voucher do hãng bay tài trợ (AIRLINE) để demo đối chiếu với WELCOME10/SALE100K của đại lý (AGENCY)
INSERT INTO vouchers (code, description, discount_type, discount_value, max_discount, min_order_amount,
                      valid_from, valid_to, usage_limit, funded_by, airline_code)
VALUES ('VN150K', 'Ưu đãi Vietnam Airlines: giảm 150.000 đ giá vé cho đơn từ 1.000.000 đ', 'FIXED', 150000, NULL,
        1000000, CURRENT_DATE, CURRENT_DATE + interval '6 months', 200, 'AIRLINE', 'VN'),
       ('VJ100K', 'Ưu đãi Vietjet Air: giảm 100.000 đ giá vé cho đơn từ 800.000 đ', 'FIXED', 100000, NULL,
        800000, CURRENT_DATE, CURRENT_DATE + interval '6 months', 200, 'AIRLINE', 'VJ')
ON CONFLICT (code) DO NOTHING;
