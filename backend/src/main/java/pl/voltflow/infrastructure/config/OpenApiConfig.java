package pl.voltflow.infrastructure.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * OpenAPI 3 / Swagger UI configuration exposed at {@code /swagger-ui.html}.
 */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI voltFlowOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("VoltFlow API")
                        .version("1.0.0")
                        .description("REST API do optymalizacji domowego zużycia energii i fotowoltaiki (96 slotów 15-min/dobę) z integracją PSE, Open-Meteo i NBP."));
    }
}
