-- CCTeam demo: keeps the dates of the demo data current
--
-- The demo data are a snapshot of the club on 2026-12-19 (see demo-data.sql): the 2026 season is over, the 2027
-- season is ahead. On each 19th of December, the demo_shift_nightly event moves the whole snapshot one year forward:
--   - every date by 52 or 53 weeks, the whole weeks that fit in the years elapsed since the snapshot: an event stays
--     on the same weekday, and over the years the dates stay less than a week behind the calendar
--   - every year written in the data by one: the membership fees, the model year of the bikes, and the years written
--     in the titles and texts of the events and news and in the comments of the equipments ("Cotisations 2027")
-- In between, the year goes by as in a real club: the upcoming events become past ones one after the other, and from
-- mid-October to the 19th of December there is no upcoming event left, like a winter break.
--
-- Not shifted: the avatars (attachment: their upload date is in the ETag, the apps would download them again) and the
-- login data (otp, trusted_device, member.otp_date and member.locked_until). A year written in another text column is
-- not shifted either: add the column to the procedure below when the demo data get one.
--
-- Needs the event scheduler of MariaDB, off by default: the demo database container runs with --event-scheduler=ON
-- (docker-compose.yml of the server). The demo_shift table, the procedure and the event live in the demo database.
--
-- Usage, after demo-data.sql and demo-avatars.sql:
--   mariadb --default-character-set=utf8mb4 <database> < demo-shift.sql
-- The script can be run again to update the procedure or the event, it keeps the shift already applied. It also calls
-- the procedure once, so that data imported more than a year after the snapshot are shifted straight away.
-- Check with SELECT @@event_scheduler; SHOW EVENTS; SELECT * FROM demo_shift; (phpMyAdmin: "Événements" tab).
-- A failed shift changes nothing and leaves its error in the log of MariaDB (docker logs ccteam-demo-db).

SET NAMES utf8mb4;

-- Date of the snapshot and shift already applied to the data
CREATE TABLE IF NOT EXISTS `demo_shift` (
    `id`            TINYINT  NOT NULL PRIMARY KEY,
    `snapshot_date` DATE     NOT NULL,
    `shifted_years` INT      NOT NULL,
    `shifted_days`  INT      NOT NULL,
    `shifted_on`    DATETIME NULL
);

INSERT IGNORE INTO `demo_shift` (`id`, `snapshot_date`, `shifted_years`, `shifted_days`, `shifted_on`)
VALUES (1, '2026-12-19', 0, 0, NULL);

DROP PROCEDURE IF EXISTS `demo_shift_dates`;

DELIMITER $$

CREATE PROCEDURE `demo_shift_dates`()
    COMMENT 'Moves the demo data forward to the last anniversary of the snapshot, see demo-shift.sql'
BEGIN
    DECLARE v_snapshot_date DATE;
    DECLARE v_shifted_years, v_shifted_days, v_years, v_days, v_year INT;
    DECLARE v_table, v_assignments TEXT;
    DECLARE v_done BOOLEAN DEFAULT FALSE;
    -- The date columns of each table, as "`column` = `column` + INTERVAL @demo_shift_days DAY, ..."
    DECLARE c_tables CURSOR FOR
        SELECT c.`TABLE_NAME`,
               GROUP_CONCAT(CONCAT('`', c.`COLUMN_NAME`, '` = `', c.`COLUMN_NAME`, '` + INTERVAL @demo_shift_days DAY')
                            SEPARATOR ', ')
        FROM information_schema.`COLUMNS` c
                 JOIN information_schema.`TABLES` t
                      ON t.`TABLE_SCHEMA` = c.`TABLE_SCHEMA` AND t.`TABLE_NAME` = c.`TABLE_NAME`
        WHERE c.`TABLE_SCHEMA` = DATABASE()
          AND t.`TABLE_TYPE` = 'BASE TABLE'
          AND c.`DATA_TYPE` IN ('date', 'datetime', 'timestamp')
          AND c.`TABLE_NAME` NOT IN ('demo_shift', 'attachment', 'otp', 'trusted_device')
          AND NOT (c.`TABLE_NAME` = 'member' AND c.`COLUMN_NAME` IN ('otp_date', 'locked_until'))
        GROUP BY c.`TABLE_NAME`;
    DECLARE CONTINUE HANDLER FOR NOT FOUND SET v_done = TRUE;
    -- All or nothing: a failure leaves the data as they were
    DECLARE EXIT HANDLER FOR SQLEXCEPTION
        BEGIN
            ROLLBACK;
            RESIGNAL;
        END;

    START TRANSACTION;

    SELECT `snapshot_date`, `shifted_years`, `shifted_days`
    INTO v_snapshot_date, v_shifted_years, v_shifted_days
    FROM `demo_shift`
    WHERE `id` = 1
    FOR UPDATE;

    -- Whole years since the snapshot, and the whole weeks that fit in them
    SET v_years = TIMESTAMPDIFF(YEAR, v_snapshot_date, CURDATE());
    SET v_days = 7 * FLOOR(DATEDIFF(v_snapshot_date + INTERVAL v_years YEAR, v_snapshot_date) / 7);

    IF v_years > v_shifted_years THEN
        -- Dates
        SET @demo_shift_days = v_days - v_shifted_days;
        OPEN c_tables;
        tables_loop:
        LOOP
            FETCH c_tables INTO v_table, v_assignments;
            IF v_done THEN
                LEAVE tables_loop;
            END IF;
            SET @demo_shift_sql = CONCAT('UPDATE `', v_table, '` SET ', v_assignments);
            PREPARE demo_shift_statement FROM @demo_shift_sql;
            EXECUTE demo_shift_statement;
            DEALLOCATE PREPARE demo_shift_statement;
        END LOOP;
        CLOSE c_tables;

        -- Years, from the latest down: the membership fees are unique per member and year
        UPDATE `membership_fee` SET `year` = `year` + v_years - v_shifted_years ORDER BY `year` DESC;
        UPDATE `bike` SET `year` = `year` + v_years - v_shifted_years WHERE `year` IS NOT NULL;

        -- Years written in the texts, from the latest down so that a year is never shifted twice. Only the years
        -- around the data (10 years before to 5 years after), a mileage such as "2000 km" is left alone.
        SET v_year = YEAR(v_snapshot_date) + v_shifted_years + 5;
        WHILE v_year >= YEAR(v_snapshot_date) + v_shifted_years - 10
            DO
                SET @demo_shift_from = CONCAT('(?<![0-9])', v_year, '(?![0-9])');
                SET @demo_shift_to = CAST(v_year + v_years - v_shifted_years AS CHAR);
                UPDATE `event`
                SET `title`       = REGEXP_REPLACE(`title`, @demo_shift_from, @demo_shift_to),
                    `description` = REGEXP_REPLACE(`description`, @demo_shift_from, @demo_shift_to);
                UPDATE `news`
                SET `title`      = REGEXP_REPLACE(`title`, @demo_shift_from, @demo_shift_to),
                    `catch_line` = REGEXP_REPLACE(`catch_line`, @demo_shift_from, @demo_shift_to),
                    `content`    = REGEXP_REPLACE(`content`, @demo_shift_from, @demo_shift_to);
                UPDATE `bike_equipment`
                SET `comment` = REGEXP_REPLACE(`comment`, @demo_shift_from, @demo_shift_to);
                SET v_year = v_year - 1;
            END WHILE;

        UPDATE `demo_shift`
        SET `shifted_years` = v_years,
            `shifted_days`  = v_days,
            `shifted_on`    = NOW()
        WHERE `id` = 1;
    END IF;

    COMMIT;
END$$

DELIMITER ;

-- Every night at 03:00 (UTC, the time of the server): does nothing until the next anniversary of the snapshot, and
-- catches up if the server was down that day
DROP EVENT IF EXISTS `demo_shift_nightly`;

CREATE EVENT `demo_shift_nightly`
    ON SCHEDULE EVERY 1 DAY STARTS CURRENT_DATE + INTERVAL 1 DAY + INTERVAL 3 HOUR
    ON COMPLETION PRESERVE
    COMMENT 'Moves the demo data forward to the last anniversary of the snapshot, see demo-shift.sql'
    DO CALL `demo_shift_dates`();

CALL `demo_shift_dates`();
