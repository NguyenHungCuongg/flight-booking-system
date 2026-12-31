-- =====================================================================
-- V5__ota_economics_vouchers_ledger.sql
-- Mô hình kinh tế đại lý OTA, hoa hồng hãng bay, phí dịch vụ đại lý,
-- voucher theo bên tài trợ và sổ hạch toán bất biến financial_entries
-- =====================================================================

-- 1. Tỷ lệ hoa hồng đại lý theo hãng bay (spec §3.1)
ALTER TABLE airlines
    ADD COLUMN commission_rate NUMERIC(5,2) NOT NULL DEFAULT 5.00
        CHECK (commission_rate >= 0 AND commission_rate <= 50);

-- 2. Tham số phí dịch vụ xuất vé đại lý (spec §3.1)
INSERT INTO system_settings (key, value, description) VALUES
    ('pricing.service_fee_domestic',      '50000',  'Phí dịch vụ xuất vé đại lý chiều nội địa (VND/khách chiếm ghế/chiều)'),
    ('pricing.service_fee_international', '100000', 'Phí dịch vụ xuất vé đại lý chiều quốc tế (VND/khách chiếm ghế/chiều)');

-- 3. Voucher theo bên tài trợ và phạm vi hãng (spec §3.2)
ALTER TABLE vouchers
    ADD COLUMN funded_by    VARCHAR(10) NOT NULL DEFAULT 'AGENCY' CHECK (funded_by IN ('AGENCY', 'AIRLINE')),
    ADD COLUMN airline_code VARCHAR(2)  REFERENCES airlines (code),
    ADD CONSTRAINT ck_vouchers_airline_funded CHECK (funded_by <> 'AIRLINE' OR airline_code IS NOT NULL);

-- 4. Phí dịch vụ đại lý trên bookings và cập nhật CHECK tổng tiền (spec §3.1)
ALTER TABLE bookings
    ADD COLUMN service_fee_total BIGINT NOT NULL DEFAULT 0 CHECK (service_fee_total >= 0);

DO $$
DECLARE
    cname TEXT;
BEGIN
    SELECT conname INTO cname
    FROM pg_constraint
    WHERE conrelid = 'bookings'::regclass
      AND contype = 'c'
      AND pg_get_constraintdef(oid) LIKE '%total_amount%'
      AND pg_get_constraintdef(oid) LIKE '%fare_total%';
    IF cname IS NOT NULL THEN
        EXECUTE format('ALTER TABLE bookings DROP CONSTRAINT %I', cname);
    END IF;
END $$;

ALTER TABLE bookings
    ADD CONSTRAINT ck_bookings_total_amount
        CHECK (total_amount = fare_total + baggage_total + service_fee_total - discount_total);

-- 5. Snapshot phí dịch vụ, hoa hồng và tách giảm giá theo nguồn trên booking_journeys (spec §3.1, §3.2)
ALTER TABLE booking_journeys
    ADD COLUMN service_fee_per_seat    BIGINT       NOT NULL DEFAULT 0 CHECK (service_fee_per_seat >= 0),
    ADD COLUMN service_fee_total       BIGINT       NOT NULL DEFAULT 0 CHECK (service_fee_total >= 0),
    ADD COLUMN commission_rate         NUMERIC(5,2) NOT NULL DEFAULT 5.00 CHECK (commission_rate >= 0 AND commission_rate <= 50),
    ADD COLUMN agency_discount_amount  BIGINT       NOT NULL DEFAULT 0 CHECK (agency_discount_amount >= 0),
    ADD COLUMN airline_discount_amount BIGINT       NOT NULL DEFAULT 0 CHECK (airline_discount_amount >= 0);

UPDATE booking_journeys
SET agency_discount_amount = discount_amount
WHERE discount_amount > 0;

ALTER TABLE booking_journeys
    ADD CONSTRAINT ck_booking_journeys_discount_split
        CHECK (discount_amount = agency_discount_amount + airline_discount_amount);

-- 6. Snapshot giá vé hiện hữu khi tạo yêu cầu hoàn (spec §3.3)
ALTER TABLE refund_requests
    ADD COLUMN active_fare_total BIGINT CHECK (active_fare_total >= 0);

-- 7. Sổ hạch toán sự kiện bất biến (spec §3.3)
CREATE TABLE financial_entries (
    id                      BIGINT      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    booking_id              BIGINT      NOT NULL REFERENCES bookings (id),
    journey_id              BIGINT      NOT NULL REFERENCES booking_journeys (id),
    airline_code            VARCHAR(2)  NOT NULL REFERENCES airlines (code),
    entry_type              VARCHAR(20) NOT NULL CHECK (entry_type IN ('ISSUANCE', 'RESCHEDULE', 'REFUND_CUSTOMER', 'REFUND_CANCELLED')),
    occurred_at             TIMESTAMPTZ NOT NULL,
    customer_net_amount     BIGINT      NOT NULL,
    fare_amount             BIGINT      NOT NULL DEFAULT 0,
    baggage_amount          BIGINT      NOT NULL DEFAULT 0,
    service_fee_amount      BIGINT      NOT NULL DEFAULT 0,
    agency_discount_amount  BIGINT      NOT NULL DEFAULT 0,
    airline_discount_amount BIGINT      NOT NULL DEFAULT 0,
    fee_retained_amount     BIGINT      NOT NULL DEFAULT 0,
    commission_amount       BIGINT      NOT NULL DEFAULT 0,
    agency_net_revenue      BIGINT      NOT NULL,
    airline_net_payable     BIGINT      NOT NULL,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK (agency_net_revenue + airline_net_payable = customer_net_amount)
);

CREATE INDEX ix_financial_entries_occurred ON financial_entries (occurred_at);
CREATE INDEX ix_financial_entries_airline_occurred ON financial_entries (airline_code, occurred_at);
CREATE INDEX ix_financial_entries_journey ON financial_entries (journey_id);
CREATE UNIQUE INDEX uq_financial_entries_issuance ON financial_entries (journey_id)
    WHERE entry_type = 'ISSUANCE';
CREATE UNIQUE INDEX uq_financial_entries_refund ON financial_entries (journey_id)
    WHERE entry_type IN ('REFUND_CUSTOMER', 'REFUND_CANCELLED');
