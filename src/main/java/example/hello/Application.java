package example.hello;

import io.micronaut.runtime.Micronaut;
import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import org.slf4j.bridge.SLF4JBridgeHandler;

@OpenAPIDefinition(
    info = @Info(
            title = "hello",
            version = "1.0",
            description = "Hello world service. Callers authenticate with HTTP Basic service credentials; X-Client-Id identifies the calling client."
    )
)
@SecurityScheme(name = Application.BASIC_AUTH, type = SecuritySchemeType.HTTP, scheme = "basic",
        description = "Service-to-service credentials issued per environment.")
public class Application {

    public static final String BASIC_AUTH = "basicAuth";

    public static void main(String[] args) {
        SLF4JBridgeHandler.removeHandlersForRootLogger();
        SLF4JBridgeHandler.install();
        Micronaut.build(args).mainClass(Application.class).banner(false).start();
    }
}
