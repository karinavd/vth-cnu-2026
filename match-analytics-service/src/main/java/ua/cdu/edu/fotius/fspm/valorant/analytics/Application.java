package ua.cdu.edu.fotius.fspm.valorant.analytics;

import io.micronaut.runtime.Micronaut;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class Application {
    private static final Logger log = LoggerFactory.getLogger(Application.class);

    public static void main(String[] args) {
        log.info("(с) Karyna Avdieieva - CNU 2026");
        String env = System.getenv().getOrDefault("VTH_ENVIRONMENT", "dev");
        Micronaut.build(args)
            .environments(env)
            .mainClass(Application.class)
            .start();
    }
}
