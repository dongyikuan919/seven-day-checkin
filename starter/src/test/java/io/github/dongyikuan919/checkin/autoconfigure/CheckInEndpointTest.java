package io.github.dongyikuan919.checkin.autoconfigure;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(classes = CheckInEndpointTest.Application.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:checkin-test;IGNORECASE=TRUE",
        "spring.sql.init.schema-locations=classpath:db/seven-day-checkin.sql",
        "seven-day-checkin.zone-id=Pacific/Kiritimati"
})
@AutoConfigureMockMvc
class CheckInEndpointTest {
    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    static class Application {
    }

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void exposesOnlyTheSevenDayWindowForAnAuthenticatedUser() throws Exception {
        LocalDate today = LocalDate.now(ZoneId.of("Pacific/Kiritimati"));

        mvc.perform(get("/api/check-in").principal(() -> "reader"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.today").value(today.toString()))
                .andExpect(jsonPath("$.days.length()").value(7))
                .andExpect(jsonPath("$.days[0].date").value(today.minusDays(3).toString()))
                .andExpect(jsonPath("$.days[0].status").value("CAN_MAKE_UP"))
                .andExpect(jsonPath("$.days[3].status").value("CAN_SIGN"))
                .andExpect(jsonPath("$.days[6].date").value(today.plusDays(3).toString()))
                .andExpect(jsonPath("$.days[6].status").value("UPCOMING"));
    }

    @Test
    void rejectsAnonymousAndInvalidRequests() throws Exception {
        mvc.perform(get("/api/check-in").header("X-User-Id", "someone"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/check-in/sign").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\":\"2025-02-30\"}").principal(() -> "reader"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/check-in/make-up").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\":[2025,1,1]}").principal(() -> "reader"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void writesForTheAuthenticatedUserEvenIfABodySuppliesAnotherUserId() throws Exception {
        LocalDate today = LocalDate.now(ZoneId.of("Pacific/Kiritimati"));
        String body = "{\"date\":\"" + today + "\",\"userId\":\"bob\"}";

        mvc.perform(post("/api/check-in/sign").principal(() -> "alice")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.days[3].status").value("SIGNED"));
        mvc.perform(post("/api/check-in/sign").principal(() -> "alice")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.days[3].status").value("SIGNED"));
        mvc.perform(get("/api/check-in").principal(() -> "bob"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.days[3].status").value("CAN_SIGN"));
    }

    @Test
    void acceptsAnEligibleMakeUp() throws Exception {
        LocalDate oldestEligibleDate = LocalDate.now(ZoneId.of("Pacific/Kiritimati")).minusDays(3);
        mvc.perform(post("/api/check-in/make-up").principal(() -> "late")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\":\"" + oldestEligibleDate + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.days[0].status").value("MADE_UP"));
    }

    @Test
    void keepsCaseDistinctPrincipalsSeparateOnACaseInsensitiveDatabase() throws Exception {
        LocalDate today = LocalDate.now(ZoneId.of("Pacific/Kiritimati"));
        mvc.perform(post("/api/check-in/sign").principal(() -> "Sam")
                        .contentType(MediaType.APPLICATION_JSON).content(requestBody(today)))
                .andExpect(status().isOk());
        mvc.perform(get("/api/check-in").principal(() -> "sam"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.days[3].status").value("CAN_SIGN"));
    }

    @Test
    void rejectsDatesOutsideTheRequestedOperationWindow() throws Exception {
        LocalDate today = LocalDate.now(ZoneId.of("Pacific/Kiritimati"));

        expectConflict("sign", today.minusDays(1));
        expectConflict("sign", today.plusDays(1));
        expectConflict("make-up", today);
        expectConflict("make-up", today.plusDays(1));
        expectConflict("make-up", today.minusDays(4));
    }

    @Test
    void returnsTheSameStatusForConcurrentRequestsAndStoresOneRow() throws Exception {
        LocalDate today = LocalDate.now(ZoneId.of("Pacific/Kiritimati"));
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<?> first = executor.submit(() -> signTogether(today, start));
            Future<?> second = executor.submit(() -> signTogether(today, start));
            start.countDown();
            first.get(10, TimeUnit.SECONDS);
            second.get(10, TimeUnit.SECONDS);

            Integer rows = jdbc.queryForObject(
                    "select count(*) from seven_day_checkin where user_key = ?",
                    Integer.class, "17367c9539f67731fdb239498ce915e860bc7ae3f831eec20f271edb498fc515");
            assertThat(rows).isEqualTo(1);
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void rollsTheWindowAtBusinessMidnightAcrossYearsAndKeepsOlderRecords() {
        String userId = "midnight-user";
        LocalDate oldest = LocalDate.of(2025, 12, 28);
        LocalDate lastDayOfYear = LocalDate.of(2025, 12, 31);
        serviceAt("2025-12-28T00:00:00Z").record(userId, oldest, CheckInService.Action.SIGN);
        CheckInService beforeMidnight = serviceAt("2025-12-31T15:59:59Z");
        CheckInService afterMidnight = serviceAt("2025-12-31T16:00:00Z");

        CheckInWindow before = beforeMidnight.record(userId, lastDayOfYear, CheckInService.Action.SIGN);
        assertThat(before.getToday()).isEqualTo("2025-12-31");
        assertThat(before.getDays().get(0).getStatus()).isEqualTo("SIGNED");
        assertThatThrownBy(() -> afterMidnight.record(userId, lastDayOfYear, CheckInService.Action.SIGN))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        error -> assertThat(error.getRawStatusCode()).isEqualTo(409));

        CheckInWindow after = afterMidnight.record(userId, lastDayOfYear, CheckInService.Action.MAKE_UP);
        assertThat(after.getToday()).isEqualTo("2026-01-01");
        assertThat(after.getDays()).extracting(CheckInWindow.Day::getDate)
                .containsExactly("2025-12-29", "2025-12-30", "2025-12-31", "2026-01-01",
                        "2026-01-02", "2026-01-03", "2026-01-04");
        assertThat(after.getDays().get(2).getStatus()).isEqualTo("SIGNED");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM seven_day_checkin WHERE user_key = ?",
                Integer.class, "0594ddbc740f2cee1addc44ac04662c7c11d30fd6cad2f35855f7f33690c023a"))
                .isEqualTo(2);
    }

    private Object signTogether(LocalDate today, CountDownLatch start) throws Exception {
        assertThat(start.await(10, TimeUnit.SECONDS)).isTrue();
        mvc.perform(post("/api/check-in/sign").principal(() -> "concurrent-user")
                        .contentType(MediaType.APPLICATION_JSON).content(requestBody(today)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.days[3].status").value("SIGNED"));
        return null;
    }

    private void expectConflict(String operation, LocalDate date) throws Exception {
        mvc.perform(post("/api/check-in/" + operation).principal(() -> "reader")
                        .contentType(MediaType.APPLICATION_JSON).content(requestBody(date)))
                .andExpect(status().isConflict());
    }

    private String requestBody(LocalDate date) {
        return "{\"date\":\"" + date + "\"}";
    }

    private CheckInService serviceAt(String instant) {
        return new CheckInService(jdbc, Clock.fixed(Instant.parse(instant), ZoneId.of("Asia/Shanghai")));
    }
}
