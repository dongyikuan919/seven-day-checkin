package io.github.dongyikuan919.checkin.autoconfigure;

import io.github.dongyikuan919.checkin.CheckInUserResolver;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.autoconfigure.jdbc.JdbcTemplateAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.servlet.DispatcherServlet;

import java.security.Principal;
import java.time.Clock;
import java.time.ZoneId;

@AutoConfiguration(after = JdbcTemplateAutoConfiguration.class)
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@ConditionalOnClass({DispatcherServlet.class, JdbcTemplate.class})
@ConditionalOnBean(JdbcTemplate.class)
public class CheckInAutoConfiguration {
    @Bean
    @ConditionalOnMissingBean
    CheckInUserResolver checkInUserResolver() {
        return request -> {
            Principal principal = request.getUserPrincipal();
            return principal == null ? null : principal.getName();
        };
    }

    @Bean
    CheckInService checkInService(JdbcTemplate jdbc,
                                  @Value("${seven-day-checkin.zone-id:Asia/Shanghai}") String zoneId) {
        return new CheckInService(jdbc, Clock.system(ZoneId.of(zoneId)));
    }

    @Bean
    CheckInController checkInController(CheckInService service, CheckInUserResolver userResolver) {
        return new CheckInController(service, userResolver);
    }
}
