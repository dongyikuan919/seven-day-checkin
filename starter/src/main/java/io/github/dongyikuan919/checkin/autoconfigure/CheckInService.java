package io.github.dongyikuan919.checkin.autoconfigure;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

class CheckInService {
    private static final int DAYS_EACH_SIDE = 3;

    enum Action {
        SIGN, MAKE_UP
    }

    private final JdbcTemplate jdbc;
    private final Clock clock;
    private final TransactionTemplate writeTransaction;

    CheckInService(JdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.writeTransaction = new TransactionTemplate(new DataSourceTransactionManager(jdbc.getDataSource()));
        this.writeTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    CheckInWindow window(String userId) {
        return windowForKey(userKey(userId), LocalDate.now(clock));
    }

    CheckInWindow record(String userId, LocalDate date, Action action) {
        LocalDate today = LocalDate.now(clock);
        boolean signingToday = action == Action.SIGN;
        boolean eligible = signingToday ? date.equals(today)
                : date.isBefore(today) && !date.isBefore(today.minusDays(DAYS_EACH_SIDE));
        if (!eligible) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Date outside the check-in period");
        }

        String userKey = userKey(userId);
        String status = signingToday ? "SIGNED" : "MADE_UP";
        try {
            return writeTransaction.execute(transaction -> {
                jdbc.update("INSERT INTO seven_day_checkin (user_key, checkin_date, status) VALUES (?, ?, ?)",
                        userKey, date, status);
                return windowForKey(userKey, today);
            });
        } catch (DuplicateKeyException alreadyRecorded) {
            // A duplicate aborts PostgreSQL's insert transaction, so read after rollback.
            return writeTransaction.execute(transaction -> windowForKey(userKey, today));
        }
    }

    private CheckInWindow windowForKey(String userKey, LocalDate today) {
        LocalDate firstDate = today.minusDays(DAYS_EACH_SIDE);
        LocalDate lastDate = today.plusDays(DAYS_EACH_SIDE);
        Map<LocalDate, String> recordedDays = new HashMap<>();
        jdbc.query("SELECT checkin_date, status FROM seven_day_checkin "
                        + "WHERE user_key = ? AND checkin_date BETWEEN ? AND ?",
                statement -> {
                    statement.setString(1, userKey);
                    statement.setObject(2, firstDate);
                    statement.setObject(3, lastDate);
                }, row -> {
                    recordedDays.put(row.getObject("checkin_date", LocalDate.class), row.getString("status"));
                });

        List<CheckInWindow.Day> days = new ArrayList<>();
        for (LocalDate date = firstDate; !date.isAfter(lastDate); date = date.plusDays(1)) {
            String status = recordedDays.get(date);
            if (status == null) {
                status = date.isBefore(today) ? "CAN_MAKE_UP" : date.equals(today) ? "CAN_SIGN" : "UPCOMING";
            }
            days.add(new CheckInWindow.Day(date, status));
        }
        return new CheckInWindow(today, days);
    }

    private String userKey(String userId) {
        try {
            // Lowercase hex keeps exact identities distinct under case-insensitive database collations.
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(userId.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(64);
            for (byte value : digest) {
                hex.append(Character.forDigit((value & 0xff) >>> 4, 16));
                hex.append(Character.forDigit(value & 0x0f, 16));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException unavailable) {
            throw new IllegalStateException("SHA-256 is unavailable", unavailable);
        }
    }
}
