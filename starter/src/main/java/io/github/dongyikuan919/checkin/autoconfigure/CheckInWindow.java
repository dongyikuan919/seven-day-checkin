package io.github.dongyikuan919.checkin.autoconfigure;

import java.time.LocalDate;
import java.util.List;

class CheckInWindow {
    private final LocalDate today;
    private final List<Day> days;

    CheckInWindow(LocalDate today, List<Day> days) {
        this.today = today;
        this.days = days;
    }

    public String getToday() {
        return today.toString();
    }

    public List<Day> getDays() {
        return days;
    }

    static class Day {
        private final LocalDate date;
        private final String status;

        Day(LocalDate date, String status) {
            this.date = date;
            this.status = status;
        }

        public String getDate() {
            return date.toString();
        }

        public String getStatus() {
            return status;
        }
    }
}
