CREATE TABLE IF NOT EXISTS seven_day_checkin (
    user_key VARCHAR(64) NOT NULL,
    checkin_date DATE NOT NULL,
    status VARCHAR(8) NOT NULL CHECK (status IN ('SIGNED', 'MADE_UP')),
    PRIMARY KEY (user_key, checkin_date)
);
