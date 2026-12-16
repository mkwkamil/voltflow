package pl.voltflow.infrastructure.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import pl.voltflow.domain.port.out.ScheduleExportPort;
import pl.voltflow.infrastructure.adapter.out.export.ScheduleExportAdapter;
import tools.jackson.databind.ObjectMapper;

/**
 * Wires the CSV/JSON schedule export adapter as a Spring bean.
 */
@Configuration
public class ExportConfig {

    @Bean
    public ScheduleExportPort scheduleExportPort(ObjectMapper objectMapper) {
        return new ScheduleExportAdapter(objectMapper);
    }
}
