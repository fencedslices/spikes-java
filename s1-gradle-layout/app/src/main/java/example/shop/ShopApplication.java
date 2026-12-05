package example.shop;

import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.modulith.core.ApplicationModules;
import org.springframework.modulith.runtime.ApplicationModulesRuntime;

@SpringBootApplication
public class ShopApplication {

    public static void main(String[] args) {
        SpringApplication.run(ShopApplication.class, args);
    }

    /** Prints the modules Spring Modulith detects at runtime, for example from the packaged jar. */
    @Bean
    ApplicationRunner printModules(ApplicationModulesRuntime runtime) {
        return args -> {
            ApplicationModules modules = runtime.get();
            modules.forEach(module -> System.out.println("Runtime module: " + module.getIdentifier()));
        };
    }
}
