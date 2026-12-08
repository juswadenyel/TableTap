ALTER TABLE reservations
    DROP CONSTRAINT IF EXISTS reservations_status_check;

ALTER TABLE reservations
    ADD CONSTRAINT reservations_status_check
    CHECK (status IN ('BOOKED', 'CANCELLED', 'SEATED', 'COMPLETED', 'NO_SHOW', 'PENDING_PAYMENT'));
