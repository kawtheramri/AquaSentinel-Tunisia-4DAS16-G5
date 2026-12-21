package com.aquasentinel.serviceinterventions;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Disabled;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:interventions;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
        "eureka.client.register-with-eureka=false",
        "eureka.client.fetch-registry=false",
        "eureka.client.enabled=false"
})
@Disabled("Classe de contexte Spring désactivée: son extension démarre RabbitMQ avant l'exécution de la méthode désactivée.")
class ServiceInterventionsApplicationTests {

    @Test
    @Disabled("Test de contexte Spring désactivé pour l'exécution sans base ni infrastructure; les tests métier sont unitaires.")
    void contextLoads() {
    }

}
