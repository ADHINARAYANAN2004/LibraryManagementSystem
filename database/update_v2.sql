-- Upgrade for databases created before the reservation queue was added.
-- You normally do NOT need to run this: the application adds these columns automatically at startup.
-- Run it once only if you prefer to do it by hand (it fails harmlessly if the columns already exist).
USE library_management_system;

ALTER TABLE reservations ADD COLUMN approved_at TIMESTAMP NULL DEFAULT NULL;
ALTER TABLE reservations ADD COLUMN hold_until DATE NULL;

-- Optional: give old APPROVED reservations a hold so they do not block copies forever.
UPDATE reservations SET hold_until = DATE_ADD(CURDATE(), INTERVAL 3 DAY)
WHERE status = 'APPROVED' AND hold_until IS NULL;
