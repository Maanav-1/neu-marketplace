-- Counts wrong guesses at emailed codes, and records when a user's older tokens stopped working.
--
-- Hibernate may already have added some of these columns, and MySQL has no ADD COLUMN IF NOT EXISTS,
-- so this builds an ALTER TABLE with only the missing ones, or does nothing if all are there.

SET @missing_columns = (
    SELECT GROUP_CONCAT(CONCAT('ADD COLUMN ', wanted.name, ' ', wanted.type) SEPARATOR ', ')
    FROM (
        SELECT 'verification_attempts' AS name, 'INT' AS type
        UNION ALL SELECT 'password_reset_attempts', 'INT'
        UNION ALL SELECT 'credentials_changed_at', 'DATETIME(6)'
    ) wanted
    WHERE wanted.name NOT IN (
        SELECT column_name
        FROM information_schema.columns
        WHERE table_schema = DATABASE() AND table_name = 'users'
    )
);

SET @statement = IF(@missing_columns IS NULL, 'DO 0', CONCAT('ALTER TABLE users ', @missing_columns));

PREPARE add_missing_columns FROM @statement;
EXECUTE add_missing_columns;
DEALLOCATE PREPARE add_missing_columns;
