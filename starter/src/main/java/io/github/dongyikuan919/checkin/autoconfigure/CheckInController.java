package io.github.dongyikuan919.checkin.autoconfigure;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.dongyikuan919.checkin.CheckInUserResolver;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import javax.servlet.http.HttpServletRequest;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;

@RestController
@RequestMapping(path = "/api/check-in", produces = MediaType.APPLICATION_JSON_VALUE)
class CheckInController {
    private final CheckInService service;
    private final CheckInUserResolver userResolver;

    CheckInController(CheckInService service, CheckInUserResolver userResolver) {
        this.service = service;
        this.userResolver = userResolver;
    }

    @GetMapping
    ResponseEntity<CheckInWindow> window(HttpServletRequest request) {
        CheckInWindow window = service.window(userId(request));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(window);
    }

    @PostMapping(path = "/sign", consumes = MediaType.APPLICATION_JSON_VALUE)
    CheckInWindow sign(HttpServletRequest request, @RequestBody JsonNode body) {
        return service.record(userId(request), date(body), CheckInService.Action.SIGN);
    }

    @PostMapping(path = "/make-up", consumes = MediaType.APPLICATION_JSON_VALUE)
    CheckInWindow makeUp(HttpServletRequest request, @RequestBody JsonNode body) {
        return service.record(userId(request), date(body), CheckInService.Action.MAKE_UP);
    }

    private String userId(HttpServletRequest request) {
        String userId = userResolver.resolveUserId(request);
        if (!StringUtils.hasText(userId)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }
        return userId;
    }

    private LocalDate date(JsonNode body) {
        String date = body.path("date").textValue();
        if (date == null || date.length() != 10) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Use a date formatted as YYYY-MM-DD");
        }
        try {
            return LocalDate.parse(date);
        } catch (DateTimeParseException invalidDate) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Use a valid date", invalidDate);
        }
    }
}
